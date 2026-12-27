# Sourced ONLY at the end of the normal disposable emulator UI smoke.
# No permissions, no account activation, networking or real catalog data.
[[ "${ANDROID_SERIAL:-}" == emulator-5554 ]]
[[ "$("$adb" shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
fixture="$smoke/KARETA-SYNTHETIC-UI-ONLY.apk"
bash android/build-service-fixture-apk.sh "$fixture"
"$adb" shell am force-stop org.microcore.genesis.kareta
# Capture package identity and permission state of the existing normal smoke
# app. The separately signed synthetic app must not change it.
fixture_owner_receipt(){
  "$adb" shell pm path org.microcore.genesis.kareta | tr -d '\r' > "$smoke/fixture-owner-$1.path"
  grep -q '^package:' "$smoke/fixture-owner-$1.path"
  "$adb" shell dumpsys package org.microcore.genesis.kareta > "$smoke/fixture-owner-$1.raw"
  python3 - "$smoke/fixture-owner-$1.raw" > "$smoke/fixture-owner-$1.permissions" <<'PYPACKAGE'
import re,sys
s=open(sys.argv[1]).read()
if 'Package [org.microcore.genesis.kareta]' not in s:raise SystemExit('missing normal app')
versions=re.findall(r'^\s*versionCode=([0-9]+)(?:\s|$)',s,re.M)
if len(versions)!=1:raise SystemExit('ambiguous normal app version')
print(versions[0])
for permission,grant in sorted(set(re.findall(r'^\s*(android\.permission\.[A-Z_]+): granted=(true|false)',s,re.M))):
 print(permission,grant)
PYPACKAGE
}
fixture_no_grants(){
  "$adb" shell dumpsys package org.microcore.genesis.kareta.fixture > "$smoke/fixture-package.raw"
  python3 - "$smoke/fixture-package.raw" <<'PYFIXTURE'
import re,sys
s=open(sys.argv[1]).read()
if 'Package [org.microcore.genesis.kareta.fixture]' not in s:raise SystemExit('missing isolated fixture')
if re.search(r'^\s*android\.permission\.INTERNET(?:\s|:|$)',s,re.M):raise SystemExit('fixture INTERNET requested')
for name in ('CAMERA','READ_CONTACTS','ACCESS_COARSE_LOCATION','POST_NOTIFICATIONS','BLUETOOTH_CONNECT'):
 if re.search(r'^\s*android\.permission\.'+name+r': granted=true',s,re.M):raise SystemExit('unexpected fixture grant: '+name)
PYFIXTURE
}
fixture_owner_receipt before
"$adb" install "$fixture"
fixture_no_grants
"$adb" shell wm density 160
"$adb" shell settings put system font_scale 1.00
"$adb" shell wm size 360x800
fixture_launch(){
  "$adb" shell am force-stop org.microcore.genesis.kareta.fixture
  "$adb" shell am start -W -n org.microcore.genesis.kareta.fixture/org.microcore.genesis.lab.MainActivity >/dev/null
  sleep 2;ui_dump
  if grep -Fq 'Доступы Кареты' "$smoke/ui.xml";then tap_label 'Не сейчас';ui_dump;fi
  nav_action tap 'Услуги';ui_dump
  for _ in $(seq 1 10);do
    if grep -Fq '52 записей ·' "$smoke/ui.xml";then return 0;fi
    sleep 1;ui_dump
  done
  echo 'Missing verified synthetic archive';return 1
}
# Scroll just enough that the first pair is visible at the same time.
fixture_pair(){
  local tag="$1" columns="$2" attempt rc
  for attempt in $(seq 1 8);do
    ui_dump
    if python3 - "$smoke/ui.xml" "$columns" <<'PYPAIR'
import sys,re,xml.etree.ElementTree as E
nodes=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
rect=[]
for label in ('ТЕСТ категория 01','ТЕСТ категория 02'):
 q=[n for n in nodes if n.get('content-desc')==label and n.get('clickable')=='true' and n.get('enabled')=='true']
 if not q:sys.exit(1)
 if len(q)!=1:raise SystemExit(2)
 m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',q[0]['bounds'])
 if not m:raise SystemExit(2)
 b=tuple(map(int,m.groups()))
 if b[2]-b[0]<48 or b[3]-b[1]<48:sys.exit(1)
 rect.append(b)
a,b=rect
if sys.argv[2]=='2':
 if not(a[2]<=b[0] and abs(a[1]-b[1])<=2):raise SystemExit(2)
else:
 if not(a[3]<=b[1] and abs(a[0]-b[0])<=2):raise SystemExit(2)
PYPAIR
    then
      "$adb" exec-out screencap -p > "$visual_dir/synthetic-services-$tag.png"
      return 0
    else rc=$?;[[ "$rc" == 1 ]]||return "$rc";fi
    # Fixed small step in the largest visible vertical scroll pane.
    local coords x start end
    coords=$(python3 - "$smoke/ui.xml" <<'PYSCROLL'
import sys,re,xml.etree.ElementTree as E
rect=[]
for n in E.parse(sys.argv[1]).getroot().iter('node'):
 if n.attrib.get('scrollable')!='true':continue
 m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.attrib.get('bounds',''))
 if m:
  x,y,r,b=map(int,m.groups())
  if r-x>48 and b-y>120:rect.append(((r-x)*(b-y),x,y,r,b))
if not rect:raise SystemExit(1)
_,x,y,r,b=max(rect);mid=(x+r)//2;start=y+3*(b-y)//4
print(mid,start,max(y+24,start-110))
PYSCROLL
)
    read -r x start end <<< "$coords"
    "$adb" shell input swipe "$x" "$start" "$x" "$end" 300
    sleep 1
  done
  echo "Synthetic pair missing: $tag";return 1
}
# For the long paged modal, wait for an enabled full-height next-page
# action instead of tapping a one-pixel clipped child at the scroll edge.
fixture_next_page(){
 local coords x y attempt
 for attempt in $(seq 1 12);do
  ui_dump
  if coords=$(python3 - "$smoke/ui.xml" <<'PYNEXTPAGE'
import sys,re,xml.etree.ElementTree as E
nodes=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node')]
matches=[n for n in nodes if n.get('content-desc')=='Следующая страница' and n.get('clickable')=='true' and n.get('enabled')=='true']
if len(matches)!=1:sys.exit(1)
m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',matches[0]['bounds'])
if not m:sys.exit(1)
x,y,r,b=map(int,m.groups())
if min(r-x,b-y)<48:sys.exit(1)
print((x+r)//2,(y+b)//2)
PYNEXTPAGE
  );then
   read -r x y <<< "$coords";"$adb" shell input tap "$x" "$y";sleep 1;return 0
  fi
  ui_swipe up || break
 done
 echo 'Missing visible next-page action';return 1
}
# Compare actual fixed title pixels before/after scrolling, aligned using the
# visible text bounds (Hermes may legitimately hide and shift the section).
fixture_header_capture(){
  local tag="$1"
  ui_dump
  cp "$smoke/ui.xml" "$smoke/fixture-header-$tag.xml"
  "$adb" exec-out screencap > "$smoke/fixture-header-$tag.raw"
  "$adb" exec-out screencap -p > "$visual_dir/synthetic-header-$tag.png"
}
fixture_header_check(){
  python3 android/tests/check-service-header-clip.py \
    "$smoke/fixture-header-$1-before.xml" "$smoke/fixture-header-$1-before.raw" \
    "$smoke/fixture-header-$1-after.xml" "$smoke/fixture-header-$1-after.raw"
}
# The real seed has 26 categories, exceeding the 24-card visible grid.
# Follow the actual paged picker, preserve category 26 and reset the same
# source to all 52 records. A fixed capped grid may not lose any category.
fixture_launch
fixture_pair brand-360 2
tap_scrolled 'Категория: Все категории  ▾';ui_dump
grep -Fq 'Страница 1 из 2' "$smoke/ui.xml"
fixture_next_page;ui_dump
grep -Fq 'Страница 2 из 2' "$smoke/ui.xml"
tap_scrolled 'ТЕСТ категория 26. 2 записей';ui_dump
grep -Fq 'Категория: ТЕСТ категория 26' "$smoke/ui.xml"
grep -Fq '2 записей ·' "$smoke/ui.xml"
tap_scrolled 'ТЕСТ услуга 26-2. Цена не подтверждена';ui_dump
grep -Fq 'ТЕСТ услуга 26-2' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/synthetic-service-paged-detail.png"
tap_scrolled '‹ К списку';ui_dump
tap_scrolled 'Категория: ТЕСТ категория 26  ▾';ui_dump
grep -Fq 'Страница 2 из 2' "$smoke/ui.xml"
tap_scrolled 'Все категории';ui_dump
grep -Fq '52 записей ·' "$smoke/ui.xml"
echo 'PASS synthetic category pagination: 26th retained, selected, detail, reopen and reset to all 52.'
fixture_pair brand-reset-360 2
tap_label 'ТЕСТ категория 01';ui_dump
grep -Fq '2 записей ·' "$smoke/ui.xml"
tap_scrolled 'ТЕСТ услуга 01-1. Цена не подтверждена';ui_dump
grep -Fq 'ТЕСТ услуга 01-1' "$smoke/ui.xml"
grep -Fq 'Справочная карточка · не заявка и не оферта' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/synthetic-service-detail.png"
tap_scrolled '‹ К списку';ui_dump
grep -Fq '2 записей ·' "$smoke/ui.xml"
# Query text is constrained to synthetic numeric suffix; no clipboard or account data.
python3 - "$smoke/ui.xml" <<'PYINPUT' > "$smoke/fixture-search.xy"
import sys,re,xml.etree.ElementTree as E
n=[n.attrib for n in E.parse(sys.argv[1]).getroot().iter('node') if n.attrib.get('class')=='android.widget.EditText']
if len(n)!=1:raise SystemExit('search missing')
z=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n[0]['bounds'])
if not z:raise SystemExit('search outside')
a,b,c,d=map(int,z.groups());print((a+c)//2,(b+d)//2)
PYINPUT
read -r x y < "$smoke/fixture-search.xy"
"$adb" shell input tap "$x" "$y"
"$adb" shell input text '01-2';ui_dump
tap_label 'Найти';ui_dump
grep -Fq '1 записей ·' "$smoke/ui.xml"
tap_scrolled 'ТЕСТ услуга 01-2. Цена не подтверждена';ui_dump
grep -Fq 'ТЕСТ услуга 01-2' "$smoke/ui.xml"
"$adb" exec-out screencap -p > "$visual_dir/synthetic-service-search-detail.png"
# Start a fresh screen for each theme to avoid saved scroll/selection state.
for pair in 'Тёмный графит|graphite' 'Светлая керамика|ceramic' 'Гармония · малахит|malachite' 'Гармония · фиалка|violet';do
  fixture_launch
  nav_action tap 'Главная';ui_dump
  theme_dialog;theme_select "${pair%|*}"
  fixture_launch
  fixture_pair "${pair#*|}-360" 2
done
fixture_launch
nav_action tap 'Главная';ui_dump
theme_dialog;theme_select 'Фирменная Карета'
"$adb" shell wm size 480x800
fixture_launch;fixture_pair brand-480 2
"$adb" shell wm size 320x800
fixture_launch;fixture_header_capture 320-before;fixture_pair brand-320 1
fixture_header_capture 320-after;fixture_header_check 320
"$adb" shell settings put system font_scale 1.30
fixture_launch;fixture_header_capture large-before;fixture_pair brand-large 1
fixture_header_capture large-after;fixture_header_check large
"$adb" shell settings put system font_scale 1.00
"$adb" shell wm size reset
"$adb" shell wm density reset
fixture_no_grants
"$adb" uninstall org.microcore.genesis.kareta.fixture
fixture_owner_receipt after
cmp "$smoke/fixture-owner-before.path" "$smoke/fixture-owner-after.path"
cmp "$smoke/fixture-owner-before.permissions" "$smoke/fixture-owner-after.permissions"
echo 'PASS synthetic fixture removed, normal app package and permission receipt unchanged.'
echo 'PASS actual synthetic service category layouts and detail/search/a11y in isolated emulator (not owner or real data).'
