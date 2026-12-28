#!/usr/bin/env bash
# Private release composition; does not sign or publish. Never embeds private keys.
set -euo pipefail
cd "$(dirname "$0")/.."
lab=$(realpath "${1:?exact CI lab APK}")
art=$(realpath "${2:?approved original art and seed directory}")
out=$(realpath -m "${3:?new unsigned output APK}")
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
: "${sdk:?SDK 35 required}"
tools="$sdk/build-tools/35.0.0"; android="$sdk/platforms/android-35/android.jar"
# Optional local SDK path for offline packaging, without altering canonical SDK default.
tools=${MICROCORE_BUILD_TOOLS:-$tools}; android=${MICROCORE_ANDROID_JAR:-$android}
[[ -x "$tools/aapt2" && -x "$tools/zipalign" && -s "$android" && ! -e "$out" ]]
work=$(mktemp -d); trap 'rm -rf -- "$work"' EXIT; mkdir -p "$work/overlay/drawable" "$work/overlay/drawable-nodpi"
# These digests identify exactly the owner's previously approved .85 visual assets and archive seed.
(cd "$art"; sha256sum --check --strict <<'EOF'
eb1ceb2cea8225954fb4b8182d278234e372ff651f4a9afdef0fd67b67889730  drawable-nodpi/kareta_logo_full.png
9f15bb9331ad4c308158fffc615759d7617f2767597c54b8e437d413578f4b04  drawable-nodpi/kareta_logo_icon.png
0a2e26dd653fd674ce4742bce586fe83791570605009d5c1e36a55719ca206b8  drawable-nodpi/reference_promo_oil.jpg
074be30c98628c04e1eb24dd6d4587fdd8afc8ae0870677f6bc5c97baa2c2837  drawable-nodpi/reference_promo_plumbing.jpg
31ea322c8a24ad258db2c565878400e377fa42d99f94ca29ea3f156130ec972a  kareta-offline-seed.json
EOF
)
cp "$art"/drawable-nodpi/{kareta_logo_full.png,kareta_logo_icon.png,reference_promo_oil.jpg,reference_promo_plumbing.jpg} "$work/overlay/drawable-nodpi/"
cp android/kareta_launcher_owner.xml.template "$work/overlay/drawable/kareta_launcher.xml"
sed 's|android:icon="@drawable/kareta_placeholder"|android:icon="@drawable/kareta_launcher"|' android/app/AndroidManifest.xml > "$work/manifest.xml"
grep -Fq 'android:icon="@drawable/kareta_launcher"' "$work/manifest.xml"
"$tools/aapt2" dump badging "$lab" > "$work/lab.txt"
python3 - "$work/lab.txt" android/app/AndroidManifest.xml <<'PY'
import re,sys,xml.etree.ElementTree as E
r=E.parse(sys.argv[2]).getroot();ns='{http://schemas.android.com/apk/res/android}';l=open(sys.argv[1]).readline();m=re.match(r"package: name='([^']+)' versionCode='([^']+)' versionName='([^']+)'",l);assert m and m.groups()==(r.get('package'),r.get(ns+'versionCode'),r.get(ns+'versionName')),'wrong CI artifact identity/version'
PY
"$tools/aapt2" compile --no-crunch --dir android/res -o "$work/base.zip"
"$tools/aapt2" compile --no-crunch --dir "$work/overlay" -o "$work/brand.zip"
"$tools/aapt2" link -I "$android" --manifest "$work/manifest.xml" -o "$work/raw.apk" "$work/base.zip" -R "$work/brand.zip"
sha256sum -c android/assets/fonts/body-fonts.sha256
python3 - "$lab" "$work/raw.apk" "$art" <<'PY'
import sys,zipfile,pathlib,hashlib
base,out,art=sys.argv[1:];p=pathlib.Path(art)
with zipfile.ZipFile(base) as z,zipfile.ZipFile(out,'a') as w:
 expected={'classes.dex','lib/arm64-v8a/libmicrocore_android.so','assets/zxing-LICENSE.txt','assets/osk-overview.png','assets/pires-obd-java-api-LICENSE.txt','assets/Tomiwa-obd-LICENSE.txt','assets/Tomiwa-obd-NOTICE.txt','assets/Google-Material-Symbols-LICENSE.txt','assets/kz-cities-kato-20261217.json','assets/fonts/fredoka.ttf','assets/Fredoka-LICENSE.txt'}
 body_files={'assets/fonts/ibm-plex.ttf': 'android/assets/fonts/ibm-plex.ttf', 'assets/fonts/inter.ttf': 'android/assets/fonts/inter.ttf', 'assets/fonts/golos.ttf': 'android/assets/fonts/golos.ttf', 'assets/fonts/noto.ttf': 'android/assets/fonts/noto.ttf', 'assets/fonts/montserrat.ttf': 'android/assets/fonts/montserrat.ttf', 'assets/IBM-Plex-Sans-LICENSE.txt': 'android/licenses/IBM-Plex-Sans-LICENSE.txt', 'assets/Inter-LICENSE.txt': 'android/licenses/Inter-LICENSE.txt', 'assets/Golos-Text-LICENSE.txt': 'android/licenses/Golos-Text-LICENSE.txt', 'assets/Noto-Sans-LICENSE.txt': 'android/licenses/Noto-Sans-LICENSE.txt', 'assets/Montserrat-LICENSE.txt': 'android/licenses/Montserrat-LICENSE.txt'}
 expected.update(body_files)
 for asset,src in body_files.items():assert z.read(asset)==pathlib.Path(src).read_bytes(),'body font asset mismatch: '+asset
 actual={n for n in z.namelist() if n.startswith(('assets/','lib/')) or n.endswith('.dex')};assert actual==expected and z.testzip() is None,'unexpected CI payload';assert not actual.intersection(w.namelist())
 assert z.read('assets/Google-Material-Symbols-LICENSE.txt')==pathlib.Path('android/licenses/Google-Material-Symbols-LICENSE.txt').read_bytes(),'icon license mismatch'
 font=z.read('assets/fonts/fredoka.ttf');license=z.read('assets/Fredoka-LICENSE.txt')
 assert hashlib.sha256(font).hexdigest()=='2ba02e68b152868aef9ba28e24b3648c7d457fe6f25c761f2c2c53fb61a73fc8' and font==pathlib.Path('android/assets/fonts/fredoka.ttf').read_bytes(),'Fredoka source mismatch'
 assert hashlib.sha256(license).hexdigest()=='5c9e7eee5c6b25f4b05b8d53b2e470ea4962f9ced742d044a98f7d95d1375bab' and license==pathlib.Path('android/licenses/Fredoka-LICENSE.txt').read_bytes(),'Fredoka license mismatch'
 kato=z.read('assets/kz-cities-kato-20261217.json');assert len(kato)==14688 and hashlib.sha256(kato).hexdigest()=='4152e1d92ef2575fb7e5bdb53f9a3f8b201141c4fac59c6c0b25c7be976e1927' and kato==pathlib.Path('android/assets/kz-cities-kato-20261217.json').read_bytes(),'official city asset mismatch'
 for n in sorted(expected):w.writestr(n,z.read(n),compress_type=zipfile.ZIP_STORED)
 w.writestr('assets/kareta-offline-seed.json',(p/'kareta-offline-seed.json').read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
PY
"$tools/zipalign" -f -P 16 4 "$work/raw.apk" "$work/aligned.apk"
"$tools/aapt2" dump badging "$work/aligned.apk" > "$work/owner.txt"
grep -Fq "application: label='KARETA.KZ' icon='res/drawable/kareta_launcher.xml'" "$work/owner.txt"
python3 - "$lab" "$work/aligned.apk" "$art" <<'PY'
import pathlib,sys,zipfile,hashlib
p=pathlib.Path(sys.argv[3]);a=zipfile.ZipFile(sys.argv[1]);b=zipfile.ZipFile(sys.argv[2]);assert b.testzip() is None
for n in a.namelist():
 if n.startswith(('assets/','lib/')) or n.endswith('.dex'):assert a.read(n)==b.read(n),n
vectors={x for x in a.namelist() if x.startswith('res/drawable/ms_') and x.endswith('.xml')}
assert len(vectors)==23 and vectors=={x for x in b.namelist() if x.startswith('res/drawable/ms_') and x.endswith('.xml')},'Material Symbols missing'
for n in vectors:assert a.read(n)==b.read(n),n
for n in ('kareta_logo_full.png','kareta_logo_icon.png','reference_promo_oil.jpg','reference_promo_plumbing.jpg'):
 hits=[x for x in b.namelist() if x.startswith('res/') and x.endswith('/'+n)];assert len(hits)==1 and b.read(hits[0])==(p/'drawable-nodpi'/n).read_bytes(),n
assert b.read('assets/kareta-offline-seed.json')==(p/'kareta-offline-seed.json').read_bytes()
assert pathlib.Path(sys.argv[2]).stat().st_size<100_000_000
print('Exact approved icon, header and two demo images; sealed seed and untouched runtime payload PASS.')
PY
"$tools/zipalign" -c -P 16 4 "$work/aligned.apk"
mv -- "$work/aligned.apk" "$out"
