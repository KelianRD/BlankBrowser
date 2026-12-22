#!/usr/bin/env bash
set -eo pipefail
script_root=$(dirname "$(realpath "$0")")
cd /workspace/android
source "$script_root/activate"
p=firefox-162.0/obj-android/gradle/build/mobile/android/fenix/app/outputs/apk/debug/fenix-arm64-v8a-debug.apk
apksigner verify --verbose "$p"
cert=$(apksigner verify --print-certs "$p" | awk '/Signer #1 certificate SHA-256 digest:/ {print $NF}')
test "$cert" = "$(cat "$script_root/certificate.sha256")"
echo "Signing certificate SHA-256 $cert"
zipalign -c -P 16 4 "$p"
aapt dump badging "$p" >/tmp/badging.txt
grep -E "^package:|^native-code|^application-label:|^targetSdkVersion|^sdkVersion" /tmp/badging.txt
grep -q "^package: name='com.blank.browser'" /tmp/badging.txt
grep -q "^application-label:'Blank Browser'" /tmp/badging.txt
python3 - "$p" <<'PY'
import sys,zipfile,struct
with zipfile.ZipFile(sys.argv[1]) as apk:
 assert apk.testzip() is None
 for n in ('assets/omni.ja','lib/arm64-v8a/libxul.so','lib/arm64-v8a/libmegazord.so'):
  assert apk.getinfo(n).file_size>0
 libs=[n for n in apk.namelist() if n.startswith('lib/') and n.endswith('.so')]
 for n in libs:
  with apk.open(n) as f: b=f.read(65536)
  assert n.startswith('lib/arm64-v8a/') and b[:5]==b'\x7fELF\x02' and struct.unpack_from('<H',b,18)[0]==183,n
  off=struct.unpack_from('<Q',b,32)[0]
  size,count=struct.unpack_from('<HH',b,54)
  for i in range(count):
   t,_,o,v,_,_,_,a=struct.unpack_from('<IIQQQQQQ',b,off+size*i)
   if t==1: assert a>=16384 and (o-v)%16384==0,n
 print(len(libs),'ARM64 libraries verified')
PY
sha256sum "$p"
