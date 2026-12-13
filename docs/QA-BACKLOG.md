# PurpleCraig reliability work queue

Scope: Android phone and Android TV. Keep existing provider boundaries. Use owned/synthetic playback fixtures and verified official viewing destinations; do not add unauthorised source URLs.

| Priority | Task | Done when |
| --- | --- | --- |
| P0 | Verify the packaged app starts | Debug APK installs; phone and TV entry points open the home screen without a crash. |
| P0 | Safely parse the bundled playlist | Malformed metadata is skipped; missing groups are Other; in-app empty state is readable; offline tests pass. |
| P0 | Exercise real player controls on an owned fixture | First frame appears, timeline advances, pause/resume works, Back returns to the same channel section. |
| P0 | Recover after playback errors | Error is readable; Back, reselect and retry keep focus in the channel group without relaunching. |
| P1 | Confirm remote experience | Four-way D-pad, OK and Back can reach every category and playback control; visible focus and safe margins verified. |
| P1 | Confirm phone experience | Touch actions clear cutout/navigation bars; rotation and keyboard preserve search state. |
| P1 | Audit source labels | Distinguish official broadcaster links, public service access, subscription requirements and unavailable sources. |
| P1 | Confirm link handoff | No compatible app yields a clear no-op message. Official destinations don't impersonate in-app success. |
| P2 | Improve group browsing | Channel search, count and favourites use local data; return focus to last selected channel. |
| P2 | Preserve accessibility | Test large text, focus contrast, loading and empty states in phone and TV views. |

A successful Android build is not proof that arbitrary internet playlists are playable or authorised.
