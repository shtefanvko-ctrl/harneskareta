#!/usr/bin/env bash
# UI-only x86 Android emulator smoke: same Java DEX/resources, no ARM JNI or private data.
# Not a hardware, full APK, Bluetooth or release-signing test.
set -euo pipefail
apk="$(realpath "${1:?CI android artifact APK}")"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
: "${sdk:?Android SDK required}"
smoke="$(mktemp -d "${RUNNER_TEMP:-/tmp}/kareta-ui.XXXXXX")"
adb="$sdk/platform-tools/adb"
emulator="$sdk/emulator/emulator"
tools="$sdk/build-tools/35.0.0"
avd=karetaUiSmoke
# Keep SDK manager and emulator on the same explicit runner-local AVD directory.
export ANDROID_USER_HOME="$smoke/android-home"
export ANDROID_EMULATOR_HOME="$ANDROID_USER_HOME"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
emu_pid=
cleanup(){
  status=$?
  if [[ "$status" != 0 ]]; then
    echo "UI smoke failed (exit $status); emulator diagnostics follow."
    if [[ -s "$smoke/ui.xml" ]]; then cat "$smoke/ui.xml"; fi
    if [[ -f "$smoke/emulator.log" ]]; then tail -200 "$smoke/emulator.log"; fi
    timeout 10 "$adb" devices -l || true
    if [[ -f "$smoke/runtime.txt" ]]; then cat "$smoke/runtime.txt"; else timeout 15 "$adb" -s emulator-5554 logcat -d -s AndroidRuntime:E || true; fi
  fi
  if [[ -n "$emu_pid" ]]; then timeout 10 "$adb" -s emulator-5554 emu kill >/dev/null 2>&1 || true; kill "$emu_pid" 2>/dev/null || true; fi
}
trap cleanup EXIT
trap 'echo "Failed command at line $LINENO: $BASH_COMMAND"' ERR
sdkmanager="$(command -v sdkmanager || true)"
avdmanager="$(command -v avdmanager || true)"
if [[ -z "$sdkmanager" ]]; then sdkmanager="$sdk/cmdline-tools/latest/bin/sdkmanager";fi
if [[ -z "$avdmanager" ]]; then avdmanager="$sdk/cmdline-tools/latest/bin/avdmanager";fi
test -x "$sdkmanager" && test -x "$avdmanager"
test -e /dev/kvm || { echo "KVM unavailable on this hosted runner";exit 2; }
# Runner-only access; don't change owner devices or use any production credentials.
sudo chmod a+rw /dev/kvm
# Runner 51652727317 showed QEMU loader exit 127: libpulse.so.0 is absent.
# Even -no-audio does not remove this dynamic ELF dependency.
if ! ldconfig -p | grep -F 'libpulse.so.0' >/dev/null; then
  sudo apt-get update
  sudo apt-get install -y --no-install-recommends libpulse0
fi
ldconfig -p | grep -F 'libpulse.so.0' 
"$sdkmanager" --install 'platform-tools' 'build-tools;35.0.0' 'platforms;android-35' 'emulator' 'system-images;android-35;default;x86_64'
echo no | "$avdmanager" create avd --force -n "$avd" -k 'system-images;android-35;default;x86_64' -p "$ANDROID_AVD_HOME/$avd.avd"
echo "AVD manager sees:"
"$avdmanager" list avd
echo "Explicit AVD data directory:"
ls -la "$ANDROID_AVD_HOME"
"$emulator" -version
"$emulator" -accel-check
"$adb" start-server
export ANDROID_SERIAL=emulator-5554
echo "Emulator sees:"
"$emulator" -list-avds | tee "$smoke/avd-list.txt"
if ! grep -Fx "$avd" "$smoke/avd-list.txt"; then
    echo "AVD not visible under ANDROID_AVD_HOME=$ANDROID_AVD_HOME"
    exit 3
fi
python3 - "$apk" "$smoke/ui-unsigned.apk" <<'PY'
import sys,zipfile
with zipfile.ZipFile(sys.argv[1]) as src,zipfile.ZipFile(sys.argv[2],'w') as out:
 for info in src.infolist():
  if info.filename.startswith(('lib/','META-INF/')):continue
  out.writestr(info,src.read(info))
 assert 'classes.dex' in out.namelist() and 'AndroidManifest.xml' in out.namelist()
PY
"$tools/zipalign" -f 4 "$smoke/ui-unsigned.apk" "$smoke/ui-aligned.apk"
keytool -genkeypair -keystore "$smoke/smoke.p12" -storetype PKCS12 -storepass android -keypass android -alias ui-smoke -keyalg RSA -keysize 2048 -validity 2 -dname 'CN=KARETA UI CI only'
"$tools/apksigner" sign --ks "$smoke/smoke.p12" --ks-pass pass:android --out "$smoke/ui-test.apk" "$smoke/ui-aligned.apk"
"$tools/apksigner" verify "$smoke/ui-test.apk"
"$emulator" -avd "$avd" -port 5554 -no-window -no-snapshot -no-audio -no-boot-anim -gpu swiftshader -feature -Vulkan -accel on -verbose >"$smoke/emulator.log" 2>&1 &
emu_pid=$!
# A dead emulator must fail immediately, not silently wait for ADB.
deadline=$((SECONDS+300))
until [[ "$(timeout 8 "$adb" get-state 2>/dev/null || true)" == device ]]; do
  kill -0 "$emu_pid" 2>/dev/null || { echo "Emulator exited before ADB"; wait "$emu_pid" || true; exit 2; }
  (( SECONDS < deadline )) || { echo "ADB device timeout"; exit 124; }
  sleep 3
done
deadline=$((SECONDS+300))
until [[ "$(timeout 8 "$adb" shell getprop sys.boot_completed 2>/dev/null | tr -d "\r" || true)" == 1 ]]; do
  kill -0 "$emu_pid" 2>/dev/null || { echo "Emulator exited before boot completed"; exit 2; }
  (( SECONDS < deadline )) || { echo "Android boot timeout"; exit 124; }
  sleep 3
done
"$adb" shell input keyevent 82
"$adb" shell svc wifi disable
"$adb" shell svc data disable
"$adb" install "$smoke/ui-test.apk"
# New release identity must coexist with, not replace, the legacy .85 package.
"$tools/aapt2" dump badging "$apk" > "$smoke/badging.txt"
grep -E "^package: name='org.microcore.genesis.kareta' versionCode='[0-9]+' versionName='[^']+'" "$smoke/badging.txt"
"$adb" shell dumpsys package org.microcore.genesis.kareta > "$smoke/package.txt"
version_code=$(sed -nE "s/^package: .*versionCode='([0-9]+)'.*/\1/p" "$smoke/badging.txt")
[[ "$version_code" =~ ^[0-9]+$ ]]
grep -E "^ *versionCode=$version_code( |$)" "$smoke/package.txt"
echo 'Separate installed release package and matching versionCode PASS.'
# Independent, runner-only Android 15 IME control. It is never included in KARETA.
# No theme overrides, no custom system bar flags, no permissions, no network.
# Compare the same system-owned navigation strip to distinguish platform IME
# contrast failures from an app regression. Actual KARETA app-owned bars stay strict.
probe="$smoke/ime-control"
mkdir -p "$probe/classes" "$probe/dex"
cat > "$probe/AndroidManifest.xml" <<'PROBEMANIFEST'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="org.microcore.ci.imecontrol" android:versionCode="1" android:versionName="1">
 <uses-sdk android:minSdkVersion="28" android:targetSdkVersion="35"/>
 <application android:label="Stock IME control" android:theme="@android:style/Theme.Material.Light.NoActionBar">
  <activity android:name=".Control" android:exported="true" android:windowSoftInputMode="adjustResize|stateAlwaysVisible"/>
 </application>
</manifest>
PROBEMANIFEST
cat > "$probe/Control.java" <<'PROBEJAVA'
package org.microcore.ci.imecontrol;
public final class Control extends android.app.Activity {
 @Override public void onCreate(android.os.Bundle b){
  super.onCreate(b);
  android.widget.LinearLayout body=new android.widget.LinearLayout(this);body.setOrientation(1);
  android.widget.EditText edit=new android.widget.EditText(this);edit.setHint("Stock IME control");
  edit.setSingleLine(true);body.addView(edit,new android.widget.LinearLayout.LayoutParams(-1,64));
  setContentView(body);edit.requestFocus();
  edit.postDelayed(()->((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(edit,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT),300);
 }
}
PROBEJAVA
androidjar="$sdk/platforms/android-35/android.jar"
javac --release 8 -cp "$androidjar" -d "$probe/classes" "$probe/Control.java"
"$tools/d8" --min-api 28 --lib "$androidjar" --output "$probe/dex" "$probe/classes/org/microcore/ci/imecontrol/Control.class"
"$tools/aapt2" link --manifest "$probe/AndroidManifest.xml" -I "$androidjar" -o "$probe/raw.apk"
(cd "$probe/dex" && zip -q -0 "$probe/raw.apk" classes.dex)
"$tools/zipalign" -f 4 "$probe/raw.apk" "$probe/aligned.apk"
"$tools/apksigner" sign --ks "$smoke/smoke.p12" --ks-pass pass:android --out "$probe/control.apk" "$probe/aligned.apk"
"$adb" install "$probe/control.apk"
"$adb" shell am start -W -n org.microcore.ci.imecontrol/.Control
sleep 3
"$adb" shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | grep -F 'org.microcore.ci.imecontrol/.Control'
"$adb" shell input tap 100 45
sleep 2
# The shell dumps only synthetic runner state. Persist a narrow ownership receipt,
# not full keyboard/account information. Never treat lack of proof as external.
ime_receipt(){
 local label="$1" file="$smoke/ime-$1.txt"
 "$adb" shell dumpsys input_method > "$smoke/ime-full-$1.txt"
 "$adb" shell dumpsys activity service com.android.systemui/.SystemUIService > "$smoke/sysui-full-$1.txt" || true
 { grep -E 'mInputShown=true|mIsInputViewShown=true|mShowRequested=true' "$smoke/ime-full-$1.txt" | head -3 || true
   grep -E 'mCurMethodId=' "$smoke/ime-full-$1.txt" | head -1 || true
   grep -E 'mNavbarColorManagedByIme=|mHasLightNavigationBar=|mNavigationLight=' "$smoke/sysui-full-$1.txt" | head -12 || true
 } > "$file"
 echo "IME CONTEXT $label";cat "$file"
}
ime_receipt control
grep -Eq 'mInputShown=true|mIsInputViewShown=true|mShowRequested=true' "$smoke/ime-control.txt"
"$adb" exec-out screencap > "$smoke/ime-control.raw"
visual_dir="${KARETA_UI_SCREENSHOTS:-$smoke/screenshots}"
mkdir -p "$visual_dir"
"$adb" exec-out screencap -p > "$visual_dir/ime-control.png"
"$adb" shell am force-stop org.microcore.ci.imecontrol
"$adb" uninstall org.microcore.ci.imecontrol
sleep 1
"$adb" logcat -c
"$adb" shell am start -W -n org.microcore.genesis.kareta/org.microcore.genesis.lab.MainActivity | tee "$smoke/start.txt"
sleep 5
"$adb" shell pidof org.microcore.genesis.kareta
"$adb" shell dumpsys activity activities > "$smoke/activity.txt"
grep -E 'topResumedActivity|mResumedActivity' "$smoke/activity.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.MainActivity'
"$adb" logcat -d -s AndroidRuntime:E >"$smoke/runtime.txt"
if grep -q 'Process: org.microcore.genesis.kareta' "$smoke/runtime.txt";then cat "$smoke/runtime.txt";exit 1;fi
"$adb" shell uiautomator dump /sdcard/kareta-ui.xml >/dev/null
"$adb" pull /sdcard/kareta-ui.xml "$smoke/ui.xml" >/dev/null
grep -Eiq 'карета|kareta|гермес|каталоги|мой мир|разрешен|первый запуск' "$smoke/ui.xml"
echo 'Android UI-only x86 cold launch PASS; physical ARM device and JNI excluded.'

# .83 user-facing account entry: dismiss optional first-access explanation,
# tap through the actual UI (do not invoke a private Activity from adb).
ui_dump(){
  "$adb" shell uiautomator dump /sdcard/kareta-ui.xml >/dev/null
  "$adb" pull /sdcard/kareta-ui.xml "$smoke/ui.xml" >/dev/null
}
tap_label(){
  local coords
  coords="$(python3 - "$smoke/ui.xml" "$1" <<'PY'
import sys,re,xml.etree.ElementTree as E
root=E.parse(sys.argv[1]).getroot(); label=sys.argv[2].casefold()
for n in root.iter('node'):
 if label not in [n.attrib.get('text','').casefold(),n.attrib.get('content-desc','').casefold()]:continue
 m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.attrib.get('bounds',''))
 if not m:continue
 a,b,c,d=map(int,m.groups())
 if c>a and d>b:
  print((a+c)//2,(b+d)//2);break
else:sys.exit(1)
PY
)" || return 1
  read -r x y <<< "$coords"
  "$adb" shell input tap "$x" "$y"
  sleep 1
}
# Use the actual visible vertical scroll pane; a fixed screen percentage can land on the taller bottom bar.
ui_swipe(){
  local coords x y1 y2
  coords="$(python3 - "$smoke/ui.xml" "$1" <<'PYSCROLL'
import re,sys,xml.etree.ElementTree as E
candidates=[]
for n in E.parse(sys.argv[1]).getroot().iter("node"):
 a=n.attrib
 if a.get("scrollable")!="true":continue
 m=re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]",a.get("bounds",""))
 if m:
  x,y,r,b=map(int,m.groups())
  if r-x>=48 and b-y>=80:candidates.append(((r-x)*(b-y),x,y,r,b))
assert candidates,"No visible scrollable pane"
_,x,y,r,b=max(candidates)
top=y+(b-y)//6;bottom=b-(b-y)//6
if sys.argv[2]=="down":top,bottom=bottom,top
print((x+r)//2,bottom,top)
PYSCROLL
)" || return 1
  read -r x y1 y2 <<< "$coords"
  "$adb" shell input swipe "$x" "$y1" "$x" "$y2" 350
  sleep 1
}
ui_dump
# Fresh app opens a visual explanation, not a system grant prompt.
# Both consent choices must be accessible without scrolling the action footer.
visual_dir="${KARETA_UI_SCREENSHOTS:-$smoke/screenshots}"
mkdir -p "$visual_dir"
# Actual fresh intro, glyph group accessible and Start target independent of animation.
grep -Fq 'KARETA.KZ' "$smoke/ui.xml"
grep -Fq 'СЕРВИС УСЛУГ' "$smoke/ui.xml"
grep -Fq 'Полный контроль вашего авто и дома' "$smoke/ui.xml"
python3 - "$smoke/ui.xml" <<'PYINTRO'
import sys,xml.etree.ElementTree as E,re
a=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
n=[n for n in a if n.get('text')=='Начать' and n.get('clickable')=='true' and n.get('enabled')=='true']
assert len(n)==1,n
l,t,r,b=map(int,re.findall(r'\d+',n[0]['bounds']));assert b-t>=48 and r-l>=48,n
PYINTRO
initial_bars_receipt(){
  local tag="$1"
  "$adb" exec-out screencap > "$smoke/$tag.raw"
  python3 android/tests/check-initial-system-bars.py "$smoke/$tag.raw"
}
"$adb" exec-out screencap -p > "$visual_dir/first-launch-intro.png"
initial_bars_receipt first-launch-intro
"$adb" shell am force-stop org.microcore.genesis.kareta
"$adb" shell settings put global animator_duration_scale 0
"$adb" shell settings put system font_scale 1.30
"$adb" shell am start -W -n org.microcore.genesis.kareta/org.microcore.genesis.lab.MainActivity >/dev/null
sleep 2;ui_dump
grep -Fq 'Начать' "$smoke/ui.xml"
grep -Fq 'Полный контроль вашего авто и дома' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/first-launch-reduced-motion.png"
initial_bars_receipt first-launch-reduced-motion
tap_label 'Начать';ui_dump
"$adb" shell settings put global animator_duration_scale 1
# First run uses an explicit local preference; no authorization or permission.
setup_tap(){
  local target="$1"
  for attempt in $(seq 1 9);do
    ui_dump
    if tap_label "$target";then ui_dump;return 0;fi
    ui_swipe up
  done
  echo "First setup target unavailable: $target";return 1
}
setup_roles_check(){
  local found="$smoke/setup-roles.txt";: > "$found"
  for attempt in $(seq 1 8);do
    ui_dump
    python3 - "$smoke/ui.xml" "$found" <<'PYROLE'
import sys,re,xml.etree.ElementTree as E
roles=['Клиент. Мой автомобиль','Мастер. Заказы и расписание','Автосервис. Команда и заявки','Магазин. Товары и склад']
nodes=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
for name in roles:
 hits=[n for n in nodes if n.get('content-desc')==name and n.get('clickable')=='true' and n.get('enabled')=='true']
 assert len(hits)<=1,(name,hits)
 if hits:
  l,t,r,b=map(int,re.findall(r'\d+',hits[0]['bounds']))
  if r-l>=48 and b-t>=80:
   with open(sys.argv[2],'a') as f:f.write(name+'\n')
PYROLE
    if [[ "$(sort -u "$found" | wc -l)" -eq 4 ]];then break;fi
    ui_swipe up
  done
  [[ "$(sort -u "$found" | wc -l)" -eq 4 ]]
}
grep -Fq 'КТО ВЫ?' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/first-setup-role.png"
setup_roles_check
setup_tap 'Магазин. Товары и склад'
python3 - "$smoke/ui.xml" <<'PYROLESELECT'
import sys,xml.etree.ElementTree as E
a=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
assert any(n.get('content-desc')=='Магазин. Товары и склад' and n.get('selected')=='true' for n in a)
PYROLESELECT
# Restart from the unconfirmed role stage: no role/theme/font or permission saved.
"$adb" shell am force-stop org.microcore.genesis.kareta
"$adb" shell am start -W -n org.microcore.genesis.kareta/org.microcore.genesis.lab.MainActivity >/dev/null
sleep 2;ui_dump
grep -Fq 'КТО ВЫ?' "$smoke/ui.xml"
python3 - "$smoke/ui.xml" <<'PYROLEDEFAULT'
import sys,xml.etree.ElementTree as E
a=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
assert any(n.get('content-desc')=='Клиент. Мой автомобиль' and n.get('selected')=='true' for n in a)
PYROLEDEFAULT
setup_tap 'Продолжить'
grep -Fq 'ОФОРМЛЕНИЕ' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/first-setup-theme-graphite.png"
# Explicitly pick brand for the previously pinned brand/other-theme test matrix.
setup_tap 'Фирменная Карета'
"$adb" exec-out screencap -p > "$visual_dir/first-setup-theme-brand.png"
setup_tap 'Назад'
grep -Fq 'КТО ВЫ?' "$smoke/ui.xml"
setup_tap 'Продолжить';setup_tap 'Фирменная Карета';setup_tap 'Продолжить'
grep -Fq 'ШРИФТ' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/first-setup-font.png"
setup_tap 'IBM Plex Sans'
setup_tap 'К разрешениям'
sleep 2;ui_dump
echo 'Actual first setup: four nonzero role cards, restart prior to confirmation, back, explicit brand/font before optional access PASS.'
grep -Fq 'Доступы Кареты' "$smoke/ui.xml"
grep -Fq 'Настроить доступы'  "$smoke/ui.xml"
grep -Fq 'Не сейчас' "$smoke/ui.xml"
grep -Fq 'Официальные правила пока готовятся.' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/first-access-initial.png"
initial_bars_receipt first-access-initial
"$adb" exec-out screencap > "$smoke/first-access-raw.bin"
python3 - "$smoke/first-access-raw.bin" "$smoke/ui.xml" <<'PYINTROICONS'
import struct,sys,re,xml.etree.ElementTree as E
raw=open(sys.argv[1],"rb").read();w,h,fmt=struct.unpack_from("<III",raw);offset=len(raw)-w*h*4
assert fmt in (1,2) and offset in (12,16),(w,h,fmt,offset)
nodes=[n.attrib for n in E.parse(sys.argv[2]).getroot().iter('node')]
a=[n for n in nodes if n.get('text')=='Настроить доступы' and n.get('clickable')=='true']
assert len(a)==1,a
cut=int(re.findall(r'\d+',a[0]['bounds'])[1])
rows=[]
for y in range(24,max(24,cut-4)):
 total=0
 for x in range(6,min(w//4,72)):
  i=offset+(y*w+x)*4;r,g,b=raw[i:i+3]
  if r>=225 and 80<=g<=130 and b<=45:total+=1
 if total>=2:rows.append(y)
bands=[]
for y in rows:
 if not bands or y>bands[-1][-1]+2:bands.append([y])
 else:bands[-1].append(y)
# At least two separate bright icon glyphs before the action footer, not the orange button.
assert len([b for b in bands if len(b)>=4])>=2,(bands,cut,w,h)
print("Initial access actual orange icon pixels PASS")
PYINTROICONS
tap_label 'Не сейчас'
ui_dump
if grep -Fq 'Доступы Кареты' "$smoke/ui.xml";then exit 1;fi
# No permission granted by a presentation-only dismissal.
"$adb" shell dumpsys package org.microcore.genesis.kareta > "$smoke/first-access-permissions.txt"
python3 - "$smoke/first-access-permissions.txt" <<'PYPERM'
import sys,re
s=open(sys.argv[1]).read()
assert 'Package [org.microcore.genesis.kareta]' in s,'installed package not found'
for name in ('CAMERA','READ_CONTACTS','ACCESS_COARSE_LOCATION','POST_NOTIFICATIONS'):
 assert 'android.permission.'+name in s,(name,'permission missing from package')
 assert not re.search(r'android\.permission\.'+name+r': granted=true',s),(name,'unexpected grant')
PYPERM
echo 'First access dismissal leaves Android permissions unchanged PASS.'
"$adb" shell settings put system font_scale 1.00
sleep 2;ui_dump
nav_contrast(){
  "$adb" exec-out screencap -p > "$visual_dir/nav-contrast-$1.png"
  "$adb" exec-out screencap > "$smoke/nav-raw.bin"
  if [[ "$1" == *-ime ]];then ime_receipt "$1";fi
  if ! python3 - "$smoke/nav-raw.bin" "$1" "$smoke" <<'PYNAVPIXEL'
import struct,sys,re,pathlib
raw=open(sys.argv[1],"rb").read()
w,h,fmt=struct.unpack_from("<III",raw)
assert (w,h)==(320,640) and fmt in (1,2),(w,h,fmt)
offset=len(raw)-w*h*4
assert offset in (12,16),offset
def pixel(x,y):
 i=offset+(y*w+x)*4
 return raw[i:i+3]
def lum(rgb):
 a=[v/255 for v in rgb]
 a=[v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4 for v in a]
 return sum(x*y for x,y in zip(a,(.2126,.7152,.0722)))
def contrast(a,b):
 x,y=sorted((lum(a),lum(b)))
 return (y+.05)/(x+.05)
background=pixel(160,600)
ratios=[contrast(background,pixel(x,616)) for x in (70,160,250)]
if min(ratios)>=3:
 print("Actual system navigation contrast",sys.argv[2],[round(r,2) for r in ratios],"PASS")
else:
 # A proved external IME failure is recorded separately, never labelled PASS.
 # All ordinary KARETA bars are strictly gated. This exception requires exact
 # same physical nav colors as independent stock control, both IME owners true,
 # visible keyboard and same IME identifier. If uncertain, fail unchanged.
 tag=sys.argv[2];root=pathlib.Path(sys.argv[3])
 assert tag in ("city-ime","masters-ime"),(tag,list(background),ratios)
 def context(name):
  s=(root/("ime-"+name+".txt")).read_text()
  m=re.search(r"mCurMethodId=([^\s]+)",s)
  return (m.group(1) if m else None, bool(re.search(r"mNavbarColorManagedByIme=true",s)), bool(re.search(r"mInputShown=true|mIsInputViewShown=true|mShowRequested=true",s)))
 a, b=context("control"),context(tag)
 assert a[0] and a==b and a[1] and a[2],(tag,"unproved IME control",a,b)
 ctrl=(root/"ime-control.raw").read_bytes();cw,ch,cf=struct.unpack_from("<III",ctrl)
 assert (cw,ch,cf)==(w,h,fmt)
 co=len(ctrl)-w*h*4;assert co in (12,16)
 def cp(x,y):
  i=co+(y*w+x)*4;return ctrl[i:i+3]
 points=[(160,600),(70,616),(160,616),(250,616)]
 assert all(cp(x,y)==pixel(x,y) for x,y in points),(tag,"differs from independent stock control",list(background),ratios,[list(cp(x,y)) for x,y in points])
 print("EXTERNAL IME CONTRAST LIMITATION",tag,[round(r,2) for r in ratios],"same IME-managed strip as independent stock control; not an app-owned contrast pass")

PYNAVPIXEL
  then
    "$adb" shell dumpsys window displays > "$smoke/nav-contrast-$1-window.txt" || true
    grep -E 'mNavBarColorWindowCandidate|mNavBarBackgroundWindowCandidate|mInputMethodWindow|mLastAppearance' "$smoke/nav-contrast-$1-window.txt" || true
    return 1
  fi
}
nav_contrast pre-city
# App-owned modal: exact header interaction, repeated open/back/close, no location
# permission request or city mutation merely from viewing the choices.
# Strict app-owned floating-dialog contrast, including the expanded 480x800
# fixture. Three-button icon x coordinates are fixed by this emulator density;
# actual modal pixels are sampled at the same verified glyph centers.
modal_nav_contrast(){
  "$adb" exec-out screencap > "$smoke/modal-nav.raw"
  python3 - "$smoke/modal-nav.raw" "$1" <<'PYMODALPIXEL'
import struct,sys
raw=open(sys.argv[1],"rb").read()
w,h,fmt=struct.unpack_from("<III",raw)
assert (w,h) in ((320,640),(480,800)) and fmt in (1,2),(w,h,fmt)
offset=len(raw)-w*h*4
assert offset in (12,16),offset
def pixel(x,y):
 i=offset+(y*w+x)*4
 return raw[i:i+3]
def lum(rgb):
 a=[v/255 for v in rgb]
 a=[v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4 for v in a]
 return sum(x*y for x,y in zip(a,(.2126,.7152,.0722)))
def contrast(a,b):
 x,y=sorted((lum(a),lum(b)))
 return (y+.05)/(x+.05)
bg=pixel(160,h-40)
ratios=[contrast(bg,pixel(x,h-24)) for x in (70,160,250)]
assert min(ratios)>=3,(sys.argv[2],list(bg),[round(r,2) for r in ratios])
print("Actual floating modal system navigation contrast",sys.argv[2],[round(r,2) for r in ratios],"PASS")
PYMODALPIXEL
}
city_modal_open(){
  local coords
  coords="$(python3 - "$smoke/ui.xml" <<'PYCITY'
import sys,re,xml.etree.ElementTree as E
for n in E.parse(sys.argv[1]).getroot().iter('node'):
 a=n.attrib
 if a.get('clickable')!='true' or 'выбрать или определить город' not in a.get('content-desc','').casefold(): continue
 m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',a.get('bounds',''))
 if m:
  x,y,r,b=map(int,m.groups());print((x+r)//2,(y+b)//2);break
else:sys.exit('City header not found')
PYCITY
  )"
  read -r x y <<< "$coords"
  "$adb" shell input tap "$x" "$y"
  sleep 1
  ui_dump
  python3 - "$smoke/ui.xml" <<'PYMODAL'
import sys,xml.etree.ElementTree as E
a=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
for s in ('Определить автоматически','Сохранить введённое','Закрыть'):
 hits=[n for n in a if n.get('clickable')=='true' and (n.get('text')==s or n.get('content-desc','').startswith(s))]
 assert len(hits)==1,(s,hits)
assert not any('Разрешить'==n.get('text') for n in a)
assert any('90 из 90 городов' in n.get('text','') for n in a),a
PYMODAL
}
city_modal_open
"$adb" exec-out screencap -p > "$visual_dir/city-modal-brand.png"
modal_nav_contrast city-brand
tap_label 'Закрыть'
ui_dump
grep -Fq 'package="org.microcore.genesis.kareta"' "$smoke/ui.xml"
city_modal_open
"$adb" shell input keyevent 4
sleep 1
ui_dump
echo 'City modal open/close/reopen/back, one action each and no permission prompt PASS.'
# Search by actual KATO code with the soft keyboard visible, select from official list.
city_modal_open
tap_label 'Город или регион'
"$adb" shell input text 631010000
sleep 2
ui_dump
grep -Fq '1 из 90 городов' "$smoke/ui.xml"
grep -Fq 'Усть-Каменогорск' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/city-search-keyboard.png"
nav_contrast city-ime
# Select the visible result without dismissing the dialog. Back can close a
# dialog when a hardware keyboard is configured; click path is the real goal.
coords="$(python3 - "$smoke/ui.xml" <<'PYCITYSELECT'
import re,sys,xml.etree.ElementTree as E
a=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node') if n.attrib.get('clickable')=='true' and n.attrib.get('content-desc','').startswith('Усть-Каменогорск.')]
assert len(a)==1,a
m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',a[0]['bounds']);x,y,r,b=map(int,m.groups());print((x+r)//2,(y+b)//2)
PYCITYSELECT
)"
read -r x y <<< "$coords"
"$adb" shell input tap "$x" "$y"
sleep 1
ui_dump
grep -Fq 'Город: Усть-Каменогорск' "$smoke/ui.xml"
city_modal_open
"$adb" shell input keyevent 4
sleep 1
ui_dump
echo 'Official 90-city offline list, search, actual local selection and restoration PASS.'
nav_contrast after-city

# Insert after city test and before bottom navigation test in current smoke.
# Native notification permission stays untouched; no push or requests sent.
notices_open(){
  ui_dump
  tap_label 'Уведомления'
  ui_dump
  python3 - "$smoke/ui.xml" <<'PYNOTICE'
import sys,re,xml.etree.ElementTree as E
a=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
assert any(n.get('text')=='Уведомления сервера пока не подключены.' for n in a),a
for title in ('Мои заявки','Настройки уведомлений','Закрыть'):
 hits=[n for n in a if n.get('clickable')=='true' and (n.get('text')==title or n.get('content-desc','').startswith(title+'.'))]
 assert len(hits)==1,(title,hits)
 x,y,r,b=map(int,re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',hits[0]['bounds']).groups())
 assert r>x and b>y,(title,hits)
assert not any(n.get('text')=='Разрешить' for n in a)
PYNOTICE
}
notices_open
"$adb" exec-out screencap -p > "$visual_dir/notices-brand.png"
modal_nav_contrast notices-brand
tap_label 'Закрыть'
ui_dump
grep -Fq 'package="org.microcore.genesis.kareta"' "$smoke/ui.xml"
notices_open
"$adb" shell input keyevent 4
sleep 1
ui_dump
notices_open
tap_label 'Мои заявки'
ui_dump
grep -Fq 'Пока нет черновика' "$smoke/ui.xml"
"$adb" shell input keyevent 4
sleep 1
ui_dump
echo 'Notifications actual modal close/back/reopen and local order entry PASS; no push sent.'
# Insert after notifications test. In theme chooser replace the old tap_label
# 'Меню: площадки и связь' with tap_label 'Меню настроек'; then enter
# 'Настройки приложения' before 'Темы оформления'. Do not replace full old smoke.
burger_open(){
 ui_dump
 tap_label 'Меню настроек'
 ui_dump
}
burger_visible_rows(){
 python3 - "$smoke/ui.xml" "$1" <<'PYBURGER'
import sys,re,xml.etree.ElementTree as E
names=['Настройки приложения','Уведомления','Диагностика автомобиля ELM327','Правила','Подключить сервер по QR','Карты','Состояние сервера']
nodes=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node') if n.attrib.get('clickable')=='true']
for n in nodes:
 t=n.get('text','') or n.get('content-desc','')
 if not t or t=='Закрыть':continue
 assert any(t==v or t.startswith(v+'.') for v in names),(t,n)
for v in names:
 hits=[n for n in nodes if n.get('text')==v or n.get('content-desc','')==v or n.get('content-desc','').startswith(v+'.')]
 assert len(hits)<=1,(v,hits)
 if hits:
  x,y,r,b=map(int,re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',hits[0]['bounds']).groups())
  if r>x and b>y:print(v)
PYBURGER
}
burger_open
"$adb" exec-out screencap -p > "$visual_dir/burger-top.png"
modal_nav_contrast burger-top
burger_rows="$smoke/burger-rows.txt";: > "$burger_rows"
for attempt in $(seq 1 4);do
 burger_visible_rows "$attempt" >> "$burger_rows"
 if grep -Fxq 'Состояние сервера' "$burger_rows" && grep -Fxq 'Настройки приложения' "$burger_rows";then break;fi
 ui_swipe up
 ui_dump
done
"$adb" exec-out screencap -p > "$visual_dir/burger-bottom.png"
modal_nav_contrast burger-bottom
for name in 'Настройки приложения' 'Уведомления' 'Диагностика автомобиля ELM327' 'Правила' 'Подключить сервер по QR' 'Карты' 'Состояние сервера';do
 grep -Fxq "$name" "$burger_rows"
done
"$adb" shell input keyevent 4
sleep 1
ui_dump
burger_open
tap_label 'Настройки приложения'
ui_dump
grep -Fq 'Темы оформления' "$smoke/ui.xml"
tap_label 'Закрыть'
ui_dump
echo 'Settings-only burger has seven entries and one server-QR action; no scanner opened.'
# Map download has its own passive scope entry. No scan, permission or service
# until pairing via Settings and then a separate explicit request.
geo_entry_open(){
 local attempt
 burger_open
 for attempt in $(seq 1 5);do
  if tap_label 'Карты';then break;fi
  ui_swipe up
  ui_dump
 done
 ui_dump
 grep -Fq 'Загрузить географию и карту' "$smoke/ui.xml"
 tap_label 'Загрузить географию и карту'
 ui_dump
 "$adb" shell dumpsys activity activities > "$smoke/geo-entry-activity.txt"
 grep -E 'topResumedActivity|mResumedActivity' "$smoke/geo-entry-activity.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.CatalogRouteActivity'
}
# Confirm the native source modal through both real map entry points.
# No coordinate action, location permission, download, or external app.
map_source_modal_verify(){
 local tag="$1"
 ui_dump
 grep -Fq 'Источник карты' "$smoke/ui.xml"
 python3 - "$smoke/ui.xml" <<'PYMAPSOURCE'
import sys,xml.etree.ElementTree as E
a=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
labels={n.get('text','') for n in a}
unavailable='Проверенная карта пока недоступна.' in labels
available='Снимок карты' in labels and 'Лицензия и источник' in labels
assert unavailable != available,(unavailable,available,labels)
assert sum(n.get('text')=='Закрыть' and n.get('clickable')=='true' for n in a)==1
assert not any(n.get('text') in ('Снимок карты','Лицензия и источник','Карта недоступна') and n.get('clickable')=='true' for n in a)
PYMAPSOURCE
 "$adb" exec-out screencap -p > "$visual_dir/map-source-$tag.png"
 modal_nav_contrast "map-source-$tag"
 tap_label 'Закрыть'
 ui_dump
 if grep -Fq 'text="Источник карты"' "$smoke/ui.xml";then return 1;fi
}
# The existing map route intentionally selects Home (MainActivity.openMap).
# Remember which actual bottom-bar tab the caller was on so this independent
# source-modal test cannot change the state tested by the following theme gate.
map_nav_snapshot(){
 python3 - "$smoke/ui.xml" "${1:-}" <<'PYMAPNAV'
import sys,re,xml.etree.ElementTree as E
names=["Главная","Мастера","Услуги","Сообщество","Мой аккаунт"]
found=[]
for n in E.parse(sys.argv[1]).getroot().iter('node'):
 a=n.attrib
 if a.get('content-desc') not in names or a.get('clickable')!='true':continue
 m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',a.get('bounds',''))
 if m:
  x,y,r,b=map(int,m.groups())
  if r>x and b>y:found.append((a,x,y,r,b))
 assert a.get('content-desc') in names
assert found
bottom=max(row[4] for row in found)
bar=sorted((row for row in found if abs(row[4]-bottom)<=4),key=lambda r:r[1])
assert len(bar)==5 and [row[0]['content-desc'] for row in bar]==names
selected=[row[0]['content-desc'] for row in bar if row[0].get('selected')=='true']
assert len(selected)==1,selected
if not sys.argv[2]:
 print(selected[0])
else:
 a,x,y,r,b=next(row for row in bar if row[0]['content-desc']==sys.argv[2])
 print((x+r)//2,(y+b)//2)
PYMAPNAV
}
map_source_capture(){
 local tag="$1" i opened=0 previous coords x y
 previous=$(map_nav_snapshot)
 burger_open
 for i in 1 2 3 4 5;do
  if tap_label 'Карты';then opened=1;break;fi
  ui_swipe up;ui_dump
 done
 [[ "$opened" == 1 ]]
 ui_dump
 tap_label 'Открыть карту'
 ui_dump
 if grep -Fq 'Расскажите Гермесу' "$smoke/ui.xml";then echo 'Hermes exposed over map';return 1;fi
 grep -Fq 'Действия с точкой' "$smoke/ui.xml"
 python3 - "$smoke/ui.xml" <<'PYMAPPOINT'
import sys,xml.etree.ElementTree as E
a=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
assert any(n.get('text')=='Действия с точкой' and n.get('enabled')=='false' for n in a)
PYMAPPOINT
 tap_label '© OpenStreetMap contributors'
 map_source_modal_verify "$tag-full"
 "$adb" shell input keyevent 4
 sleep 1
 ui_dump
 if [[ "$tag" == brand ]];then
  opened=0
  # The small preview attribution must lead to the same modal, not a link.
  for i in 1 2 3 4 5 6 7;do
   if tap_label '© OpenStreetMap';then opened=1;break;fi
   ui_swipe up;ui_dump
  done
  [[ "$opened" == 1 ]]
  map_source_modal_verify "$tag-preview"
  # Return the home scroll before subsequent tests.
  for i in 1 2 3 4 5 6 7;do
   if grep -Fq 'Расскажите Гермесу' "$smoke/ui.xml";then break;fi
   ui_swipe down;ui_dump
  done
 fi
 # Verify the real documented map route before restoring the previous tab.
 [[ "$(map_nav_snapshot)" == 'Главная' ]]
 if [[ "$previous" != 'Главная' ]];then
  coords=$(map_nav_snapshot "$previous")
  read -r x y <<< "$coords"
  "$adb" shell input tap "$x" "$y"
  sleep 1
  ui_dump
  [[ "$(map_nav_snapshot)" == "$previous" ]]
 fi
 echo "Actual map source $tag: read-only modal and guarded point PASS; restored $previous."
}
geo_capture(){
 local tag="$1" attempt
 geo_entry_open
 grep -Fq 'Карты офлайн' "$smoke/ui.xml"
 grep -Fq 'Отдельные пакеты регионов пока не поддерживаются' "$smoke/ui.xml"
 "$adb" exec-out screencap -p > "$visual_dir/map-download-$tag.png"
 "$adb" exec-out screencap > "$smoke/map-background-$tag.raw"
 python3 - "$smoke/map-background-$tag.raw" "$tag" <<'PYGEOBG'
import struct,sys
raw=open(sys.argv[1],'rb').read();w,h,fmt=struct.unpack_from('<III',raw)
assert ((w,h)==((480,800) if sys.argv[2]=='480' else (320,640))) and fmt in (1,2),(w,h,fmt)
off=len(raw)-w*h*4
assert off in (12,16),off
def px(x,y):
 i=off+(y*w+x)*4
 return raw[i:i+3]
# The side gutter of the card region and the empty lower viewport must
# use identical theme surface pixels, not the system default window color.
top=px(2,100);bottom=px(2,h-80)
assert top==bottom,(sys.argv[2],list(top),list(bottom))
print('Full-height GEO background continuity',sys.argv[2],'PASS')
PYGEOBG
 modal_nav_contrast "geo-$tag"

 for attempt in $(seq 1 5);do
  if python3 - "$smoke/ui.xml" <<'PYGEO'
import sys,xml.etree.ElementTree as E
a=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
if not a or any(n.get('package') not in ('','org.microcore.genesis.kareta') for n in a if n.get('package')):print(a);sys.exit(2)
if any(n.get('text','').startswith(('Загрузить только начальный справочник','Загрузить только справочник ошибок OBD','Разрешить загрузку полного снимка','Разрешить получение подписанного списка','Загрузить только географию и карту')) for n in a):print(a);sys.exit(2)
if any(n.get('text','').startswith(('Скопировать запрос для Linux','Подписанный ответ Linux','Проверить ответ','Подтвердить этот маршрут','Остановить и закрыть сеанс')) or n.get('class')=='android.widget.EditText' for n in a):print(a);sys.exit(2)
status=any('Сервер не подключён.' in n.get('text','') for n in a)
buttons=[n for n in a if n.get('text')=='Создать запрос' and n.get('class')=='android.widget.Button']
if not (status and buttons):sys.exit(1)
if len(buttons)!=1 or buttons[0].get('enabled')!='false':print(buttons);sys.exit(2)
PYGEO
  then break;else local rc=$?;if [ "$rc" -ne 1 ];then return "$rc";fi;fi
  ui_swipe up
  ui_dump
 done
 python3 - "$smoke/ui.xml" <<'PYGEOCHECK'
import sys,xml.etree.ElementTree as E
a=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
assert any('Сервер не подключён.' in n.get('text','') for n in a)
assert any(n.get('text')=='Создать запрос' and n.get('enabled')=='false' for n in a)
PYGEOCHECK
 if "$adb" shell pidof org.microcore.genesis.kareta:catalog;then echo 'Unexpected catalog worker';return 1;fi
 "$adb" shell input keyevent 4
 sleep 1
 ui_dump
 grep -Fq 'package="org.microcore.genesis.kareta"' "$smoke/ui.xml"
 echo "Map download passive unpaired entry $tag PASS; no scan, request or payload."
 map_source_capture "$tag"
}
geo_capture brand
# Storage inventory remains read-only; test real summary and safe dismissal.
storage_capture(){
 local tag="$1" attempt opened=0 facts="$smoke/storage-$1.txt"
 burger_open
 tap_label 'Настройки приложения'
 ui_dump
 for attempt in 1 2 3 4 5;do
  if tap_label 'Хранилище справочников';then opened=1;break;fi
  ui_swipe up;ui_dump
 done
 [[ "$opened" == 1 ]]
 opened=0
 for attempt in 1 2 3 4 5 6;do
  ui_dump
  if grep -Fq 'Справочные компоненты: 19 баз + 9 ресурсов' "$smoke/ui.xml";then opened=1;break;fi
  sleep 1
 done
 [[ "$opened" == 1 ]]
 grep -Fq 'Только просмотр' "$smoke/ui.xml"
 "$adb" exec-out screencap -p > "$visual_dir/storage-$tag-top.png"
 modal_nav_contrast "storage-$tag"
 : > "$facts"
 local complete=0 seen_group=0
 for attempt in $(seq 1 18);do
  python3 - "$smoke/ui.xml" "$facts" <<'PYSTORAGE'
import sys,re,xml.etree.ElementTree as E
a=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
assert not any(n.get('clickable')=='true' and re.search(r'удалить|очистить|загрузить',n.get('text',''),re.I) for n in a)
with open(sys.argv[2],'a') as f:
 for n in a:
  for pattern,key in [(r'Подписанные проверенные: (\d+)','current'),(r'Предыдущие проверенные: (\d+)','previous'),(r'Встроенные: (\d+)','bundled'),(r'Недоступные/не подтверждены: (\d+)','unavailable')]:
   m=re.search(pattern,n.get('text',''))
   if m:f.write(key+'='+m[1]+'\n')
  if 'Состояние по группам'==n.get('text'):f.write('groups=1\n')
  text=n.get('text','')
  if 'Начальный справочник · ' in text:
   labels=('Начальный справочник','Коды OBD-II','Классификаторы Казахстана','География и карта','Дополнительный архив','Архив цен услуг','Автомобили EPA','Мировой каталог товаров','Архив расхода топлива','Продукты Казахстана','Статистика цен Казахстана','Отзывные кампании NHTSA','Бюллетени NHTSA','Профессии O*NET','Наблюдения Open Prices','Архив Open Repair','Модели автомобилей vPIC','Штрихкоды Open Food Facts')
   assert all(text.count(label+' · ')==1 for label in labels),text
   assert 'off-mobile-barcode-shard-01' not in text and 'kareta-offline-seed' not in text,text
   assert sum(int(v) for v in re.findall(r' · (\d+) комп\. · ',text))==28,text
   f.write('group_names=1\n')
  if 'Отдельные старые имена файлов:' in n.get('text',''):f.write('legacy=1\n')
PYSTORAGE
  if [[ "$(grep -E '^(current|previous|bundled|unavailable)=' "$facts" | cut -d= -f1 | sort -u | wc -l)" -eq 4 ]];then complete=1;fi
  if [[ "$tag" != brand && "$tag" != 480 && "$tag" != large-font && "$complete" == 1 ]];then break;fi
  if grep -Fxq 'groups=1' "$facts" && grep -Fxq 'group_names=1' "$facts" && grep -Fxq 'legacy=1' "$facts" && grep -Fq 'text="Закрыть"' "$smoke/ui.xml";then
    seen_group=1;break
  fi
  ui_swipe up;ui_dump
 done
 [[ "$complete" == 1 ]]
 python3 - "$facts" <<'PYSTORAGECOUNT'
import sys
rows={}
for line in open(sys.argv[1]):
 k,v=line.strip().split('=');rows.setdefault(k,set()).add(int(v))
keys=('current','previous','bundled','unavailable')
assert all(k in rows and len(rows[k])==1 for k in keys),rows
assert sum(next(iter(rows[k])) for k in keys)==28,rows
PYSTORAGECOUNT
 if [[ "$tag" == brand || "$tag" == 480 || "$tag" == large-font ]];then
  [[ "$seen_group" == 1 ]]
  "$adb" exec-out screencap -p > "$visual_dir/storage-$tag-bottom.png"
  modal_nav_contrast "storage-$tag-bottom"
  tap_label 'Закрыть'
 else
  "$adb" shell input keyevent 4
  sleep 1
 fi
 ui_dump
 if grep -Fq 'Справочные компоненты: 19 баз + 9 ресурсов' "$smoke/ui.xml";then return 1;fi
 echo "Actual storage $tag: 28 components, no destructive actions PASS."
}
burger_capture(){
 local tag="$1" attempt found name closed=0
 burger_open
 grep -Fq 'Настройки приложения' "$smoke/ui.xml"
 "$adb" exec-out screencap -p > "$visual_dir/burger-$tag.png"
 modal_nav_contrast "burger-$tag"
 if [[ "$tag" == 480 || "$tag" == large-font ]];then
   found="$smoke/burger-rows-$tag.txt";: > "$found"
   for attempt in $(seq 1 7);do
     burger_visible_rows "$attempt" >> "$found"
     if [[ "$(sort -u "$found" | wc -l)" -eq 7 ]] && grep -Fq 'text="Закрыть"' "$smoke/ui.xml";then
       "$adb" exec-out screencap -p > "$visual_dir/burger-bottom-$tag.png"
       modal_nav_contrast "burger-bottom-$tag"
       tap_label 'Закрыть'
       ui_dump
       if ! grep -Eq 'text="Закрыть"|content-desc="Состояние сервера|Подключить сервер по QR' "$smoke/ui.xml";then closed=1;break;fi
     fi
     ui_swipe up
     ui_dump
   done
   [[ "$closed" == 1 ]]
   for name in 'Настройки приложения' 'Уведомления' 'Диагностика автомобиля ELM327' 'Правила' 'Подключить сервер по QR' 'Карты' 'Состояние сервера';do
     grep -Fxq "$name" "$found"
   done
   echo "Actual burger $tag: seven routes, bottom contrast, explicit close PASS."
 else
   "$adb" shell input keyevent 4
   sleep 1
   ui_dump
 fi
 if grep -Fq 'Подключить сервер по QR' "$smoke/ui.xml";then
   echo "Burger remained open: $tag" >&2;return 1
 fi
 storage_capture "$tag"
 first_access_capture "$tag"
}

# This is the app-owned explanation. Never tap the permission-request action.
first_access_capture(){
 local tag="$1" attempt opened=0
 burger_open
 tap_label 'Настройки приложения'
 ui_dump
 for attempt in 1 2 3 4 5;do
  if tap_label 'Доступы приложения';then opened=1;break;fi
  ui_swipe up;ui_dump
 done
 [[ "$opened" == 1 ]]
 ui_dump
 grep -Fq 'Доступы Кареты' "$smoke/ui.xml"
 grep -Fq 'Настроить доступы' "$smoke/ui.xml"
 grep -Fq 'Не сейчас' "$smoke/ui.xml"
 "$adb" exec-out screencap -p > "$visual_dir/first-access-$tag-top.png"
 modal_nav_contrast "first-access-$tag"
 if [[ "$tag" == brand || "$tag" == large-font ]];then
  for attempt in 1 2 3 4 5 6;do
   if grep -Fq 'Справочники Linux' "$smoke/ui.xml";then break;fi
   ui_swipe up;ui_dump
  done
  grep -Fq 'Справочники Linux' "$smoke/ui.xml"
  "$adb" exec-out screencap -p > "$visual_dir/first-access-$tag-bottom.png"
 fi
 tap_label 'Не сейчас'
 ui_dump
 if grep -Fq 'Доступы Кареты' "$smoke/ui.xml";then return 1;fi
}
storage_capture brand
first_access_capture brand

# At every palette/size, capture the actual modal and confirm its visible title,
# then reach its close action within bounded scrolling rather than assume fit.
notices_capture(){
  local tag="$1" attempt
  ui_dump
  tap_label 'Уведомления'
  ui_dump
  grep -Fq 'Уведомления сервера пока не подключены.' "$smoke/ui.xml"
  "$adb" exec-out screencap -p > "$visual_dir/notices-$tag.png"
  modal_nav_contrast "notices-$tag"
  if [[ "$tag" == graphite ]];then
    "$adb" exec-out screencap > "$smoke/notices-flat.raw"
    python3 - "$smoke/notices-flat.raw" "$smoke/ui.xml" <<'PYFLAT'
import sys,struct,re,xml.etree.ElementTree as E
raw=open(sys.argv[1],'rb').read();w,h,fmt=struct.unpack_from('<III',raw);off=len(raw)-w*h*4
assert fmt in (1,2) and off in (12,16),(w,h,fmt,off)
nodes=[n.attrib for n in E.parse(sys.argv[2]).getroot().iter('node')]
hits=[n for n in nodes if n.get('text')=='Закрыть' and n.get('clickable')=='true' and n.get('enabled')=='true']
assert len(hits)==1,hits
x,y,r,b=map(int,re.findall(r'\d+',hits[0]['bounds']));assert 0<=x<r<=w and 0<=y<b<=h and b-y>=48 and r-x>=100,hits
def px(a,c):
 i=off+(c*w+a)*4
 return tuple(raw[i:i+3])
# Canonical graphite paper #25292D; probe near both edges as well as
# the interior: the former ceramic rim can otherwise escape interior samples.
paper=(37,41,45)
for xfrac in (.20,.80):
 for yfrac in (.04,.16,.28,.50,.72,.84,.96):
  actual=px(x+int((r-x)*xfrac),y+int((b-y)*yfrac))
  assert max(abs(actual[i]-paper[i]) for i in range(3))<=2,(actual,paper,xfrac,yfrac,hits)
print('Actual graphite close button flat content pixels PASS')
PYFLAT
  fi
  for attempt in $(seq 1 5);do
    if tap_label 'Закрыть';then
      ui_dump
      if ! grep -Fq 'Уведомления сервера пока не подключены.' "$smoke/ui.xml";then
        echo "Notification modal palette/viewport $tag PASS."
        return 0
      fi
    fi
    ui_swipe up
    ui_dump
  done
  echo "Notification close inaccessible: $tag" >&2;cat "$smoke/ui.xml";return 1
}


# Distinguish the bottom bar from identical captions in body cards.
nav_action(){
  local result density
  density=$("$adb" shell wm density | tail -1 | grep -oE '[0-9]+' | tail -1)
  result="$(python3 - "$smoke/ui.xml" "$1" "$2" "$density" <<'PYNAV'
import sys,re,xml.etree.ElementTree as E
names=["Главная","Мастера","Услуги","Сообщество","Мой аккаунт"]
nodes=list(E.parse(sys.argv[1]).getroot().iter("node"))
found=[]
for n in nodes:
 a=n.attrib
 if a.get("content-desc") not in names or a.get("clickable")!="true":continue
 m=re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]",a.get("bounds",""))
 if m:
  x,y,r,b=map(int,m.groups())
  if r>x and b>y:found.append((a,x,y,r,b))
assert found,"no navigation candidates"
bottom=max(row[4] for row in found)
bar=sorted((row for row in found if abs(row[4]-bottom)<=4),key=lambda r:r[1])
assert len(bar)==5 and [row[0]["content-desc"] for row in bar]==names,[(row[0].get("content-desc"),row[1:]) for row in bar]
minpx=48*int(sys.argv[4])/160
for i,(a,x,y,r,b) in enumerate(bar):
 assert r-x>=minpx-2 and b-y>=minpx-2,("touch bounds",a["content-desc"],r-x,b-y,minpx)
 if i:assert x>=bar[i-1][3],("overlap",a["content-desc"])
 # Icon-only is a new owner requirement. Reject any visible text inside the
 # tab bounds while retaining the full accessible names and click targets.
 for n in nodes:
  text=n.attrib.get("text","")
  m=re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]",n.attrib.get("bounds",""))
  if text and m:
   nx,ny,nr,nb=map(int,m.groups())
   assert not (x<=nx<nr<=r and y<=ny<nb<=b),("visible nav text",text)
 if sys.argv[2]=="assert":assert a.get("selected")==("true" if a["content-desc"]==sys.argv[3] else "false"),(a["content-desc"],a.get("selected"))
 if sys.argv[2]=="tap" and a["content-desc"]==sys.argv[3]:print((x+r)//2,(y+b)//2)
PYNAV
)" || return 1
  if [[ "$1" == tap ]];then
    read -r x y <<< "$result"
    "$adb" shell input tap "$x" "$y"
    sleep 1
  fi
}
flat_shell_capture(){
 local tag="$1" density
 for attempt in 1 2 3;do
  if grep -Fq 'Расскажите Гермесу' "$smoke/ui.xml";then break;fi
  ui_swipe down;ui_dump
 done
 grep -Fq 'Расскажите Гермесу' "$smoke/ui.xml"
 density=$("$adb" shell wm density | tail -1 | grep -oE '[0-9]+' | tail -1)
 "$adb" exec-out screencap > "$smoke/flat-shell.raw"
 python3 -I android/tests/check-flat-shell.py "$smoke/flat-shell.raw" "$smoke/ui.xml" "$density" "$tag"
 "$adb" exec-out screencap -p > "$visual_dir/flat-shell-$tag.png"
}
hermes_hidden(){
 if grep -Fq 'Расскажите Гермесу' "$smoke/ui.xml" || grep -Fq 'content-desc="QR площадки"' "$smoke/ui.xml";then
   echo 'Home Hermes prompt exposed outside its context';return 1
 fi
}
nav_action assert 'Главная'
flat_shell_capture brand
# Bind motion matching to the actual unmodified reference pixels and hierarchy.
cp "$smoke/ui.xml" "$smoke/hermes-motion-ref.xml"
"$adb" exec-out screencap > "$smoke/hermes-motion-ref.raw"
motion_density=$("$adb" shell wm density | tail -1 | grep -oE '[0-9]+' | tail -1)
# Two deliberately slow gestures, with real intermediate screen captures.
# The endpoint hierarchy alone cannot distinguish abrupt GONE from a moving panel.
hermes_motion(){
 local direction="$1" coords x y1 y2 swipe_pid
 coords="$(python3 - "$smoke/ui.xml" "$direction" "$motion_density" <<'PYHERMES'
import sys,re,xml.etree.ElementTree as E
panes=[]
for n in E.parse(sys.argv[1]).getroot().iter('node'):
 a=n.attrib
 if a.get('scrollable')!='true':continue
 m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',a.get('bounds',''))
 if m:
  l,t,r,b=map(int,m.groups())
  if r-l>=48 and b-t>=160:panes.append(((r-l)*(b-t),l,t,r,b))
assert panes,'no visible central scroll pane'
_,l,t,r,b=max(panes)
# Choose the vertical scroll gutter, not a card/carousel or editable control.
density=int(sys.argv[3]);x=l+max(4,round(8*density/160));mid=(t+b)//2
delta=min(round(100*density/160),(b-t)//3)
print(x,mid+delta//2,mid-delta//2) if sys.argv[2]=='up' else print(x,mid-delta//2,mid+delta//2)
PYHERMES
)"
 read -r x y1 y2 <<< "$coords"
 "$adb" shell input swipe "$x" "$y1" "$x" "$y2" 2600 &
 swipe_pid=$!
 # Capture raw frames only during the swipe. Encoding PNGs while the
 # gesture is running previously delayed the next sample past the QR reveal.
 local sample
 for sample in 1 2 3 4 5 6;do
  sleep .18
  "$adb" exec-out screencap > "$smoke/hermes-motion-$direction-$sample.raw"
 done
 wait "$swipe_pid"
 for sample in 1 2 3 4 5 6;do
  python3 -I android/tests/check-hermes-motion.py --png "$smoke/hermes-motion-$direction-$sample.raw" "$visual_dir/hermes-motion-$direction-$sample.png"
 done
 sleep 1;ui_dump
 "$adb" exec-out screencap -p > "$visual_dir/hermes-motion-$direction-settled.png"
 nav_action assert 'Главная'
 grep -Fq 'Меню настроек' "$smoke/ui.xml"
}
hermes_motion up
if grep -Fq 'Расскажите Гермесу' "$smoke/ui.xml";then echo 'Hermes remained exposed after upward gesture';exit 1;fi
hermes_motion down
grep -Fq 'Расскажите Гермесу' "$smoke/ui.xml"
python3 -I android/tests/check-hermes-motion.py "$smoke/hermes-motion-ref.raw" "$smoke/hermes-motion-ref.xml"  "$smoke"/hermes-motion-up-{1,2,3,4,5,6}.raw  "$smoke"/hermes-motion-down-{1,2,3,4,5,6}.raw "$motion_density"
echo 'Hermes collapse/reveal endpoints and actual intermediate glyph movement PASS; twelve motion frames for visual review.'
# Restore starting viewport before all following existing tests.
for attempt in 1 2;do ui_swipe down;ui_dump;done
flat_shell_capture brand
"$adb" exec-out screencap -p > "$visual_dir/home.png"
# Explicit direct map control in the home card. Keep existing burger scope test.
opened=0
for attempt in 1 2 3 4 5 6;do
 if tap_label 'Скачать геоданные';then opened=1;break;fi
 ui_swipe up;ui_dump
done
[[ "$opened" == 1 ]]
ui_dump
"$adb" shell dumpsys activity activities > "$smoke/geo-home-activity.txt"
grep -E 'topResumedActivity|mResumedActivity' "$smoke/geo-home-activity.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.CatalogRouteActivity'
grep -Fq 'Карты офлайн' "$smoke/ui.xml"
for attempt in 1 2 3 4 5;do
 if grep -Fq 'Сервер не подключён.' "$smoke/ui.xml" && grep -Fq 'Создать запрос' "$smoke/ui.xml";then break;fi
 ui_swipe up;ui_dump
done
python3 - "$smoke/ui.xml" <<'PYDIRECTGEO'
import sys,xml.etree.ElementTree as E
a=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
assert any('Сервер не подключён.' in n.get('text','') for n in a)
b=[n for n in a if n.get('text')=='Создать запрос' and n.get('class')=='android.widget.Button']
assert len(b)==1 and b[0].get('enabled')=='false'
assert not any(n.get('class')=='android.widget.EditText' for n in a)
PYDIRECTGEO
if "$adb" shell pidof org.microcore.genesis.kareta:catalog;then echo 'Unexpected catalog worker';return 1;fi
"$adb" exec-out screencap -p > "$visual_dir/map-download-home-unpaired.png"
"$adb" shell input keyevent 4;sleep 1;ui_dump
nav_action assert 'Главная'
for attempt in 1 2 3 4 5 6;do ui_swipe down;done
ui_dump
echo 'Home direct geo entry: no permission, request or worker while unpaired PASS.'
for pair in 'Мастера|masters' 'Услуги|services' 'Сообщество|community' 'Мой аккаунт|account';do
  label="${pair%|*}";file="${pair#*|}"
  nav_action tap "$label"
  ui_dump
  nav_action assert "$label"
  hermes_hidden
  # Fixed vertical gesture inside center must never reveal home-only prompt.
  "$adb" shell input swipe 12 280 12 390 300
  sleep 1;ui_dump
  nav_action assert "$label"
  hermes_hidden
  "$adb" exec-out screencap -p > "$visual_dir/$file.png"
  if [[ "$label" != Мастера ]];then
    nav_action tap "$label"
    ui_dump
    nav_action assert "$label"
  fi
  nav_action tap 'Главная'
  ui_dump
  nav_action assert 'Главная'
  grep -Fq 'Расскажите Гермесу' "$smoke/ui.xml"
done
for file in home masters services community account;do test -s "$visual_dir/$file.png";done
echo 'Navigation repeat and selected-state invariants PASS; five unique controls.'
# Verify both owner-approved community filters at 320dp.
# A selected filter must keep its accessible selected state and update the content heading.
nav_action tap 'Сообщество'
ui_dump
density=$("$adb" shell wm density | tail -1 | grep -oE '[0-9]+' | tail -1)
python3 - "$smoke/ui.xml" "$density" <<'PYFILTER'
import sys,re,xml.etree.ElementTree as E
nodes=list(E.parse(sys.argv[1]).getroot().iter('node'))
assert any(n.attrib.get('text')=='Истории пока не загружены' and n.attrib.get('clickable')=='false' for n in nodes)
assert not any(n.attrib.get('text') in ('Все','Ремонты','Вопросы','Советы') and n.attrib.get('clickable')=='true' for n in nodes)
for label in ('Истории ремонта','Вопросы и советы'):
 candidates=[n.attrib for n in nodes if n.attrib.get('text')==label and n.attrib.get('clickable')=='true']
 assert len(candidates)==1,(label,candidates)
 a,b,c,d=map(int,re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',candidates[0]['bounds']).groups())
 minpx=48*int(sys.argv[2])/160
 assert c-a>=minpx-2 and d-b>=minpx-2,(label,a,b,c,d,minpx)
PYFILTER
for filter in 'Вопросы и советы' 'Истории ремонта';do
  tap_label "$filter"
  ui_dump
  python3 - "$smoke/ui.xml" "$filter" <<'PYFILTERSEL'
import sys,xml.etree.ElementTree as E
nodes=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
label=sys.argv[2]
assert any(n.get('text')==label and n.get('clickable')=='true' and n.get('selected')=='true' for n in nodes),label
assert any(n.get('text')==('Ответы и обсуждение' if label=='Вопросы и советы' else 'Работы мастеров и клиентов · только лайки') and n.get('clickable')=='false' for n in nodes),label
PYFILTERSEL
done
"$adb" exec-out screencap -p > "$visual_dir/community-filter-grid.png"
community_surface_capture(){
 local tag="$1" expected="${2:-}" found_chat=0 found_empty=0 density rc
 density=$("$adb" shell wm density | tail -1 | grep -oE '[0-9]+' | tail -1)
 for attempt in 1 2 3 4 5 6;do
  ui_dump
  if [[ "$found_chat" == 0 ]] && grep -Fq 'content-desc="Чаты сообщества"' "$smoke/ui.xml" && grep -Fq 'text="Внутри Кареты"' "$smoke/ui.xml";then
   if python3 - "$smoke/ui.xml" "$density" <<'PYCOMMUNITYCHAT'
import sys,re,xml.etree.ElementTree as E
nodes=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
hits=[n for n in nodes if n.get('content-desc')=='Чаты сообщества' and n.get('clickable')=='true' and n.get('enabled')=='true']
if len(hits)!=1:raise SystemExit('missing/duplicate chat entry')
if any(n.get('text') in ('Чаты сообщества','Внутри Кареты') and n.get('clickable')=='true' for n in nodes):raise SystemExit('nested duplicate chat action')
x,y,r,b=map(int,re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',hits[0]['bounds']).groups())
minimum=48*int(sys.argv[2])/160
if r-x<minimum-2 or b-y<minimum-2:raise SystemExit(3)
PYCOMMUNITYCHAT
   then
    "$adb" exec-out screencap -p > "$visual_dir/community-chat-card-$tag.png"
    found_chat=1
   else
    rc=$?
    [[ "$rc" == 3 ]] || return "$rc"
   fi
  fi
  if [[ "$found_empty" == 0 ]] && grep -Eq 'text="(Работы|Вопросы) пока не загружены"' "$smoke/ui.xml" && grep -Fq 'text="Лента появится после подключения источника."' "$smoke/ui.xml";then
   python3 - "$smoke/ui.xml" "$expected" <<'PYCOMMUNITYEMPTY'
import sys,xml.etree.ElementTree as E
nodes=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
titles=('Работы пока не загружены','Вопросы пока не загружены')
hits=[n for n in nodes if n.get('text') in titles and n.get('clickable')=='false']
if len(hits)!=1:raise SystemExit('wrong or duplicate unavailable state')
if sys.argv[2] and hits[0]['text']!=sys.argv[2]:raise SystemExit('wrong selected feed state')
for label,title in zip(('Истории ремонта','Вопросы и советы'),titles):
 if any(n.get('text')==label and n.get('selected')=='true' for n in nodes) and hits[0]['text']!=title:raise SystemExit('unavailable state does not match selected filter')
if any(n.get('text') in ('Читать','Лайк','Открыть чаты') and n.get('clickable')=='true' for n in nodes):raise SystemExit('fake feed or duplicate action')
PYCOMMUNITYEMPTY
   "$adb" exec-out screencap -p > "$visual_dir/community-unavailable-$tag.png"
   found_empty=1
  fi
  [[ "$found_chat" == 1 && "$found_empty" == 1 ]] && break
  ui_swipe up || break
 done
 [[ "$found_chat" == 1 && "$found_empty" == 1 ]]
 for attempt in 1 2 3 4 5 6;do
  ui_dump
  if grep -Fq 'text="Истории"' "$smoke/ui.xml";then break;fi
  ui_swipe down || break
 done
 grep -Fq 'text="Истории"' "$smoke/ui.xml"
 echo "Community $tag: one accessible chat entry and truthful unavailable feed PASS."
}
community_surface_capture brand 'Работы пока не загружены'
tap_label 'Вопросы и советы';ui_dump
community_surface_capture brand-questions 'Вопросы пока не загружены'
tap_label 'Истории ремонта';ui_dump
community_surface_capture brand-repair-return 'Работы пока не загружены'
nav_action tap 'Главная'
ui_dump
echo 'Community filters: two complete targets, selection and content headings PASS.'
# Insert after nav_action and initial route tests; use exact current synthetic package.
# Open internal activities by visible tap, prove unavailable rather than fake chat.
chat_assert(){
 ui_dump
 python3 - "$smoke/ui.xml" "$1" <<'PYCHAT'
import sys,xml.etree.ElementTree as E
a=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
assert a and all(n.get('package')=='org.microcore.genesis.kareta' for n in a if n.get('package')),a
assert any(n.get('text')==sys.argv[2] for n in a)
assert any(n.get('text')=='Чаты пока не подключены' for n in a)
assert not any(n.get('class')=='android.widget.EditText' or n.get('text')=='Отправить' for n in a)
assert sum(n.get('clickable')=='true' and n.get('content-desc')=='Активировать аккаунт' for n in a)==1
PYCHAT
}
ui_dump
tap_label 'Чаты Гермеса'
chat_assert 'Чаты Гермеса'
"$adb" exec-out screencap -p > "$visual_dir/chat-hermes.png"
"$adb" shell input keyevent 4
sleep 1
ui_dump
nav_action assert 'Главная'
nav_action tap 'Мастера';ui_dump
nav_action assert 'Мастера'
python3 - "$smoke/ui.xml" <<'PYHELP'
import sys,re,xml.etree.ElementTree as E
a=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
q=[n for n in a if n.get('content-desc')=='Нужна помощь. Чат с Гермесом' and n.get('clickable')=='true' and n.get('enabled')=='true']
assert len(q)==1,'unique Masters help'
x,y,r,b=map(int,re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',q[0]['bounds']).groups())
assert r-x>=48 and b-y>=48
assert any(n.get('class')=='android.widget.EditText' for n in a),'specialist search missing'
PYHELP
"$adb" exec-out screencap -p > "$visual_dir/masters-help.png"
tap_label 'Нужна помощь. Чат с Гермесом'
chat_assert 'Чаты Гермеса'
"$adb" exec-out screencap -p > "$visual_dir/masters-help-chat.png"
"$adb" shell input keyevent 4;sleep 1;ui_dump
nav_action assert 'Мастера'
grep -Fq 'Нужна помощь. Чат с Гермесом' "$smoke/ui.xml"
echo 'Masters help opens existing passive Hermes and returns to specialist search PASS; no message sent.'
nav_action tap 'Сообщество'
ui_dump
tap_label 'Вопросы и советы'
ui_dump
for attempt in $(seq 1 4);do
 if tap_label 'Чаты сообщества';then break;fi
 ui_swipe up
 ui_dump
done
chat_assert 'Чаты сообщества'
"$adb" exec-out screencap -p > "$visual_dir/chat-community.png"
for attempt in $(seq 1 5);do
 if tap_label 'Вернуться в сообщество';then break;fi
 ui_swipe up
 ui_dump
done
ui_dump
nav_action assert 'Сообщество'
# Filter can be above the restored viewport; reach it without changing selection.
for attempt in $(seq 1 5);do
 if python3 - "$smoke/ui.xml" <<'PYPRESERVE'
import sys,xml.etree.ElementTree as E
nodes=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
assert any(n.get('text')=='Вопросы и советы' and n.get('clickable')=='true' and n.get('selected')=='true' for n in nodes)
PYPRESERVE
 then break;fi
 ui_swipe down
 ui_dump
done
python3 - "$smoke/ui.xml" <<'PYPRESERVEEND'
import sys,xml.etree.ElementTree as E
nodes=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
assert any(n.get('text')=='Вопросы и советы' and n.get('clickable')=='true' and n.get('selected')=='true' for n in nodes)
PYPRESERVEEND
tap_label 'Истории ремонта'
ui_dump
nav_action tap 'Главная'
ui_dump
nav_action assert 'Главная'
echo 'Both chat routes stay inside KARETA, truthful offline state, no send control.'

chat_capture(){
 local tag="$1" found=0
 hermes_hidden
 for attempt in 1 2 3 4 5 6 7;do
   if tap_label 'Чаты Гермеса';then found=1;break;fi
   ui_swipe up;ui_dump
 done
 [[ "$found" == 1 ]]
 ui_dump
 "$adb" shell dumpsys activity activities > "$smoke/chat-activity.txt"
 grep -E 'topResumedActivity|mResumedActivity' "$smoke/chat-activity.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.KaretaChatActivity'
 grep -Fq 'Чаты пока не подключены' "$smoke/ui.xml"
 "$adb" exec-out screencap -p > "$visual_dir/chat-hermes-$tag.png"
 if grep -Fq 'class="android.widget.EditText"' "$smoke/ui.xml" || grep -Fq 'text="Отправить"' "$smoke/ui.xml";then return 1;fi
 "$adb" shell input keyevent 4
 sleep 1
 ui_dump
 nav_action assert 'Мой аккаунт'
 hermes_hidden
 for attempt in 1 2 3 4 5 6 7;do
   if grep -Fq 'Локальный профиль KARETA' "$smoke/ui.xml";then break;fi
   ui_swipe down;ui_dump
 done
 grep -Fq 'Локальный профиль KARETA' "$smoke/ui.xml"
}

# Native master search stays editable and preserves the current query across tabs.
# Only synthetic input is used, and emulator networking is disabled above.
nav_action tap 'Мастера'
ui_dump
coords="$(python3 - "$smoke/ui.xml" <<'PYMASTERSEARCH'
import sys,re,xml.etree.ElementTree as E
for n in E.parse(sys.argv[1]).getroot().iter('node'):
 a=n.attrib
 if a.get('class')!='android.widget.EditText' or a.get('enabled')!='true':continue
 m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',a['bounds'])
 if m:
  x,y,r,b=map(int,m.groups())
  if r>x and b>y:print((x+r)//2,(y+b)//2);break
else:raise AssertionError('Master search edit field absent')
PYMASTERSEARCH
)"
read -r x y <<< "$coords"
"$adb" shell input tap "$x" "$y"
ui_dump
python3 - "$smoke/ui.xml" <<'PYMASTERFOCUS'
import sys,xml.etree.ElementTree as E
nodes=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
assert any(n.get('class')=='android.widget.EditText' and n.get('focused')=='true' for n in nodes),'focused input disappeared when IME opened'
PYMASTERFOCUS
"$adb" shell input text 'CIQA'
ui_dump
grep -Fq 'text="CIQA"' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/masters-keyboard.png"
nav_contrast masters-ime
"$adb" shell dumpsys input_method > "$smoke/master-ime.txt"
if grep -Eq 'mInputShown=true|mIsInputViewShown=true|mShowRequested=true' "$smoke/master-ime.txt";then "$adb" shell input keyevent 4;fi
sleep 1
ui_dump
nav_action tap 'Главная'
ui_dump
nav_action tap 'Мастера'
ui_dump
grep -Fq 'text="CIQA"' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/masters-search-state.png"
# Explicit map entry is inside Masters, not a tab redirect. The separate master
# directory action remains intact. Preserve the typed query on Back.
nav_action assert 'Мастера'
tap_label 'Увеличить карту мастерских'
ui_dump
nav_action assert 'Мастера'
grep -Fq 'Действия с точкой' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/masters-map-open.png"
"$adb" shell input keyevent 4
ui_dump
nav_action assert 'Мастера'
grep -Fq 'text="CIQA"' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/masters-map-return.png"
echo 'Actual Masters explicit map and query return PASS'
tap_label 'CIQA'
"$adb" shell input keyevent 123
"$adb" shell input keyevent 67 67 67 67
"$adb" shell dumpsys input_method > "$smoke/master-ime.txt"
if grep -Eq 'mInputShown=true|mIsInputViewShown=true|mShowRequested=true' "$smoke/master-ime.txt";then "$adb" shell input keyevent 4;fi
sleep 1
ui_dump
if grep -Fq 'text="CIQA"' "$smoke/ui.xml";then echo 'Synthetic master query was not cleared';exit 1;fi
tap_label 'Мастерские на карте'
ui_dump
grep -Fq 'Все каталоги' "$smoke/ui.xml"
nav_action tap 'Главная'
ui_dump
nav_action assert 'Главная'
echo 'Master search edit and tab continuity, map directory entry PASS.'



# Theme selection on actual views, a real process cold restart, and same-theme
# confirmation. The same route must survive the in-place cosmetic update.
# Actual system three-button bar on the pinned 320x640 x86 fixture.
# Verify pixels rather than treating palette unit tests as system-bar evidence.

theme_dialog(){
  ui_dump
  tap_label 'Меню настроек'
  ui_dump
  tap_label 'Настройки приложения'
  ui_dump
  tap_label 'Темы оформления'
  ui_dump
  # The initially checked radio value identifies the actual host palette.
  local palette
  palette=$(python3 - "$smoke/ui.xml" <<'PYSWATCH'
import sys,xml.etree.ElementTree as E
labels={'Фирменная Карета':'brand','Светлая керамика':'ceramic','Тёмный графит':'graphite','Гармония · малахит':'malachite','Гармония · фиалка':'violet'}
checked=[labels[n.attrib['text']] for n in E.parse(sys.argv[1]).getroot().iter('node') if n.attrib.get('checked')=='true' and n.attrib.get('text') in labels]
assert len(checked)==1,checked
print(checked[0])
PYSWATCH
)
  if [[ ! -s "$visual_dir/theme-chooser-$palette.png" ]];then
    "$adb" exec-out screencap -p > "$visual_dir/theme-chooser-$palette.png"
    modal_nav_contrast "theme-chooser-$palette"
  fi
}
theme_assert(){
  python3 - "$smoke/ui.xml" "$1" <<'PYTHEME'
import sys,xml.etree.ElementTree as E
choices=['Фирменная Карета','Светлая керамика','Тёмный графит','Гармония · малахит','Гармония · фиалка']
nodes=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node') if n.attrib.get('text') in choices]
assert len(nodes)==5,[(n.get('text'),n.get('checked')) for n in nodes]
assert [n['text'] for n in nodes if n.get('checked')=='true']==[sys.argv[2]],nodes
PYTHEME
}
theme_select(){
  tap_label "$1"
  ui_dump
  theme_assert "$1"
  # The modal must already show the selected graphite before Apply. This
  # checks real pixels while the host's saved theme has not yet changed.
  if [[ "$1" == 'Тёмный графит' ]];then
    "$adb" exec-out screencap > "$smoke/theme-preview-before-apply.raw"
    python3 - "$smoke/theme-preview-before-apply.raw" "$smoke/ui.xml" <<'PYPREVIEW'
import struct,sys,re,xml.etree.ElementTree as E
raw=open(sys.argv[1],'rb').read();w,h,fmt=struct.unpack_from('<III',raw);off=len(raw)-w*h*4
assert fmt in (1,2) and off in (12,16),(w,h,fmt,off)
nodes=[n.attrib for n in E.parse(sys.argv[2]).getroot().iter('node')]
hits=[n for n in nodes if n.get('text')=='Отмена' and n.get('clickable')=='true' and n.get('enabled')=='true']
assert len(hits)==1,hits
x,y,r,b=map(int,re.findall(r'\d+',hits[0]['bounds']))
assert 0<=x<r<=w and 0<=y<b<=h and r-x>=48 and b-y>=44,hits
paper=(37,41,45)
for xf in (.18,.82):
 for yf in (.25,.72):
  i=off+((y+int((b-y)*yf))*w+x+int((r-x)*xf))*4
  v=raw[i:i+3]
  assert max(abs(v[k]-paper[k]) for k in range(3))<=4,(v,paper,xf,yf)
print('Actual staged graphite inside chooser before Apply PASS')
PYPREVIEW
    "$adb" exec-out screencap -p > "$visual_dir/theme-graphite-preview-before-apply.png"
  fi
  tap_label 'Применить'
  sleep 2
  ui_dump
}
# Check actual visible system glyphs on the current home and immediately after
# changing tabs, not just the theme dialog's stored value.
nav_action assert 'Главная'
nav_contrast 'brand-home'
nav_action tap 'Мой аккаунт'
ui_dump
nav_action assert 'Мой аккаунт'
# Collect accessible real account controls across the native scroll viewport.
# No server request, profile data or system permission is triggered.
account_check(){
 local tag="$1" found="$smoke/account-routes-$1.txt"
 : > "$found"
 for attempt in $(seq 1 7);do
  ui_dump
  python3 - "$smoke/ui.xml" "$tag" "$found" <<'PYACCOUNT'
import sys,re,xml.etree.ElementTree as E
names=['Активировать аккаунт','Мои заявки','Контакты','Город','Доступы приложения','Настройки приложения','Мои площадки','Чаты Гермеса']
nodes=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node') if n.attrib.get('clickable')=='true']
for name in names:
 hits=[n for n in nodes if n.get('content-desc')==name]
 assert len(hits)<=1,(name,hits)
 if hits:
  x,y,r,b=map(int,re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',hits[0]['bounds']).groups())
  if r>x and b>y:
   assert hits[0].get('enabled')=='true',(name,hits)
   with open(sys.argv[3],'a') as out:out.write(name+'\n')
if sys.argv[2]=='large-font':
 # If two neighbouring quick cards are both visible they occupy separate rows,
 # never narrow side-by-side columns at 320dp/1.30.
 for left,right in ((names[0],names[1]),(names[2],names[3])):
  a=[n for n in nodes if n.get('content-desc')==left]
  b=[n for n in nodes if n.get('content-desc')==right]
  if a and b:
   coords=lambda n:tuple(map(int,re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n['bounds']).groups()))
   ax,ay,ar,ab=coords(a[0]);bx,by,br,bb=coords(b[0])
   assert abs(ax-bx)<=2 and by>=ab-2,(left,right,coords(a[0]),coords(b[0]))
PYACCOUNT
  if [[ "$(sort -u "$found" | wc -l)" -eq 8 ]];then break;fi
  ui_swipe up || break
 done
 [[ "$(sort -u "$found" | wc -l)" -eq 8 ]]
 "$adb" exec-out screencap -p > "$visual_dir/account-settings-$tag.png"
 for attempt in $(seq 1 7);do
  ui_dump
  if grep -Fq 'Локальный профиль KARETA' "$smoke/ui.xml";then break;fi
  ui_swipe down || break
 done
 ui_dump
 grep -Fq 'Локальный профиль KARETA' "$smoke/ui.xml"
 echo "Actual account $tag: eight distinct enabled routes and adaptive layout PASS."
}
nav_contrast 'brand'
"$adb" exec-out screencap -p > "$visual_dir/account-material-brand.png"
account_check brand
theme_dialog
theme_assert 'Фирменная Карета'
tap_label 'Гармония · фиалка'
ui_dump
theme_assert 'Гармония · фиалка'
tap_label 'Отмена'
ui_dump
theme_dialog
theme_assert 'Фирменная Карета'
theme_select 'Тёмный графит'
nav_action assert 'Мой аккаунт'
"$adb" exec-out screencap -p > "$visual_dir/account-graphite.png"
nav_action tap 'Главная';ui_dump
flat_shell_capture graphite
nav_action tap 'Мой аккаунт';ui_dump
hermes_hidden
chat_capture graphite
nav_contrast 'graphite'
city_modal_open
"$adb" exec-out screencap -p > "$visual_dir/city-modal-graphite.png"
modal_nav_contrast city-graphite
"$adb" shell input keyevent 4
sleep 1
ui_dump
notices_capture graphite
burger_capture graphite
geo_capture graphite
for pair in 'Главная|home' 'Мастера|masters' 'Услуги|services' 'Сообщество|community';do
 label=${pair%|*};file=${pair#*|}
 nav_action tap "$label"
 ui_dump
 nav_action assert "$label"
 "$adb" exec-out screencap -p > "$visual_dir/$file-graphite.png"
done
community_surface_capture graphite
theme_dialog
theme_assert 'Тёмный графит'
theme_select 'Тёмный графит'
nav_action assert 'Сообщество'
"$adb" shell am force-stop org.microcore.genesis.kareta
"$adb" shell am start -W -n org.microcore.genesis.kareta/org.microcore.genesis.lab.MainActivity >/dev/null
sleep 3
ui_dump
theme_dialog
theme_assert 'Тёмный графит'
theme_select 'Светлая керамика'
nav_action tap 'Мой аккаунт'
ui_dump
nav_action assert 'Мой аккаунт'
"$adb" exec-out screencap -p > "$visual_dir/account-ceramic.png"
nav_action tap 'Главная';ui_dump
flat_shell_capture ceramic
nav_action tap 'Мой аккаунт';ui_dump
hermes_hidden
chat_capture ceramic
nav_contrast 'ceramic'
city_modal_open
"$adb" exec-out screencap -p > "$visual_dir/city-modal-ceramic.png"
modal_nav_contrast city-ceramic
"$adb" shell input keyevent 4
sleep 1
ui_dump
notices_capture ceramic
burger_capture ceramic
geo_capture ceramic
nav_action tap 'Сообщество'
ui_dump
community_surface_capture ceramic
nav_action tap 'Мой аккаунт'
ui_dump
theme_dialog
theme_assert 'Светлая керамика'
theme_select 'Гармония · малахит'
nav_action assert 'Мой аккаунт'
"$adb" exec-out screencap -p > "$visual_dir/account-malachite.png"
nav_action tap 'Главная';ui_dump
flat_shell_capture malachite
nav_action tap 'Мой аккаунт';ui_dump
hermes_hidden
chat_capture malachite
nav_contrast 'malachite'
city_modal_open
"$adb" exec-out screencap -p > "$visual_dir/city-modal-malachite.png"
modal_nav_contrast city-malachite
"$adb" shell input keyevent 4
sleep 1
ui_dump
notices_capture malachite
burger_capture malachite
geo_capture malachite
nav_action tap 'Сообщество'
ui_dump
community_surface_capture malachite
nav_action tap 'Мой аккаунт'
ui_dump
theme_dialog
theme_assert 'Гармония · малахит'
theme_select 'Гармония · фиалка'
nav_action assert 'Мой аккаунт'
"$adb" exec-out screencap -p > "$visual_dir/account-violet.png"
nav_action tap 'Главная';ui_dump
flat_shell_capture violet
nav_action tap 'Мой аккаунт';ui_dump
hermes_hidden
chat_capture violet
nav_contrast 'violet'
city_modal_open
"$adb" exec-out screencap -p > "$visual_dir/city-modal-violet.png"
modal_nav_contrast city-violet
"$adb" shell input keyevent 4
sleep 1
ui_dump
notices_capture violet
burger_capture violet
geo_capture violet
nav_action tap 'Сообщество'
ui_dump
community_surface_capture violet
nav_action tap 'Мой аккаунт'
ui_dump
theme_dialog
theme_assert 'Гармония · фиалка'
theme_select 'Фирменная Карета'
nav_action tap 'Главная'
ui_dump
nav_action assert 'Главная'
echo 'Theme selection, route continuity, repeated confirmation and restart persistence PASS.'
# Clean install, no trusted pin and both Wi-Fi/mobile deliberately disabled.
# Verify the guide is visible and offers setup, not automatic payload transfer.
for attempt in $(seq 1 10);do
  if grep -Fq 'Подключить Linux по QR' "$smoke/ui.xml";then break;fi
  ui_swipe up
  ui_dump
done
grep -Fq 'Подключить Linux по QR' "$smoke/ui.xml"
grep -Fq 'Никакие базы ещё не загружаются.' "$smoke/ui.xml"
"$adb" shell dumpsys activity activities > "$smoke/setup-guide-activity.txt"
grep -E 'topResumedActivity|mResumedActivity' "$smoke/setup-guide-activity.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.MainActivity'
"$adb" logcat -d -s AndroidRuntime:E > "$smoke/runtime.txt"
if grep -q 'Process: org.microcore.genesis.kareta' "$smoke/runtime.txt";then cat "$smoke/runtime.txt";exit 1;fi
if "$adb" shell pidof org.microcore.genesis.kareta:catalog;then echo "Unexpected catalog worker before consent";exit 1;fi
echo 'First-run catalog guide unpaired/offline PASS; no consent or payload transfer initiated.'
tap_label 'Мой аккаунт'
ui_dump
tap_label 'Активировать аккаунт'
sleep 3
"$adb" shell dumpsys activity activities > "$smoke/auth-activity.txt"
grep -E 'topResumedActivity|mResumedActivity' "$smoke/auth-activity.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.WhatsAppActivationActivity'
ui_dump
# Replace only the existing single-dump assertion block after entering actual
# WhatsAppActivationActivity. Keep all surrounding real smoke tests.
# FLAG_SECURE remains enabled; inspect real hierarchy, not screenshot pixels.
activation_assert_button(){
  local label="$1" enabled="$2" direction="$3" attempt
  for attempt in $(seq 1 5);do
    ui_dump
    if python3 - "$smoke/ui.xml" "$label" "$enabled" <<'PYACT'
import sys,re,xml.etree.ElementTree as E
found=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')
       if n.attrib.get('text')==sys.argv[2] and n.attrib.get('class')=='android.widget.Button']
if not found:sys.exit(1)
if len(found)!=1:print(found);sys.exit(2)
node=found[0]
if node.get('enabled')!=sys.argv[3]:print(node);sys.exit(2)
m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',node.get('bounds',''))
if not m:print(node);sys.exit(2)
x,y,r,b=map(int,m.groups())
if r<=x or b<=y:print(node);sys.exit(2)
PYACT
    then return 0;else local rc=$?;if [ "$rc" -ne 1 ];then return "$rc";fi;fi
    ui_swipe "$direction"
  done
  echo "Activation control missing or has wrong enabled state: $label ($enabled)" >&2
  cat "$smoke/ui.xml";return 1
}
activation_assert_button 'Проверить доступность сервера' true down
activation_assert_button 'Получить код через WhatsApp' false up
activation_assert_button 'Подтвердить код' false up
# Scroll back without pressing any disabled request/verify action.
activation_assert_button 'Проверить доступность сервера' true down
echo 'Actual secure activation hierarchy, offline request and verify disabled PASS.'
# No network and no OTP send; only a user-initiated public capability check.
tap_label 'Проверить доступность сервера'
for attempt in $(seq 1 10);do
  sleep 2
  ui_dump
  if grep -Fq 'Сервер активации недоступен' "$smoke/ui.xml";then break;fi
done
grep -Fq 'Сервер активации недоступен' "$smoke/ui.xml"
"$adb" shell input keyevent 4
sleep 2
"$adb" shell dumpsys activity activities > "$smoke/returned.txt"
grep -E 'topResumedActivity|mResumedActivity' "$smoke/returned.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.MainActivity'
"$adb" logcat -d -s AndroidRuntime:E > "$smoke/runtime.txt"
if grep -q 'Process: org.microcore.genesis.kareta' "$smoke/runtime.txt";then cat "$smoke/runtime.txt";exit 1;fi
echo 'Account activation offline UI PASS; no OTP sent, no real server verification.'
# Protected activation must remain usable at alternate viewport sizes. No screenshots
# of FLAG_SECURE or real network/OTP actions; only synthetic visible controls.
activation_viewport(){
  local tag="$1"
  tap_scrolled 'Активировать аккаунт'
  sleep 2
  ui_dump
  "$adb" shell dumpsys activity activities > "$smoke/auth-viewport.txt"
  grep -E 'topResumedActivity|mResumedActivity' "$smoke/auth-viewport.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.WhatsAppActivationActivity'
  activation_assert_button 'Проверить доступность сервера' true down
  activation_assert_button 'Получить код через WhatsApp' false up
  activation_assert_button 'Подтвердить код' false up
  "$adb" shell input keyevent 4
  sleep 1
  ui_dump
  nav_action assert 'Мой аккаунт'
  echo "Protected activation viewport $tag PASS; no code request."
}

# Compact client lab APK has no seed or catalog snapshot; absence must not
# crash the normal service UI or be reported as zero records.
if ! python3 - "$apk" <<'PYTEST'
import sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as z:
    sys.exit(0 if "assets/kareta-offline-seed.json" in z.namelist() else 1)
PYTEST
then
  ui_dump
  tap_label 'Услуги'
  for attempt in $(seq 1 10);do
    sleep 1
    ui_dump
    if grep -Fq 'Начальный архив недоступен; результат неизвестен.' "$smoke/ui.xml";then break;fi
  done
  grep -Fq 'Начальный архив недоступен; результат неизвестен.' "$smoke/ui.xml"
  "$adb" exec-out screencap -p > "$visual_dir/catalog-unavailable-top.png"
  # The new three-domain landing deliberately keeps the old global category
  # controls behind the explicit All categories and search entry. Enter it
  # through the real UI; this is not the separate Linux pairing/transfer CTA.
  global_open=0
  for attempt in 1 2 3 4;do
    if tap_label 'Все категории и поиск';then global_open=1;break;fi
    ui_swipe up;ui_dump
  done
  [[ "$global_open" == 1 ]]
  ui_dump
  grep -Fq 'Начальный архив недоступен; результат неизвестен.' "$smoke/ui.xml"
  # Require the actual disabled category control, never trigger it or download.
  for attempt in $(seq 1 4);do
    if grep -Fq 'Категория: Все категории' "$smoke/ui.xml";then break;fi
    ui_swipe up
    ui_dump
  done
  python3 - "$smoke/ui.xml" <<'PYCATDISABLED'
import sys,re,xml.etree.ElementTree as E
nodes=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
hits=[n for n in nodes if n.get('text','').startswith('Категория: Все категории')]
assert len(hits)==1 and hits[0].get('enabled')=='false',hits
x,y,r,b=map(int,re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',hits[0]['bounds']).groups())
assert r>x and b>y,hits
PYCATDISABLED
  "$adb" exec-out screencap -p > "$visual_dir/catalog-category-disabled.png"
  # Small viewport can hide the CTA below shared Hermes/header; reveal it
  # with a bounded vertical scroll, never activate the pairing/transfer button.
  for attempt in 1 2 3;do
    if grep -Fq 'Подключить справочники к Linux' "$smoke/ui.xml";then break;fi
    ui_swipe up
    ui_dump
  done
  grep -Fq 'Подключить справочники к Linux' "$smoke/ui.xml"
  "$adb" exec-out screencap -p > "$visual_dir/catalog-unavailable-connect.png"
  "$adb" shell dumpsys activity activities > "$smoke/catalog-missing-activity.txt"
  grep -E 'topResumedActivity|mResumedActivity' "$smoke/catalog-missing-activity.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.MainActivity'
  "$adb" logcat -d -s AndroidRuntime:E > "$smoke/runtime.txt"
  if grep -q 'Process: org.microcore.genesis.kareta' "$smoke/runtime.txt";then cat "$smoke/runtime.txt";exit 1;fi
  echo 'Catalog screen without bundled seed PASS; unavailable is not zero.'
fi

# The 320dp display intentionally has a shallow content viewport. All existing
# actions must be reachable by real scrolling; never invoke private activities.
# Returning from another activity may retain the previous scroll offset.
tap_scrolled(){
  if tap_label "$1";then return 0;fi
  for direction in up down;do
    for attempt in 1 2 3 4 5 6;do
      ui_swipe "$direction" || break
      ui_dump
      if tap_label "$1";then return 0;fi
    done
  done
  echo "Control not found after bounded scrolling: $1";cat "$smoke/ui.xml";return 1
}

# .85 diagnosis offline entry: local fixture exists only in ephemeral emulator.
# No Bluetooth pairing, no fabricated DTC in app data, no actual vehicle access.
ui_dump
tap_label 'Главная'
ui_dump
# Hermes first opens local observation, not catalog nor hardware; empty garage remains honest.
tap_scrolled 'Расскажите Гермесу';ui_dump
"$adb" shell dumpsys activity activities > "$smoke/hermes-intake-empty-activity.txt"
grep -E 'topResumedActivity|mResumedActivity' "$smoke/hermes-intake-empty-activity.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.HermesIntakeActivity'
grep -Fq 'Гермес · диагностика' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/hermes-intake-empty.png"
tap_scrolled 'Подключить ELM327 · выбрать автомобиль';ui_dump
grep -Fq 'Для ELM нужен автомобиль' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/hermes-evidence-no-car.png"
tap_label 'Закрыть';ui_dump
"$adb" shell input keyevent 4;sleep 1;ui_dump
nav_action assert 'Главная'
# The home tab intentionally retains scroll position. The connection guide now
# sits below main content; returning from it can leave the garage above the viewport.
# Scroll back to find and actually open the same garage entry, never bypass it via adb.
garage_open=0
for attempt in 1 2 3 4;do
  if tap_label 'Мой гараж';then garage_open=1;break;fi
  ui_swipe down
  ui_dump
done
[[ "$garage_open" == 1 ]]
ui_dump
"$adb" exec-out screencap -p > "$visual_dir/garage-empty.png"
tap_scrolled 'Диагностика ELM327 · выбрать автомобиль'
ui_dump
grep -Fq 'Для диагностики нужен автомобиль' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/elm-vehicle-empty.png"
modal_nav_contrast elm-vehicle-empty
tap_label 'Закрыть'
ui_dump
tap_scrolled 'Диагностика ELM327 · выбрать автомобиль'
ui_dump
grep -Fq 'Для диагностики нужен автомобиль' "$smoke/ui.xml"
"$adb" shell input keyevent 4
sleep 1
ui_dump
grep -Fq 'Добавить автомобиль' "$smoke/ui.xml"
tap_scrolled 'Диагностика ELM327 · выбрать автомобиль'
ui_dump
grep -Fq 'Для диагностики нужен автомобиль' "$smoke/ui.xml"
tap_label 'Закрыть'
ui_dump
echo 'ELM empty modal: close/back/reopen PASS; no automobile added or adapter started.'
tap_scrolled 'Стенд катушек ESP32 · Wi-Fi'
ui_dump
"$adb" shell dumpsys activity activities > "$smoke/esp32-preview.txt"
grep -E 'topResumedActivity|mResumedActivity' "$smoke/esp32-preview.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.IgnitionPreviewActivity'
grep -Fq 'Силовое питание и катушка должны быть отключены' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/esp32-tactile-top.png"
tap_scrolled 'Проверить связь с ESP32'
sleep 2
ui_dump
# This disposable emulator has no bench AP: keep the honest refused state.
seen=0
for attempt in 1 2 3 4;do
 if grep -Fq 'Нет подтверждённого ответа стенда' "$smoke/ui.xml";then seen=1;break;fi
 ui_swipe up
 ui_dump
done
[[ "$seen" == 1 ]]
"$adb" exec-out screencap -p > "$visual_dir/esp32-tactile-offline.png"
# The dial is a display, not a hardware actuator. Reach the native local
# calculation slider and prove it is visible without any further network call.
seen=0
for attempt in 1 2 3 4;do
 if grep -Fq 'Расчётные обороты, от 100 до 6000 в минуту; стендом не управляет' "$smoke/ui.xml" && grep -Fq '1000 об/мин' "$smoke/ui.xml";then seen=1;break;fi
 ui_swipe up
 ui_dump
done
[[ "$seen" == 1 ]]
"$adb" exec-out screencap -p > "$visual_dir/esp32-tactile-calculation.png"
echo 'Actual ESP32 tactile preview: truthful unavailable state and local calculation PASS.'
"$adb" shell input keyevent 4
sleep 1
ui_dump
tap_scrolled '+ Добавить автомобиль'
ui_dump
grep -Fq 'Добавить автомобиль' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/garage-add-form.png"
modal_nav_contrast garage-add-form
tap_scrolled 'Сохранить'
ui_dump
grep -Fq 'Добавить автомобиль' "$smoke/ui.xml"
tap_scrolled 'Отмена'
ui_dump
empty_world=0
for attempt in $(seq 1 5);do
 if grep -Fq 'Здесь будут ваши личные объекты' "$smoke/ui.xml";then empty_world=1;break;fi
 ui_swipe up || break
 ui_dump
done
[[ "$empty_world" == 1 ]]
tap_scrolled '+ Добавить автомобиль'
ui_dump
coords="$(python3 - "$smoke/ui.xml" <<'PY'
import sys,re,xml.etree.ElementTree as E
for n in E.parse(sys.argv[1]).getroot().iter('node'):
 if n.attrib.get('class')!='android.widget.EditText' or n.attrib.get('enabled')!='true':continue
 m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.attrib.get('bounds',''))
 if m:
  a,b,c,d=map(int,m.groups())
  if c>a and d>b:print((a+c)//2,(b+d)//2);break
else:sys.exit(1)
PY
)"
read -r x y <<< "$coords"
"$adb" shell input tap "$x" "$y"
"$adb" shell input text 'CI-Test-Car'
ui_dump
"$adb" exec-out screencap -p > "$visual_dir/garage-add-keyboard.png"
"$adb" shell dumpsys input_method > "$smoke/garage-add-keyboard-ime.txt"
if grep -Eq 'mInputShown=true|mIsInputViewShown=true|mShowRequested=true' "$smoke/garage-add-keyboard-ime.txt";then "$adb" shell input keyevent 4;fi
ui_dump
tap_scrolled 'Сохранить'
ui_dump
tap_scrolled 'Диагностика ELM327 · выбрать автомобиль'
ui_dump
"$adb" shell dumpsys activity activities > "$smoke/obd-direct-activity.txt"
grep -E 'topResumedActivity|mResumedActivity' "$smoke/obd-direct-activity.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.ObdActivity'
grep -Fq 'CI-Test-Car' "$smoke/ui.xml"
# Material Button may expose its all-caps transformed text in accessibility.
# Match exact label case-insensitively and verify a visible, enabled control.
python3 - "$smoke/ui.xml" <<'PYOBD'
import sys,re,xml.etree.ElementTree as E
nodes=list(E.parse(sys.argv[1]).getroot().iter('node'))
def visible_enabled_button(n,label):
 a=n.attrib
 if a.get('text','').casefold()!=label.casefold() or a.get('class')!='android.widget.Button' or a.get('enabled')!='true' or a.get('clickable')!='true':return False
 m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',a.get('bounds',''))
 return bool(m and int(m[3])>int(m[1]) and int(m[4])>int(m[2]))
for label in ['Автоподключение ELM327','Выбрать другой адаптер']:
 if not any(visible_enabled_button(n,label) for n in nodes):
  print('Visible button labels:',[n.attrib.get('text') for n in nodes if n.attrib.get('class')=='android.widget.Button'])
  raise AssertionError('Expected enabled visible button: '+label)
# No hardware operation may become active merely by changing its presentation.
for label in ['Начать проверку','Живые графики · до 2 минут','Отменить','Карта ошибок · условная','Сохранить отчёт в историю автомобиля']:
 matches=[n.attrib for n in nodes if n.attrib.get('text','').casefold()==label.casefold()]
 if matches:assert all(n.get('class')=='android.widget.Button' and n.get('enabled')=='false' for n in matches),matches
PYOBD
 "$adb" exec-out screencap -p > "$visual_dir/elm-tactile-idle.png"
"$adb" shell input keyevent 4
sleep 1
ui_dump
# Real local observation handoff to the existing car. No permission,
# actual ECU operation, fictitious DTC or history mutation.
tap_label 'Главная';ui_dump
tap_scrolled 'Расскажите Гермесу';ui_dump
tap_scrolled 'Описание проблемы для Гермеса'
"$adb" shell input text 'CI-P0300'
"$adb" shell dumpsys input_method > "$smoke/hermes-intake-ime.txt"
if grep -Eq 'mInputShown=true|mIsInputViewShown=true|mShowRequested=true' "$smoke/hermes-intake-ime.txt";then "$adb" shell input keyevent 4;fi
sleep 1;ui_dump
tap_scrolled 'Троит двигатель';ui_dump
tap_scrolled 'Проблема с торможением';ui_dump
selected_brake=0
for attempt in $(seq 1 5);do
 ui_dump
 if python3 - "$smoke/ui.xml" <<'PYHERMESSEL'
import xml.etree.ElementTree as E,sys
a=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
sys.exit(0 if any(n.get('content-desc')=='Проблема с торможением' and n.get('selected')=='true' for n in a) else 1)
PYHERMESSEL
 then selected_brake=1;break;fi
 ui_swipe up
done
[[ "$selected_brake" == 1 ]]
# The warning is located before the grid and must be reachable without an ECU.
found=0
for attempt in $(seq 1 9);do
 ui_dump
 if grep -Fq 'не продолжай движение' "$smoke/ui.xml";then found=1;break;fi
 ui_swipe down
done
[[ "$found" == 1 ]]
"$adb" exec-out screencap -p > "$visual_dir/hermes-urgent-observation.png"
tap_scrolled 'На холодную';ui_dump
tap_scrolled 'Подключить ELM327 · выбрать автомобиль';ui_dump
grep -Fq 'Выберите автомобиль' "$smoke/ui.xml"
tap_scrolled 'CI-Test-Car';ui_dump
"$adb" shell dumpsys activity activities > "$smoke/hermes-intake-obd-activity.txt"
grep -E 'topResumedActivity|mResumedActivity' "$smoke/hermes-intake-obd-activity.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.ObdActivity'
grep -Fq 'Наблюдения водителя · не показания ЭБУ' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/hermes-obd-observations.png"
hermes_observed="$smoke/hermes-observed-labels.txt";: > "$hermes_observed"
for attempt in $(seq 1 8);do
 ui_dump
 python3 - "$smoke/ui.xml" <<'PYHERMESMEASURE' >> "$hermes_observed"
import xml.etree.ElementTree as E,sys
a=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
checks={'CI-P0300':'typed','Троит двигатель':'rough','Проблема с торможением':'brake','На холодную':'timing','Результат проверки ещё не получен':'unmeasured','Нет сохранённых диагностик':'history-empty'}
for n in a:
 t=n.get('text','')
 for label,key in checks.items():
  if label in t:print(key)
 if t in ('Начать проверку','Сохранить отчёт в историю автомобиля','Карта ошибок · условная'):
  assert n.get('enabled')=='false',(t,n)
  print(t)
 if 'Связь с ЭБУ подтверждена' in t:raise AssertionError('Unrequested ECU connection')
PYHERMESMEASURE
 if [[ "$(sort -u "$hermes_observed" | wc -l)" -eq 9 ]];then break;fi
 ui_swipe up
done
for name in typed rough brake timing unmeasured history-empty 'Начать проверку' 'Сохранить отчёт в историю автомобиля' 'Карта ошибок · условная';do grep -Fxq "$name" "$hermes_observed";done
"$adb" shell dumpsys package org.microcore.genesis.kareta > "$smoke/hermes-no-bluetooth-grant.txt"
if grep -E 'android.permission.BLUETOOTH_CONNECT: granted=true' "$smoke/hermes-no-bluetooth-grant.txt";then exit 1;fi
"$adb" shell input keyevent 4;sleep 1;ui_dump
tap_scrolled 'Очистить выбор';ui_dump
"$adb" shell input keyevent 4;sleep 1;ui_dump
nav_action assert 'Главная'
tap_scrolled 'Мой гараж';ui_dump
echo 'Actual Hermes: no-car state, typed symptoms, warning, separate non-measured OBD card, disabled scan/map/save, no Bluetooth grant or history mutation PASS.'
# Enter and verify a real local odometer reading, including history; no ECU claim.
# Three new summary tiles can place the existing car below the viewport.
tap_scrolled 'CI-Test-Car'
ui_dump
tap_scrolled 'Пробег не указан. Ввести пробег. Изменить показание'
ui_dump
# Locate the enabled edit control by class, not an OEM-dependent hint attribute.
coords="$(python3 - "$smoke/ui.xml" <<'PYMILE'
import sys,re,xml.etree.ElementTree as E
for n in E.parse(sys.argv[1]).getroot().iter('node'):
 if n.attrib.get('class')!='android.widget.EditText' or n.attrib.get('enabled')!='true':continue
 m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.attrib.get('bounds',''))
 if m:
  a,b,c,d=map(int,m.groups())
  if c>a and d>b:print((a+c)//2,(b+d)//2);break
else:sys.exit(1)
PYMILE
)"
read -r x y <<< "$coords"
"$adb" shell input tap "$x" "$y"

"$adb" shell input text '123456'
ui_dump
"$adb" exec-out screencap -p > "$visual_dir/garage-mileage-keyboard.png"
"$adb" shell dumpsys input_method > "$smoke/garage-mileage-keyboard-ime.txt"
if grep -Eq 'mInputShown=true|mIsInputViewShown=true|mShowRequested=true' "$smoke/garage-mileage-keyboard-ime.txt";then "$adb" shell input keyevent 4;fi
ui_dump
tap_scrolled 'Сохранить'
ui_dump
grep -Fq 'Введено владельцем' "$smoke/ui.xml"
tap_scrolled 'История пробега · 1'
ui_dump
grep -Fq 'История пробега' "$smoke/ui.xml"
grep -Fq 'Владелец' "$smoke/ui.xml"
# Insert while actual mileage history modal is open (before existing "Закрыть").
python3 - "$smoke/ui.xml" <<'PYHISTORY'
import sys,xml.etree.ElementTree as E
a=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
assert any('123' in n.get('text','') and '456' in n.get('text','') and 'км' in n.get('text','') for n in a)
assert any('Владелец' in n.get('text','') for n in a)
assert not any(n.get('clickable')=='true' and 'км' in (n.get('text','')+n.get('content-desc','')) for n in a)
assert sum(n.get('clickable')=='true' and n.get('text')=='Закрыть' for n in a)==1
PYHISTORY
"$adb" exec-out screencap -p > "$visual_dir/garage-mileage-history.png"
modal_nav_contrast garage-mileage-history
tap_label 'Закрыть'
ui_dump
echo 'Garage local odometer and passive history UI PASS (manual reading).'
"$adb" exec-out screencap -p > "$visual_dir/garage-manual-mileage.png"
tap_scrolled '+ Назначить напоминание'
ui_dump
coords="$(python3 - "$smoke/ui.xml" <<'PYREMINDER'
import sys,re,xml.etree.ElementTree as E
for n in E.parse(sys.argv[1]).getroot().iter('node'):
 a=n.attrib
 if a.get('class')=='android.widget.EditText' and a.get('enabled')=='true':
  x,y,r,b=map(int,re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',a['bounds']).groups())
  if r>x and b>y:print((x+r)//2,(y+b)//2);break
else:raise AssertionError('Reminder edit missing')
PYREMINDER
)"
read -r x y <<< "$coords"
"$adb" shell input tap "$x" "$y"
"$adb" shell input text 'CI-TO'
ui_dump
"$adb" exec-out screencap -p > "$visual_dir/garage-reminder-keyboard.png"
"$adb" shell dumpsys input_method > "$smoke/garage-reminder-keyboard-ime.txt"
if grep -Eq 'mInputShown=true|mIsInputViewShown=true|mShowRequested=true' "$smoke/garage-reminder-keyboard-ime.txt";then "$adb" shell input keyevent 4;fi
ui_dump
tap_scrolled 'Сохранить'
ui_dump
tap_scrolled 'Отметить выполненным'
ui_dump
grep -Fq 'Отметить обслуживание?' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/garage-reminder-confirm.png"
modal_nav_contrast garage-reminder-confirm
tap_label 'Закрыть'
ui_dump
tap_scrolled 'Отметить выполненным'
ui_dump
grep -Fq 'Отметить обслуживание?' "$smoke/ui.xml"
tap_label 'Отметить'
ui_dump
# A saved note and restored add-reminder action must be seen in the actual scroll.
note_seen=0;reminder_empty=0
for attempt in $(seq 1 7);do
 ui_dump
 if grep -Fq '+ Назначить напоминание' "$smoke/ui.xml";then reminder_empty=1;fi
 if grep -Fq 'Отмечено владельцем: CI-TO' "$smoke/ui.xml";then
  python3 - "$smoke/ui.xml" <<'PYNOTES'
import sys,xml.etree.ElementTree as E
nodes=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
assert sum(n.get('text')=='Отмечено владельцем: CI-TO' for n in nodes)==1
assert not any(n.get('text')=='Отметить выполненным' for n in nodes)
PYNOTES
  note_seen=1
  "$adb" exec-out screencap -p > "$visual_dir/garage-reminder-completed.png"
 fi
 if [[ "$note_seen" == 1 && "$reminder_empty" == 1 ]];then break;fi
 ui_swipe up || break
done
[[ "$note_seen" == 1 && "$reminder_empty" == 1 ]]
# Restore the top of the vehicle so the original ELM scenario follows unchanged.
for attempt in $(seq 1 7);do
 ui_dump
 if grep -Fq 'Диагностика ELM327' "$smoke/ui.xml";then break;fi
 ui_swipe down || break
done
ui_dump
echo 'Reminder confirm, close without mutation, one local record PASS.'
# The new mileage controls can move diagnosis below the viewport.
diag_open=0
for attempt in 1 2 3;do
  if tap_label 'Диагностика ELM327';then diag_open=1;break;fi
  ui_swipe up
  ui_dump
done
[[ "$diag_open" == 1 ]]
sleep 2
"$adb" shell dumpsys activity activities > "$smoke/obd-activity.txt"
grep -E 'topResumedActivity|mResumedActivity' "$smoke/obd-activity.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.ObdActivity'
ui_dump
# The map must not be enabled with no decoded code report.
# Bounded swipes only if the button is below the viewport.
for attempt in 1 2 3; do
  if grep -Fq 'Карта ошибок · условная' "$smoke/ui.xml";then break;fi
  ui_swipe up
  ui_dump
done
python3 - "$smoke/ui.xml" <<'PY'
import sys,xml.etree.ElementTree as E
nodes=list(E.parse(sys.argv[1]).getroot().iter('node'))
for n in nodes:
 if n.attrib.get('text','').casefold()=='карта ошибок · условная':
  assert n.attrib.get('enabled')=='false',n.attrib
  break
else:raise AssertionError('Map gate missing')
PY
"$adb" logcat -d -s AndroidRuntime:E > "$smoke/runtime.txt"
if grep -q 'Process: org.microcore.genesis.kareta' "$smoke/runtime.txt";then cat "$smoke/runtime.txt";exit 1;fi
"$adb" exec-out screencap -p > "$visual_dir/elm-tactile-disabled.png"
echo 'Diagnostic screen without adapter PASS; no codes or engine geometry fabricated.'
# DTC/PID reference uses the offline reader only; no ECU operation.
tap_scrolled 'Расшифровать коды OBD-II'
ui_dump
"$adb" shell dumpsys activity activities > "$smoke/dtc-reference.txt"
grep -E 'topResumedActivity|mResumedActivity' "$smoke/dtc-reference.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.DtcReferenceActivity'
grep -Fq 'Коды неисправностей OBD-II' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/dtc-reference.png"
tap_scrolled 'Коды ошибок · перейти к PID'
ui_dump
grep -Fq 'Параметры PID · перейти к ошибкам' "$smoke/ui.xml"
tap_scrolled 'Найти код'
ui_dump
# The compact lab APK does not contain the 47MB OBDex reference. Verify
# the genuine unavailable state rather than accepting a blank licence card.
tap_scrolled 'Источник и лицензия'
ui_dump
if ! python3 - "$apk" <<'PYDTCASSET'
import zipfile,sys
with zipfile.ZipFile(sys.argv[1]) as z:
 sys.exit(0 if "assets/obdex-mobile.sqlite" in z.namelist() else 1)
PYDTCASSET
then
 source_seen=0
 for attempt in 1 2 3 4;do
  if grep -Fq 'Лицензия недоступна: проверенный справочник не загружен.' "$smoke/ui.xml";then source_seen=1;break;fi
  ui_swipe up
  ui_dump
 done
 [[ "$source_seen" == 1 ]]
fi
"$adb" exec-out screencap -p > "$visual_dir/pid-reference-source.png"
tap_scrolled 'Параметры PID · перейти к ошибкам'
ui_dump
grep -Fq 'Коды ошибок · перейти к PID' "$smoke/ui.xml"
"$adb" shell input keyevent 4
sleep 1
ui_dump
"$adb" shell dumpsys activity activities > "$smoke/dtc-return.txt"
grep -E 'topResumedActivity|mResumedActivity' "$smoke/dtc-return.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.ObdActivity'
echo 'Actual DTC/PID reference mode switch, search, source, and return PASS (no live adapter).'



# Inspect the actual existing ELM route in each palette; no adapter click,
# permission request, or simulated ECU connection. Preserve the fixture car.
obd_palette_capture(){
 local tag="$1" observed="$smoke/obd-controls-$1.txt" density
 density=$("$adb" shell wm density | tail -1 | grep -oE '[0-9]+' | tail -1)
 [[ "$density" -gt 0 ]]
 burger_open
 tap_scrolled 'Диагностика автомобиля ELM327'
 ui_dump
 "$adb" shell dumpsys activity activities > "$smoke/obd-palette-$tag.txt"
 grep -E 'topResumedActivity|mResumedActivity' "$smoke/obd-palette-$tag.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.ObdActivity'
 grep -Fq 'CI-Test-Car' "$smoke/ui.xml"
 # The screen must not be under the Android status/navigation bars.
 # These exact three-button fixture dimensions are observed from wm size.
 local dimensions width height
 dimensions=$("$adb" shell wm size | tail -1 | grep -oE '[0-9]+x[0-9]+')
 width=${dimensions%x*};height=${dimensions#*x}
 python3 - "$smoke/ui.xml" "$density" <<'PYOBDTOP'
import sys,re,xml.etree.ElementTree as E
minimum=round(24*int(sys.argv[2])/160)
nodes=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
for n in nodes:
 if n.get('text')=='Диагностика ELM327':
  m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.get('bounds',''))
  assert m and int(m[2])>=minimum,n
  break
else:raise AssertionError('ELM heading missing')
PYOBDTOP
 "$adb" exec-out screencap -p > "$visual_dir/elm-$tag-top.png"
 : > "$observed"
 for attempt in 1 2 3 4 5 6;do
  python3 - "$smoke/ui.xml" "$density" <<'PYOBDPALETTE' >> "$observed"
import sys,re,xml.etree.ElementTree as E
expected={'Автоподключение ELM327':True,'Выбрать другой адаптер':True,'Начать проверку':False,'Живые графики · до 2 минут':False,'Отменить':False,'Карта ошибок · условная':False,'Расшифровать коды OBD-II':True,'Сохранить отчёт в историю автомобиля':False}
for n in E.parse(sys.argv[1]).getroot().iter('node'):
 a=n.attrib; label=a.get('text','')
 if label not in expected:continue
 assert a.get('class')=='android.widget.Button' and (a.get('enabled')=='true')==expected[label],a
 bounds=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',a.get('bounds',''))
 if bounds and int(bounds[3])>int(bounds[1]) and int(bounds[4])-int(bounds[2])>=round(48*int(sys.argv[2])/160):print(label)
PYOBDPALETTE
  if [[ "$(sort -u "$observed"|wc -l)" -eq 8 ]];then break;fi
  ui_swipe up
  ui_dump
 done
 [[ "$(sort -u "$observed"|wc -l)" -eq 8 ]]
 # Reach the actual last row rather than stopping once controls have been seen.
 local history_visible=0
 for attempt in 1 2 3 4;do
  if python3 - "$smoke/ui.xml" "$density" "$height" <<'PYOBDHISTORY'
import sys,re,xml.etree.ElementTree as E
minimum=round(24*int(sys.argv[2])/160);maximum=int(sys.argv[3])-round(48*int(sys.argv[2])/160)
for n in E.parse(sys.argv[1]).getroot().iter('node'):
 if n.attrib.get('text')!='Нет сохранённых диагностик':continue
 m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.attrib.get('bounds',''))
 if m and int(m[2])>=minimum and int(m[4])<=maximum and int(m[4])-int(m[2])>=round(28*int(sys.argv[2])/160):sys.exit(0)
sys.exit(1)
PYOBDHISTORY
  then history_visible=1;break;fi
  ui_swipe up
  ui_dump
 done
 [[ "$history_visible" == 1 ]]
 "$adb" exec-out screencap -p > "$visual_dir/elm-$tag-bottom.png"
 tap_scrolled 'Расшифровать коды OBD-II'
 ui_dump
 "$adb" shell dumpsys activity activities > "$smoke/dtc-palette-$tag.txt"
 grep -E 'topResumedActivity|mResumedActivity' "$smoke/dtc-palette-$tag.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.DtcReferenceActivity'
 grep -Fq 'Коды неисправностей OBD-II' "$smoke/ui.xml"
 python3 - "$smoke/ui.xml" "$density" <<'PYDTCTOP'
import sys,re,xml.etree.ElementTree as E
minimum=round(24*int(sys.argv[2])/160)
for n in E.parse(sys.argv[1]).getroot().iter('node'):
 if n.get('text')=='Коды неисправностей OBD-II':
  m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.get('bounds',''))
  assert m and int(m[2])>=minimum,n.attrib
  break
else:raise AssertionError('DTC heading missing')
PYDTCTOP
 # Short, single-line example stays visible even with font scaling. The
 # full hint and native field must remain in the accessibility tree.
 grep -Fq 'P0300 или текст' "$smoke/ui.xml"
 "$adb" exec-out screencap -p > "$visual_dir/dtc-$tag-top.png"
 tap_scrolled 'Источник и лицензия'
 ui_dump
 # The compact lab is missing the licensed reference family; capture its
 # complete explanatory row above system navigation, including the tall-font case.
 if ! python3 - "$apk" <<'PYDTCPALETTEASSET'
import zipfile,sys
with zipfile.ZipFile(sys.argv[1]) as z:
 sys.exit(0 if "assets/obdex-mobile.sqlite" in z.namelist() else 1)
PYDTCPALETTEASSET
 then
  local source_visible=0
  for attempt in 1 2 3 4;do
   if python3 - "$smoke/ui.xml" "$density" "$height" "$tag" <<'PYDTCSOURCE'
import sys,re,xml.etree.ElementTree as E
minimum=round(24*int(sys.argv[2])/160);maximum=int(sys.argv[3])-round(48*int(sys.argv[2])/160)
rowheight=round((28 if sys.argv[4]=='480' else 54 if sys.argv[4]=='large-font' else 40)*int(sys.argv[2])/160)
for n in E.parse(sys.argv[1]).getroot().iter('node'):
 if n.get('text')!='Лицензия недоступна: проверенный справочник не загружен.':continue
 m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.get('bounds',''))
 if m and int(m[2])>=minimum and int(m[4])<=maximum and int(m[4])-int(m[2])>=rowheight:sys.exit(0)
sys.exit(1)
PYDTCSOURCE
   then source_visible=1;break;fi
   ui_swipe up
   ui_dump
  done
  [[ "$source_visible" == 1 ]]
 fi
 "$adb" exec-out screencap -p > "$visual_dir/dtc-$tag-source.png"
 "$adb" shell input keyevent 4
 sleep 1
 ui_dump
 "$adb" shell dumpsys activity activities > "$smoke/dtc-palette-return-$tag.txt"
 grep -E 'topResumedActivity|mResumedActivity' "$smoke/dtc-palette-return-$tag.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.ObdActivity'
 "$adb" shell input keyevent 4
 sleep 1
 ui_dump
 nav_action tap 'Главная'
 ui_dump
 nav_action assert 'Главная'
 echo "Actual ELM tactile $tag controls and disabled gates PASS; no adapter operation."
 # Same fixture, now the presentation-only ESP32 preview. Never press the
 # connection or Wi-Fi controls in this palette pass.
 tap_scrolled 'Мой гараж'
 ui_dump
 tap_scrolled 'Стенд катушек ESP32 · Wi-Fi'
 ui_dump
 "$adb" shell dumpsys activity activities > "$smoke/esp32-palette-$tag.txt"
 grep -E 'topResumedActivity|mResumedActivity' "$smoke/esp32-palette-$tag.txt" | grep -F 'org.microcore.genesis.kareta/org.microcore.genesis.lab.IgnitionPreviewActivity'
 grep -Fq 'Силовое питание и катушка должны быть отключены' "$smoke/ui.xml"
 python3 - "$smoke/ui.xml" "$density" <<'PYESP32TOP'
import sys,re,xml.etree.ElementTree as E
minimum=round(24*int(sys.argv[2])/160)
for n in E.parse(sys.argv[1]).getroot().iter('node'):
 if n.get('text')=='Стенд катушек':
  m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.get('bounds',''))
  assert m and int(m[2])>=minimum,n.attrib
  break
else:raise AssertionError('ESP32 heading missing')
PYESP32TOP
 "$adb" exec-out screencap -p > "$visual_dir/esp32-$tag-top.png"
 local passive_seen=0 dial_seen=0
 for attempt in 1 2 3 4 5;do
  if grep -Fq 'Связь не проверена' "$smoke/ui.xml";then passive_seen=1;fi
  if grep -Fq 'Расчётные обороты, от 100 до 6000 в минуту; стендом не управляет' "$smoke/ui.xml" && grep -Fq '1000 об/мин' "$smoke/ui.xml";then dial_seen=1;break;fi
  ui_swipe up
  ui_dump
 done
 [[ "$passive_seen" == 1 && "$dial_seen" == 1 ]]
 "$adb" exec-out screencap -p > "$visual_dir/esp32-$tag-calculation.png"
 "$adb" shell input keyevent 4
 sleep 1
 ui_dump
 nav_action tap 'Главная'
 ui_dump
 nav_action assert 'Главная'
 echo "Actual ESP32 tactile $tag: passive and local calculation PASS."
}

# Dashboard design on a normal-size phone and the original narrow view with
# enlarged fonts. Only the disposable test emulator is altered; no real data.
"$adb" shell input keyevent 4
sleep 1
ui_dump
nav_action tap 'Главная'
ui_dump
nav_action assert 'Главная'
obd_palette_capture brand
for pair in 'Тёмный графит|graphite' 'Светлая керамика|ceramic' 'Гармония · малахит|malachite' 'Гармония · фиалка|violet';do
 theme_dialog
 theme_select "${pair%|*}"
 obd_palette_capture "${pair#*|}"
done
theme_dialog
theme_select 'Фирменная Карета'
nav_action assert 'Главная'
"$adb" shell wm size 480x800
sleep 3
ui_dump
nav_action assert 'Главная'
"$adb" exec-out screencap -p > "$visual_dir/home-480.png"
theme_dialog
"$adb" exec-out screencap -p > "$visual_dir/theme-chooser-480-top.png"
modal_nav_contrast theme-chooser-480-top
tap_scrolled 'Отмена'
ui_dump
nav_action assert 'Главная'
obd_palette_capture 480
city_modal_open
"$adb" exec-out screencap -p > "$visual_dir/city-modal-480.png"
modal_nav_contrast city-480
"$adb" shell input keyevent 4
sleep 1
ui_dump
notices_capture 480
burger_capture 480
geo_capture 480
nav_action tap 'Мой аккаунт'
ui_dump
nav_action assert 'Мой аккаунт'
"$adb" exec-out screencap -p > "$visual_dir/account-480.png"
chat_capture 480
activation_viewport 480
nav_action tap 'Сообщество'
ui_dump
nav_action assert 'Сообщество'
"$adb" exec-out screencap -p > "$visual_dir/community-480.png"
nav_action tap 'Главная';ui_dump
flat_shell_capture 480
nav_action tap 'Сообщество';ui_dump
hermes_hidden
community_surface_capture 480
nav_action tap 'Главная'
"$adb" shell wm size 320x640
"$adb" shell setprop log.tag.KaretaCommunityLayout DEBUG
"$adb" shell settings put system font_scale 1.30
sleep 3
ui_dump
nav_action assert 'Главная'
"$adb" exec-out screencap -p > "$visual_dir/home-large-font.png"
flat_shell_capture large-font
theme_dialog
"$adb" exec-out screencap -p > "$visual_dir/theme-chooser-large-font-top.png"
modal_nav_contrast theme-chooser-large-font-top
tap_scrolled 'Гармония · фиалка'
ui_dump
"$adb" exec-out screencap -p > "$visual_dir/theme-chooser-large-font-bottom.png"
tap_scrolled 'Отмена'
ui_dump
nav_action assert 'Главная'
obd_palette_capture large-font
# Actual small viewport: a scrolled garage list must return to the same row.
tap_scrolled 'Мой гараж';ui_dump
garage_row_bounds(){
 python3 - "$smoke/ui.xml" <<'PYWORLD'
import re,sys,xml.etree.ElementTree as E
nodes=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
# A visible top heading would let a reset-to-zero implementation pass.
if any(n.get('text')=='Личные объекты' for n in nodes):sys.exit(1)
a=[n for n in nodes if n.get('text')=='CI-Test-Car']
if len(a)!=1:sys.exit(1)
m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',a[0].get('bounds',''))
if not m or int(m[4])-int(m[2])<10:sys.exit(1)
print(a[0]['bounds'])
PYWORLD
}
garage_before=''
for _ in $(seq 1 6);do
 ui_dump
 if garage_before="$(garage_row_bounds)";then break;fi
 ui_swipe up
done
[[ -n "$garage_before" ]]
"$adb" exec-out screencap -p > "$visual_dir/garage-list-before-object.png"
tap_label 'CI-Test-Car';ui_dump
grep -Fq 'CI-Test-Car' "$smoke/ui.xml"
"$adb" shell input keyevent 4
sleep 1;ui_dump
garage_after="$(garage_row_bounds)"
[[ "$garage_after" == "$garage_before" ]]
"$adb" exec-out screencap -p > "$visual_dir/garage-list-after-object.png"
"$adb" shell input keyevent 4
ui_dump;nav_action assert 'Главная'
echo 'Actual narrow garage list viewport restored exactly after opening object and Back PASS.'
city_modal_open
"$adb" exec-out screencap -p > "$visual_dir/city-modal-large-font.png"
modal_nav_contrast city-large-font
"$adb" shell input keyevent 4
sleep 1
ui_dump
notices_capture large-font
burger_capture large-font
geo_capture large-font
nav_action tap 'Мой аккаунт'
ui_dump
nav_action assert 'Мой аккаунт'
 "$adb" exec-out screencap -p > "$visual_dir/account-large-font.png"
account_check large-font
chat_capture large-font
activation_viewport large-font
# Owner requests icon-only nav: real hierarchy preserves five names, no text
# and 48dp click bounds, including 1.30 font scale.
nav_action assert 'Мой аккаунт'
echo 'Actual large-font icon-only navigation: five names and no visible captions PASS.'
nav_action tap 'Сообщество'
ui_dump
nav_action assert 'Сообщество'
"$adb" exec-out screencap -p > "$visual_dir/community-large-font.png"
# With larger text, scroll to the filters if the masthead uses the whole first viewport.
tap_scrolled 'Вопросы и советы'
ui_dump
python3 - "$smoke/ui.xml" <<'PYBIGFILTER'
import sys,xml.etree.ElementTree as E
nodes=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
assert any(n.get('text')=='Вопросы и советы' and n.get('clickable')=='true' and n.get('selected')=='true' for n in nodes)
PYBIGFILTER
"$adb" logcat -d -s KaretaCommunityLayout:D > "$smoke/community-caption-layout.txt"
python3 - "$smoke/community-caption-layout.txt" <<'PYCATEGORYWORDS'
import sys
lines=open(sys.argv[1]).read().splitlines()
for label in ("Мастера","СТО","Магазины"):
 matches=[line for line in lines if f"font=1.3 category={label} complete=" in line]
 assert matches and matches[-1].endswith("complete=true"),(label,matches)
PYCATEGORYWORDS
echo 'Actual large-font community category words complete PASS.'
community_surface_capture large-font


"$adb" shell settings put system font_scale 1.00
"$adb" shell wm size reset
echo 'Responsive dashboard: 480dp and narrow 1.30 font-scale five-control checks PASS.'

# Strict native app/view identity and live preview state, beyond screen pixels.
source android/tests/live-theme-native-ui.sh

# Additional synthetic seeded UI gate; normal missing-seed smoke above stays mandatory.
source android/tests/service-fixture-ui.sh
