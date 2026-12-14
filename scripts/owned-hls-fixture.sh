#!/usr/bin/env bash
# Invoked only on the isolated fixture workflow checkout, which is discarded after QA.
set -euo pipefail
test "${GITHUB_ACTIONS:-}" = true
test "${GITHUB_REF_NAME:-}" = work/owned-hls-fixture
f="${RUNNER_TEMP:?}/purple-fixture"
mkdir -p "$f" src/debug/assets src/debug/res/{raw,xml}
openssl req -x509 -newkey rsa:2048 -nodes -days 2 -subj '/CN=PurpleCraig QA Root' \
  -keyout "$f/ca.key" -out src/debug/res/raw/fixture_ca.pem 2>/dev/null
openssl req -new -newkey rsa:2048 -nodes -subj '/CN=127.0.0.1' \
  -keyout "$f/server.key" -out "$f/server.csr" 2>/dev/null
printf '%s\n' 'subjectAltName=IP:127.0.0.1' 'extendedKeyUsage=serverAuth' > "$f/ext"
openssl x509 -req -in "$f/server.csr" -CA src/debug/res/raw/fixture_ca.pem \
  -CAkey "$f/ca.key" -CAserial "$f/ca.srl" -CAcreateserial -days 2 -extfile "$f/ext" -out "$f/server.pem" 2>/dev/null
chmod 600 "$f/"*.key
cat > src/debug/AndroidManifest.xml <<'EOF'
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <application android:networkSecurityConfig="@xml/hls_fixture_security" />
</manifest>
EOF
cat > src/debug/res/xml/hls_fixture_security.xml <<'EOF'
<network-security-config>
    <domain-config cleartextTrafficPermitted="false">
        <domain includeSubdomains="false">127.0.0.1</domain>
        <trust-anchors><certificates src="@raw/fixture_ca" /></trust-anchors>
    </domain-config>
</network-security-config>
EOF
printf '%s\n' '#EXTM3U' '#EXTINF:-1 group-title="Owned HLS",Colour player fixture' \
  'https://127.0.0.1:18443/synthetic.m3u8' \
  '#EXTINF:-1 group-title="Owned HLS",Unavailable player fixture' \
  'https://127.0.0.1:18443/unavailable.m3u8' > src/debug/assets/live.m3u
(
 cd "$f"
 ffmpeg -hide_banner -loglevel error \
  -f lavfi -i 'color=c=red:s=320x180:r=12:d=6' \
  -f lavfi -i 'color=c=lime:s=320x180:r=12:d=6' \
  -f lavfi -i 'color=c=blue:s=320x180:r=12:d=6' \
  -filter_complex '[0:v][1:v][2:v]concat=n=3:v=1:a=0[out]' -map '[out]' \
  -threads 1 -c:v libx264 -profile:v baseline -pix_fmt yuv420p -g 12 -keyint_min 12 -sc_threshold 0 \
  -hls_time 1 -hls_list_size 0 -hls_segment_filename 'frame%03d.ts' synthetic.m3u8
)

python3 scripts/inject-owned-hls-debug.py
