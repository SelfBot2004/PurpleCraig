"""Instrument only the discarded checkout used to build the owned-fixture APK."""
import os
from pathlib import Path

if os.environ.get("GITHUB_ACTIONS") != "true" or os.environ.get("GITHUB_REF_NAME") != "work/owned-hls-fixture":
    raise SystemExit("Owned-fixture debug instrumentation must run in the branch CI")
source = Path("src/main/java/app/purplecraig/Home.java")
code = source.read_text(encoding="utf-8")
marker = "        video.setVideoURI(Uri.parse(url));"
error = "        video.setOnErrorListener((v,a,b) -> {"
if code.count(marker) != 1 or code.count(error) != 1:
    raise SystemExit("Unexpected Home layout/player implementation")
code = code.replace(error, error +
    '\n            android.util.Log.i("PurpleQa", "PURPLE_QA_ERROR=" + a + "," + b);')
code = code.replace(marker, """        video.addOnLayoutChangeListener((v,left,top,right,bottom,ol,ot,or,ob) -> {
            int[] xy = new int[2];
            video.getLocationOnScreen(xy);
            android.util.Log.i("PurpleQa", "PURPLE_QA_BOUNDS=" + xy[0] + "," + xy[1] + "," +
                video.getWidth() + "," + video.getHeight());
        });
        video.setOnPreparedListener(mp -> {
            android.util.Log.i("PurpleQa", "PURPLE_QA_MEDIA_SIZE=" +
                mp.getVideoWidth() + "," + mp.getVideoHeight());
            for (int delay : new int[]{500, 2500, 5500}) {
                video.postDelayed(() -> {
                    if (page == video) android.util.Log.i("PurpleQa", "PURPLE_QA_STATE=" +
                        Math.max(0,video.getCurrentPosition()) + "," + Math.max(0,video.getDuration()) +
                        "," + (video.isPlaying() ? "1" : "0"));
                }, delay);
            }
        });
""" + marker)
source.write_text(code, encoding="utf-8")
