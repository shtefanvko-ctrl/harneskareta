#!/bin/bash
# ONLY disposable hosted Ubuntu CI VM. Root service/account changes; never run on KaretaMeneger.
set -Eeuo pipefail
[[ ${GITHUB_ACTIONS:-} == true && ${RUNNER_ENVIRONMENT:-} == github-hosted && -n ${RUNNER_TEMP:-} && $(id -u) != 0 ]] || { echo 'Hosted CI only' >&2;exit 1; }
p=$(cd "$(dirname "$0")/.." && pwd);dst=/usr/lib/kareta-microcore/api-server
# Hosted fixture diagnostics only; never print database config or credentials.
report_failure(){
  local status=$?;trap - ERR
  sudo systemctl status --no-pager kareta-api-fpm.service kareta-api-http.service || true
  sudo journalctl --no-pager -n 60 -u kareta-api-fpm.service -u kareta-api-http.service || true
  sudo tail -n 30 /run/kareta-api/fpm-error.log 2>/dev/null || true
  sudo stat -c '%n %U:%G %a %F' /run/kareta-api /run/kareta-api/php-fpm.sock /etc/kareta-microcore /etc/kareta-microcore/api-db.php || true
  exit "$status"
}
trap report_failure ERR
bash "$p/tests/postinst-readiness-ci.sh"

for t in "$dst" /etc/kareta-microcore/api-db.php /var/lib/kareta-api-install;do [[ ! -e "$t" && ! -L "$t" ]] || { echo 'preexisting host state; do not proceed' >&2; exit 1; };done
! getent passwd kareta-api >/dev/null
db_variant=${KARETA_CI_DB_VARIANT:-mariadb}
case "$db_variant" in mysql|mariadb) ;; *) exit 1;; esac
sudo systemctl start "$db_variant.service"
client=$(command -v mysql || command -v mariadb)
admin_options=(--no-defaults)
if [[ "$db_variant" == mysql ]];then admin_options=(--defaults-file=/etc/kareta-microcore/mysql-admin.cnf);fi
admin(){ sudo "$client" "${admin_options[@]}" --protocol=socket --socket=/run/mysqld/mysqld.sock --user=root --batch --skip-column-names "$@"; }
[[ $(admin -e "SELECT COUNT(*) FROM information_schema.SCHEMATA WHERE SCHEMA_NAME='kareta_microcore_api'; SELECT COUNT(*) FROM mysql.user WHERE User='kareta_api_reader' AND Host='localhost';") == $'0\n0' ]]
# Synthetic unrelated DB marker must survive untouched.
admin -e 'CREATE DATABASE kareta_ci_legacy_fixture; CREATE TABLE kareta_ci_legacy_fixture.marker(id INT PRIMARY KEY,value VARCHAR(20)); INSERT INTO kareta_ci_legacy_fixture.marker VALUES(1,"legacy-fixture");'
# Exercise actual DEB maintainer scripts on this isolated VM, not merely file
# copies and a provision call. The core readiness unit in this CI-specific
# fixture is a stub; the full private catalog/native generation is separately
# verified outside GitHub. Production packaging must never use this fixture.
work=$(mktemp -d "$RUNNER_TEMP/kareta-api-deb.XXXXXX")
pkg="$work/kareta-api-fixture.deb"; root="$work/root"
mkdir -p "$root/DEBIAN" "$root/usr/lib/systemd/system" "$root/usr/lib/kareta-microcore/api-server/"{api,lib,sql,install} "$root/usr/share/doc/kareta-microcore"
install -m0644 "$p/packaging/control" "$root/DEBIAN/control"
for f in preinst postinst; do install -m0755 "$p/packaging/$f" "$root/DEBIAN/$f";done
install -m0755 "$p/packaging/preflight-install.sh" "$root/usr/share/doc/kareta-microcore/"
for f in "$p/api/"*.php;do install -m0644 "$f" "$root$dst/api/";done
for f in "$p/lib/"*.php;do install -m0644 "$f" "$root$dst/lib/";done
for f in "$p/sql/"*.sql;do install -m0644 "$f" "$root$dst/sql/";done
for f in provision-api.sh fpm-start.sh verify-origin.py grant-policy.py;do install -m0755 "$p/install/$f" "$root$dst/install/";done
for f in nginx.conf fastcgi-common.conf php-fpm.conf;do install -m0644 "$p/install/$f" "$root$dst/install/";done
for f in kareta-api-fpm.service kareta-api-http.service;do install -m0644 "$p/install/$f" "$root/usr/lib/systemd/system/";done
# Optional real static native build and synthetic 19-database fixture.
# Only the hosted Linux package job sets this, never production packaging.
native=${KARETA_CI_NATIVE_BINARY:-}
if [[ -n "$native" ]]; then
  [[ "$native" = /* && -f "$native" && -x "$native" && ! -L "$native" ]]
  repo=$(cd "$p/../.." && pwd)
  core="$root/usr/lib/kareta-microcore"
  mkdir -p "$core/catalog-tools" "$root/usr/share/kareta-microcore"
  install -m0755 "$native" "$core/microcore-node"
  install -m0644 "$p/packaging/prepare.py" "$core/prepare.py"
  install -m0644 "$p/packaging/kareta-microcore.service" "$root/usr/lib/systemd/system/"
  for f in stage-catalog-generation.py validate-catalog-reader-schema.py validate-catalog-snapshot.py prepare-catalog-snapshot.py export-catalog-envelope.py;do
    install -m0644 "$repo/docs/$f" "$core/catalog-tools/"
  done
  install -m0644 "$repo/android/app/CatalogSchemaSpec.java" "$core/catalog-tools/"
  python3 "$p/tests/native-catalog-fixture.py" "$repo" "$root/usr/share/kareta-microcore/catalog-source"
  # The source is a public reference input; private node state is not packaged.
  chmod 0755 "$root/usr/share/kareta-microcore/catalog-source"
  chmod 0644 "$root/usr/share/kareta-microcore/catalog-source/"*
else
cat > "$root/usr/lib/systemd/system/kareta-microcore.service" <<'FIXTURE'
[Unit]
Description=CI ONLY: synthetic core-ready gate, no real catalog
[Service]
Type=oneshot
User=kareta-microcore
Group=kareta-microcore
StateDirectory=kareta-microcore
StateDirectoryMode=0700
ExecStart=/usr/bin/true
RemainAfterExit=yes
[Install]
WantedBy=multi-user.target
FIXTURE
fi
dpkg-deb --build --root-owner-group "$root" "$pkg" >/dev/null
bash "$p/packaging/preflight-install.sh" "$pkg"
# Test the recovery marker on this disposable runner before changing packages.
[[ ! -e /var/lib/mysql-8.0 && ! -L /var/lib/mysql-8.0 ]]
sudo mkdir /var/lib/mysql-8.0
printf 'ci-known-marker\n' | sudo tee /var/lib/mysql-8.0/ci-marker >/dev/null
if bash "$p/packaging/preflight-install.sh" "$pkg";then echo "preflight accepted recovery marker" >&2;exit 1;fi
if sudo "$root/DEBIAN/preinst" install;then echo "preinst accepted recovery marker" >&2;exit 1;fi
if sudo "$root/DEBIAN/postinst" configure;then echo "postinst accepted recovery marker" >&2;exit 1;fi
[[ "$(sudo cat /var/lib/mysql-8.0/ci-marker)" == ci-known-marker ]]
! getent passwd kareta-microcore >/dev/null
sudo rm /var/lib/mysql-8.0/ci-marker
sudo rmdir /var/lib/mysql-8.0
sudo -n env DEBIAN_FRONTEND=noninteractive apt-get -y --no-remove install "$pkg"
[[ $(dpkg-query -W -f='${db:Status-Status}' kareta-microcore) == installed ]]
sudo systemctl is-active --quiet kareta-microcore.service kareta-api-fpm.service kareta-api-http.service
invocations(){ for unit in kareta-microcore.service kareta-api-fpm.service kareta-api-http.service;do sudo systemctl show --property=InvocationID --value "$unit";done; }
mapfile -t initial_invocations < <(invocations)
[[ ${#initial_invocations[@]} == 3 ]]
for id in "${initial_invocations[@]}";do [[ "$id" =~ ^[a-fA-F0-9]{32}$ && "$id" != 00000000000000000000000000000000 ]];done
sudo "$dst/install/verify-origin.py"
if [[ -n "$native" ]];then
  # Verify real installed identity and signed generation without printing key or owner.
  state=/var/lib/kareta-microcore
  key1=$(sudo sha256sum "$state/node/device.key"|cut -d' ' -f1)
  cur1=$(sudo sha256sum "$state/current.json"|cut -d' ' -f1)
  sudo -u kareta-microcore python3 - "$state" <<'NATIVE_CHECK'
import json,pathlib,sqlite3,sys
root=pathlib.Path(sys.argv[1]);d=json.loads((root/'current.json').read_bytes())
if d['generation']!=1:raise ValueError('fresh generation not 1')
snap=root/'generations'/f"g-{d['generation']:019d}"
dbs=list(snap.glob('*.sqlite'))
if len(dbs)!=19:raise ValueError('wrong database count')
for db in dbs:
    with sqlite3.connect(db.as_uri()+'?mode=ro&immutable=1',uri=True) as conn:
        if conn.execute('PRAGMA quick_check').fetchall()!=[('ok',)]:raise ValueError('invalid SQLite fixture')
print('PASS real native core and 19 SQLite databases under installed service')
NATIVE_CHECK
  echo 'PASS actual hosted DEB install with static native core, synthetic catalog and real API'
else
  echo 'PASS actual DEB dependency/install/postinst on hosted SQL VM (synthetic core-ready fixture, API real)'
fi
# Hash receipts compare without outputting secret or config content.
secret1=$(sudo sha256sum /var/lib/kareta-api-install/owner.secret|cut -d' ' -f1);conf1=$(sudo sha256sum /etc/kareta-microcore/api-db.php|cut -d' ' -f1)
admin < "$p/tests/schema-fixtures.sql"
sudo -n env DEBIAN_FRONTEND=noninteractive apt-get -y --no-remove --reinstall install "$pkg"
[[ $(dpkg-query -W -f='${db:Status-Status}' kareta-microcore) == installed ]]
[[ "$secret1" == "$(sudo sha256sum /var/lib/kareta-api-install/owner.secret|cut -d' ' -f1)" && "$conf1" == "$(sudo sha256sum /etc/kareta-microcore/api-db.php|cut -d' ' -f1)" ]]
sudo systemctl is-active --quiet kareta-microcore.service kareta-api-fpm.service kareta-api-http.service
mapfile -t renewed_invocations < <(invocations)
[[ ${#renewed_invocations[@]} == 3 ]]
for i in 0 1 2;do [[ "${renewed_invocations[i]}" =~ ^[a-fA-F0-9]{32}$ && "${renewed_invocations[i]}" != 00000000000000000000000000000000 && "${renewed_invocations[i]}" != "${initial_invocations[i]}" ]];done
echo 'PASS all three actual systemd invocations refreshed during DEB reinstall'
if [[ -n "$native" ]];then
  [[ "$key1" == "$(sudo sha256sum "$state/node/device.key"|cut -d' ' -f1)" ]]
  [[ "$cur1" == "$(sudo sha256sum "$state/current.json"|cut -d' ' -f1)" ]]
  echo 'PASS real native reinstall retains identity and signed generation'
fi
sudo systemctl restart kareta-api-fpm.service kareta-api-http.service
sudo "$dst/install/verify-origin.py"
admin < "$p/tests/schema-assert.sql"
[[ $(admin -e 'SELECT value FROM kareta_ci_legacy_fixture.marker WHERE id=1') == legacy-fixture ]]
python3 - <<'PY'
import json,urllib.request
r=urllib.request.build_opener(urllib.request.ProxyHandler({}))
def query(a):
 with r.open('http://127.0.0.1:17887/api/db.php?action='+a,timeout=3) as s:return json.load(s)
a=query('services.catalog');b=query('masters.catalog&type=all');assert [x['id'] for x in a['data']['services']]==['fixture-public'];assert [x['id'] for x in b['data']['masters']]==['fixture-m'];assert [x['id'] for x in b['data']['stations']]==['fixture-s']
assert query('auth.whatsapp.capabilities')['enabled'] is False
PY
# Refuse unexpected existing config, preserve exact bytes, then restore own fixture in this disposable CI environment.
sudo cp --preserve=mode,ownership /etc/kareta-microcore/api-db.php /etc/kareta-microcore/api-db.php.ci-backup
restore(){ sudo mv -T /etc/kareta-microcore/api-db.php.ci-backup /etc/kareta-microcore/api-db.php; };trap restore EXIT
printf '\n// CI deliberately changed configuration\n' | sudo tee -a /etc/kareta-microcore/api-db.php >/dev/null
bad=$(sudo sha256sum /etc/kareta-microcore/api-db.php|cut -d' ' -f1)
if sudo "$dst/install/provision-api.sh";then echo 'unexpected config accepted' >&2;exit 1;fi
[[ "$bad" == "$(sudo sha256sum /etc/kareta-microcore/api-db.php|cut -d' ' -f1)" ]]
restore;trap - EXIT
sudo "$dst/install/verify-origin.py"
# Deactivation only of these fixture services; no DB removal, no unrelated service change.
sudo systemctl stop kareta-api-http.service kareta-api-fpm.service
printf '%s\n' 'PASS actual hosted clean provisioning, local systemd origin, restart/reinstall, source-backed visibility, conflict refusal, unrelated legacy preserved'
