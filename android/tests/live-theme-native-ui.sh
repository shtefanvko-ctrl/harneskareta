# Sourced by mandatory Android emulator smoke, using only runner-local synthetic state.
# The companion is signed with exactly the ephemeral UI APK key and is never released.
[[ "${ANDROID_SERIAL:-}" == emulator-5554 ]]
[[ "$("$adb" shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
live_theme_probe="$smoke/live-theme-probe"
mkdir -p "$live_theme_probe/classes" "$live_theme_probe/dex"
cat > "$live_theme_probe/AndroidManifest.xml" <<'MANIFEST'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="org.microcore.ci.livetheme">
 <uses-sdk android:minSdkVersion="28" android:targetSdkVersion="35"/>
 <application android:label="KARETA native theme test"/>
 <instrumentation android:name=".LiveThemeInstrumentation" android:targetPackage="org.microcore.genesis.kareta" android:functionalTest="true"/>
</manifest>
MANIFEST
javac --release 8 -encoding UTF-8 -cp "$androidjar" -d "$live_theme_probe/classes" android/tests/LiveThemeInstrumentation.java
"$tools/d8" --min-api 28 --lib "$androidjar" --output "$live_theme_probe/dex" $(find "$live_theme_probe/classes" -name '*.class' -print)
"$tools/aapt2" link --manifest "$live_theme_probe/AndroidManifest.xml" -I "$androidjar" -o "$live_theme_probe/raw.apk"
(cd "$live_theme_probe/dex" && zip -q -0 "$live_theme_probe/raw.apk" classes.dex)
"$tools/zipalign" -f 4 "$live_theme_probe/raw.apk" "$live_theme_probe/aligned.apk"
"$tools/apksigner" sign --ks "$smoke/smoke.p12" --ks-pass pass:android --out "$live_theme_probe/test.apk" "$live_theme_probe/aligned.apk"
"$tools/apksigner" verify "$live_theme_probe/test.apk"
"$adb" install "$live_theme_probe/test.apk"
# Raw mode is required because pretty stream output omits the terminal session code.
timeout 150 "$adb" shell am instrument -w -r org.microcore.ci.livetheme/.LiveThemeInstrumentation | tee "$smoke/live-theme-native.txt"
grep -Fq 'LIVE_THEME_NATIVE_PASS five tabs' "$smoke/live-theme-native.txt"
grep -Fq 'MASTER_SETTINGS_NATIVE_PASS account route' "$smoke/live-theme-native.txt"
for tab in 0 1 2 3 4;do grep -Fq "tab=$tab PASS" "$smoke/live-theme-native.txt";done
if grep -Fq 'LIVE_THEME_NATIVE_FAIL' "$smoke/live-theme-native.txt";then exit 1;fi
grep -Eq '^INSTRUMENTATION_CODE: -1\s*$' "$smoke/live-theme-native.txt"
"$adb" uninstall org.microcore.ci.livetheme
"$adb" shell am force-stop org.microcore.genesis.kareta
