# PurpleCraig

Android phone and TV client. Search films and series via Cinemeta, choose sources from Torrentio, or play a channel from src/main/assets/live.m3u. Magnet playback requires an external client that supports file selection. Use only authorised media. YouTube and broadcaster pages open externally. Availability varies by region and subscription.

Build with Gradle 8.9, JDK 17 and Android SDK 35 using `gradle testDebugUnitTest assembleDebug`.

## Live TV playlist

Open [live.m3u](src/main/assets/live.m3u) and download the raw file for any compatible M3U player. The Android client bundles the same snapshot. The entries are grouped by genre and numbered. No EPG is bundled.

Source discovery via [IPTV-org](https://github.com/iptv-org/iptv) UK, UK Samsung and US directories. Each included URL returned a media playlist and a sample of a video segment during testing. That does not establish continuous availability, audio, licence rights or playback in every region. No account tokens are supplied. LiveNOW from FOX is a distinct channel from Fox News Channel. The Sky Sports links open the broadcaster website.
