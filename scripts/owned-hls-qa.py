"""CI smoke: tap the real Android Live TV route and observe decoded pixels."""
import functools
import http.server
import io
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

def center_color():
    src = adb("exec-out", "screencap", "-p", binary=True)
    measured = subprocess.run([
      "ffmpeg", "-hide_banner", "-loglevel", "error", "-threads", "1", "-i", "pipe:0",
      "-vf", "crop=24:24:(iw-24)/2:(ih-24)/2,scale=1:1",
      "-frames:v", "1", "-threads", "1", "-f", "rawvideo", "-pix_fmt", "rgb24", "pipe:1"
    ], input=src, check=True, timeout=8, capture_output=True).stdout
    if len(measured) != 3:
        raise RuntimeError("Unexpected RGB sample")
    top = max(measured)
    winner = measured.index(top)
    if top >= 160 and all(measured[i] <= 65 for i in range(3) if i != winner):
        return "RGB"[winner]
    return None

def smoke():
    apk = sys.argv[2]
    assert adb("shell", "getprop", "ro.kernel.qemu").strip() == "1", "Disposable emulator only"
    adb("reverse", "tcp:18443", "tcp:18443")
    try:
        adb("install", "-r", apk)
        adb("shell", "am", "start", "-W", "-n", "app.purplecraig/.Home")
        tap("Live TV  ·  M3U")
        tap("Owned HLS   ·   1")
        tap("Colour player fixture")
        seen = []
        until = time.monotonic() + 32
        while time.monotonic() < until and len(seen) < 2:
            color = center_color()
            if color and color not in seen:
                seen.append(color)
            time.sleep(0.35)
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
