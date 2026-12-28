#!/usr/bin/env bash
# Synthetic UI-only fixture, separate package, no INTERNET or native runtime.
# Not part of normal APK assets; never sign with owner/preview key or publish.
set -euo pipefail
cd "$(dirname "$0")/.."
umask 077
out=$(realpath -m "${1:?new synthetic fixture apk path}")
[[ "$out" == */KARETA-SYNTHETIC-UI-ONLY.apk && ! -e "$out" ]]
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
: "${sdk:?SDK 35 required}"
tools="$sdk/build-tools/35.0.0";android="$sdk/platforms/android-35/android.jar"
test -f "$android" && test -x "$tools/aapt2" && test -x "$tools/d8" && test -x "$tools/apksigner"
work=$(mktemp -d);trap 'rm -rf -- "$work"' EXIT
mkdir -p "$work/classes" "$work/dex" "$work/data"
bash android/fetch-pinned-jars.sh "${KARETA_ANDROID_JAR_CACHE:-target/pinned-android-jars}" "${KARETA_ANDROID_JAR_MODE:-}"
jar_cache=$(realpath "${KARETA_ANDROID_JAR_CACHE:-target/pinned-android-jars}")
zxing="$jar_cache/zxing-core-3.5.3.jar";pires="$jar_cache/obd-java-api-1.0.jar"
production_pin=$(sha256sum android/app/CatalogSeedReader.java|cut -d' ' -f1)
python3 android/tests/generate-service-fixture.py android/app/CatalogSeedReader.java "$work/data"
echo "7b9495068356f3d63bfcf1afc7e3b62fe6763a973cc46a2c97aa7bd8a3994f0f  $work/data/seed.json" | sha256sum -c
# Original source remains untouched. Only the two sealed constants in the
# disposable reader copy differ; every parse/hash/size check is unchanged.
runtime=()
for f in android/app/*.java;do
 case "$f" in *Test.java|*/CatalogSeedReader.java)continue;;esac
 runtime+=("$f")
done
javac --release 8 -encoding UTF-8 -cp "$android:$zxing:$pires" -d "$work/classes" "${runtime[@]}" "$work/data/synthetic/CatalogSeedReader.java"
mapfile -d '' classes < <(find "$work/classes" -name '*.class' -type f -print0)
"$tools/d8" --min-api 28 --lib "$android" --output "$work/dex" "$zxing" "$pires" "${classes[@]}"
python3 - android/app/AndroidManifest.xml "$work/manifest.xml" <<'PY'
from pathlib import Path
import sys
src,out=map(Path,sys.argv[1:]);s=src.read_text()
changes=[('package="org.microcore.genesis.kareta"','package="org.microcore.genesis.kareta.fixture"'),('android:label="KARETA.KZ"','android:label="KARETA SYNTHETIC QA"'),('<uses-permission android:name="android.permission.INTERNET" />','')]
for old,new in changes:
 if s.count(old)!=1:raise RuntimeError('fixture manifest template changed')
 s=s.replace(old,new)
out.write_text(s)
PY
"$tools/aapt2" compile --dir android/res -o "$work/res.zip"
"$tools/aapt2" link -I "$android" --manifest "$work/manifest.xml" -o "$work/raw.apk" "$work/res.zip"
sha256sum -c android/assets/fonts/body-fonts.sha256
python3 - "$work/raw.apk" "$work/dex/classes.dex" "$work/data/seed.json" <<'PY'
from pathlib import Path
import sys,zipfile
out,dex,seed=map(Path,sys.argv[1:])
with zipfile.ZipFile(out,'a') as z:
 z.write(dex,'classes.dex',compress_type=zipfile.ZIP_STORED)
 z.write(seed,'assets/kareta-offline-seed.json',compress_type=zipfile.ZIP_DEFLATED)
 z.write('android/assets/fonts/fredoka.ttf','assets/fonts/fredoka.ttf',compress_type=zipfile.ZIP_STORED)
 z.write('android/assets/fonts/ibm-plex.ttf','assets/fonts/ibm-plex.ttf',compress_type=zipfile.ZIP_STORED)
 z.write('android/assets/fonts/inter.ttf','assets/fonts/inter.ttf',compress_type=zipfile.ZIP_STORED)
 z.write('android/assets/fonts/golos.ttf','assets/fonts/golos.ttf',compress_type=zipfile.ZIP_STORED)
 z.write('android/assets/fonts/noto.ttf','assets/fonts/noto.ttf',compress_type=zipfile.ZIP_STORED)
 z.write('android/assets/fonts/montserrat.ttf','assets/fonts/montserrat.ttf',compress_type=zipfile.ZIP_STORED)
 for p in [Path('android/assets/kz-cities-kato-20261217.json'),Path('android/assets/osk-overview.png'),Path('android/zxing-LICENSE.txt'),*sorted(Path('android/licenses').glob('*LICENSE.txt'))]:
  z.write(p,'assets/'+p.name,compress_type=zipfile.ZIP_STORED)
PY
"$tools/zipalign" -f 4 "$work/raw.apk" "$work/aligned.apk"
keytool -genkeypair -keystore "$work/fixture.p12" -storetype PKCS12 -storepass android -keypass android -alias synthetic-fixture -keyalg RSA -keysize 2048 -validity 2 -dname 'CN=KARETA Synthetic UI Fixture Only' >/dev/null 2>&1
"$tools/apksigner" sign --ks "$work/fixture.p12" --ks-pass pass:android --v4-signing-enabled false --out "$out" "$work/aligned.apk"
"$tools/apksigner" verify "$out";"$tools/zipalign" -c 4 "$out"
"$tools/aapt2" dump badging "$out" > "$work/badging"
"$tools/aapt2" dump permissions "$out" > "$work/permissions"
grep -Fq "package: name='org.microcore.genesis.kareta.fixture'" "$work/badging"
grep -Fq "application: label='KARETA SYNTHETIC QA'" "$work/badging"
if grep -Fq 'android.permission.INTERNET' "$work/permissions";then echo 'Synthetic fixture INTERNET permission refused' >&2;exit 1;fi
[[ "$production_pin" == "$(sha256sum android/app/CatalogSeedReader.java|cut -d' ' -f1)" ]]
echo 'PASS isolated synthetic fixture; no INTERNET, not owner APK; production pin unchanged.'
