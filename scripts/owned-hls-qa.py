"""CI smoke: tap the real Android Live TV route and observe decoded pixels."""
import functools
from collections import Counter
import http.server
import os
import pathlib
import re
import ssl
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(os.environ["RUNNER_TEMP"]) / "purple-fixture"
PNG = "/sdcard/purple-owned-ui.xml"

def adb(*args, binary=False):
    return subprocess.check_output(["adb", *args], timeout=20, text=not binary)

def serve():
    class OnlyFixture(http.server.SimpleHTTPRequestHandler):
        def do_GET(self):
            if not re.fullmatch(r"/(?:synthetic\.m3u8|frame\d{3}\.ts)", self.path):
                self.send_error(404)
                return
            super().do_GET()
    with http.server.ThreadingHTTPServer(("127.0.0.1", 18443),
            functools.partial(OnlyFixture, directory=ROOT)) as server:
        context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        context.load_cert_chain(ROOT / "server.pem", ROOT / "server.key")
        server.socket = context.wrap_socket(server.socket, server_side=True)
        server.serve_forever()

def tap(text, *, click=True):
    for _ in range(5):
        try:
            adb("shell", "uiautomator", "dump", PNG)
            tree = ET.fromstring(adb("shell", "cat", PNG))
            node = next((n for n in tree.iter("node") if n.get("text") == text), None)
            if node is not None:
                if click:
                    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
                    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
                return
        except (subprocess.CalledProcessError, subprocess.TimeoutExpired, ET.ParseError):
            pass
        time.sleep(0.5)
    raise RuntimeError("UI not found: " + text)

def observed_media():
    # Only publish fixed labels/numbers from the test-only app instrumentation.
    log = adb("logcat", "-d", "-s", "PurpleQa:I", "*:S")
    return re.findall(r"PURPLE_QA_(?:BOUNDS=-?\d+,-?\d+,\d+,\d+|MEDIA_SIZE=\d+,\d+|STATE=\d+,\d+,[01]|ERROR=-?\d+,-?\d+)", log)

def colour_grid(bounds):
    src = adb("exec-out", "screencap", "-p", binary=True)
    if len(src) < 24 or src[:8] != b"\x89PNG\r\n\x1a\n":
        raise RuntimeError("Expected screenshot PNG")
    w, h = int.from_bytes(src[16:20], "big"), int.from_bytes(src[20:24], "big")
    cols, rows = 18, 32
    measured = subprocess.run([
      "ffmpeg", "-hide_banner", "-loglevel", "error", "-threads", "1", "-i", "pipe:0",
      "-vf", f"scale={cols}:{rows}:flags=area", "-frames:v", "1", "-threads", "1",
      "-f", "rawvideo", "-pix_fmt", "rgb24", "pipe:1"
    ], input=src, check=True, timeout=8, capture_output=True).stdout
    if len(measured) != 3 * cols * rows:
        raise RuntimeError("Unexpected RGB grid length")
    full, inside = Counter(), Counter()
    for i in range(cols * rows):
        rgb = measured[3*i:3*i+3]
        hi = max(rgb)
        lo = sorted(rgb)[1]
        if hi < 135 or hi - lo < 95 or lo > 100:
            continue
        color = "RGB"[rgb.index(hi)]
        full[color] += 1
        x = (i % cols + 0.5) * w / cols
        y = (i // cols + 0.5) * h / rows
        if bounds and bounds[0] <= x < bounds[0]+bounds[2] and bounds[1] <= y < bounds[1]+bounds[3]:
            inside[color] += 1
    if bounds:
        dominant = [c for c in "RGB" if inside[c] >= 6]
        color = dominant[0] if len(dominant) == 1 else None
    else:
        color = None
    return color, full, inside

def smoke():
    apk = sys.argv[2]
    assert adb("shell", "getprop", "ro.kernel.qemu").strip() == "1", "Disposable emulator only"
    adb("reverse", "tcp:18443", "tcp:18443")
    try:
        adb("install", "-r", apk)
        adb("shell", "am", "start", "-W", "-n", "app.purplecraig/.Home")
        tap("Live TV  ·  M3U")
        tap("Owned HLS   ·   2")
        # The loopback fixture server deliberately returns 404 for this channel.
        old_errors = sum(entry.startswith("PURPLE_QA_ERROR=") for entry in observed_media())
        tap("Unavailable player fixture")
        deadline = time.monotonic() + 22
        while time.monotonic() < deadline:
            if sum(entry.startswith("PURPLE_QA_ERROR=") for entry in observed_media()) > old_errors:
                break
            time.sleep(0.35)
        else:
            raise AssertionError("Owned missing manifest did not signal a player error")
        # No synthetic Back here: prove the production error handler's fallback.
        tap("Unavailable player fixture", click=False)
        print("PURPLE_OWNED_HLS_ERROR_PASS: failed channel returned to group", flush=True)
        tap("Colour player fixture")
        seen = []
        bounds = None
        events = []
        grid_max = Counter()
        in_max = Counter()
        until = time.monotonic() + 32
        while time.monotonic() < until and len(seen) < 2:
            events = observed_media()
            located = [entry.split("=")[1] for entry in events if entry.startswith("PURPLE_QA_BOUNDS=")]
            if located:
                bounds = tuple(map(int, located[-1].split(",")))
            color, full, inside = colour_grid(bounds)
            for channel in "RGB":
                grid_max[channel] = max(grid_max[channel], full[channel])
                in_max[channel] = max(in_max[channel], inside[channel])
            if color and color not in seen:
                seen.append(color)
            time.sleep(0.35)
        print("PURPLE_HLS_MEDIA=" + " ".join(events[-18:]), flush=True)
        print(f"PURPLE_HLS_GRID_PEAK full={dict(grid_max)} active={dict(in_max)}", flush=True)
        print("PURPLE_HLS_VISUAL_STATES=" + "".join(seen), flush=True)
        if len(seen) < 2:
            raise AssertionError("Did not observe two different synthetic video frames")
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        tap("Colour player fixture", click=False)
        print("PURPLE_OWNED_HLS_PASS: decoded colour transition and Back to fixture group", flush=True)
    finally:
        adb("reverse", "--remove", "tcp:18443")

if __name__ == "__main__":
    if sys.argv[1:] == ["serve"]:
        serve()
    elif len(sys.argv) == 3 and sys.argv[1] == "smoke":
        smoke()
    else:
        raise SystemExit("Use serve or smoke <debug APK>")
