#!/bin/bash
# Isolated CI-only real DB+PHP-FPM+NGINX proof. No provider, production credentials or public listener.
set -euo pipefail
umask 077
p=$(cd "$(dirname "$0")/.." && pwd)
for bin in mariadb-install-db mariadbd mariadb nginx php python3; do command -v "$bin" >/dev/null || { echo "missing dependency: $bin" >&2;exit 1;};done
fpm='';for x in /usr/sbin/php-fpm8.4 /usr/sbin/php-fpm8.3 /usr/sbin/php-fpm8.2 /usr/sbin/php-fpm8.1;do if [ -x "$x" ];then fpm=$x;break;fi;done;[[ -n "$fpm" ]]
[[ $(id -u) -ne 0 ]] || { echo 'Run isolated fixture as ordinary CI user' >&2;exit 1; }
php -r 'exit(extension_loaded("pdo_mysql")?0:1);'
w=$(mktemp -d /tmp/kareta-integration.XXXXXX); dbpid=;fpid=;npid=;
cleanup(){ for pid in ${npid:-} ${fpid:-} ${dbpid:-};do kill "$pid" 2>/dev/null||true;wait "$pid" 2>/dev/null||true;done;rm -rf -- "$w";};trap cleanup EXIT
mkdir -p "$w/db" "$w/run" "$w/www/api" "$w/www/lib";cp "$p/api/"*.php "$w/www/api/";cp "$p/lib/Api.php" "$w/www/lib/Api.php"
# Test only two known path substitutions; exact app behavior otherwise unchanged.
sed -i -e "s@/etc/kareta-microcore/api-db.php@$w/reader.php@g" -e "s@/run/mysqld/mysqld.sock@$w/db.sock@g" "$w/www/api/db.php"
mariadb-install-db --no-defaults --datadir="$w/db" --auth-root-authentication-method=normal --skip-test-db > "$w/init.log" 2>&1
mariadbd --no-defaults --datadir="$w/db" --socket="$w/db.sock" --pid-file="$w/db.pid" --skip-networking --skip-name-resolve --innodb-buffer-pool-size=64M --log-error="$w/db.log" & dbpid=$!
admin(){ mariadb --no-defaults --protocol=socket --socket="$w/db.sock" -u root --batch --skip-column-names "$@"; }
for i in {1..60};do if admin -e 'SELECT 1' >/dev/null 2>&1;then break;fi;sleep .25;done
admin -e 'SELECT 1' >/dev/null
# Real schema + exact fixture twice; preserved previously inserted rows and hidden flags.
for i in 1 2;do cat "$p/sql/001.sql" "$p/tests/schema-fixtures.sql" "$p/tests/schema-assert.sql"|admin;done
secret=$(python3 -c 'import secrets; print(secrets.token_hex(32))');admin <<SQL
CREATE USER 'kareta_fixture_reader'@'localhost' IDENTIFIED BY '$secret';
GRANT SELECT ON kareta_microcore_api.public_service TO 'kareta_fixture_reader'@'localhost';
GRANT SELECT ON kareta_microcore_api.public_provider TO 'kareta_fixture_reader'@'localhost';
SQL
printf "<?php return ['user'=>'kareta_fixture_reader','password'=>'%s'];\n" "$secret" > "$w/reader.php"
printf '[client]\nuser=kareta_fixture_reader\npassword=%s\nsocket=%s/db.sock\nprotocol=socket\n' "$secret" "$w" > "$w/reader.cnf";unset secret
reader(){ mariadb --defaults-file="$w/reader.cnf" --batch --skip-column-names "$@"; }
[[ $(reader -e 'SELECT COUNT(*) FROM kareta_microcore_api.public_service WHERE published=1 AND active=1') == 1 ]]
if reader -e "INSERT INTO kareta_microcore_api.public_service(id,name,source_ref) VALUES('forbidden','write','fixture')" > "$w/deny.log" 2>&1;then echo 'reader can write' >&2;exit 1;fi;grep -Eq 'denied|command denied' "$w/deny.log"
http=$(python3 -c 'import socket;s=socket.socket();s.bind(("127.0.0.1",0));print(s.getsockname()[1])')
sed -e "s@/run/kareta-api@$w/run@g" -e "s@user=kareta-api@user=$(id -un)@" -e "s@group=kareta-api@group=$(id -gn)@" "$p/install/php-fpm.conf" > "$w/fpm.conf"
sed -e "s@/run/kareta-api@$w/run@g" -e "s@listen 127.0.0.1:17887@listen 127.0.0.1:$http@" -e "s@/usr/lib/kareta-microcore/api-server/install@$p/install@g" -e "s@/usr/lib/kareta-microcore/api-server/api@$w/www/api@g" "$p/install/nginx.conf" > "$w/nginx.conf"
"$fpm" -F -y "$w/fpm.conf" > "$w/fpm.log" 2>&1 & fpid=$!
nginx -c "$w/nginx.conf" -p "$w" > "$w/nginx.log" 2>&1 & npid=$!
python3 - "$http" "${1:-$p/tests/actual-http-receipt.json}" <<'PY'
import urllib.request, urllib.error, json, sys, time
url='http://127.0.0.1:'+sys.argv[1];client=urllib.request.build_opener(urllib.request.ProxyHandler({}));receipt=[]
def req(path,expected,body=None,action=None):
    r=urllib.request.Request(url+path,data=body,headers={'Content-Type':'application/json'} if body else {})
    try:resp=client.open(r,timeout=3)
    except urllib.error.HTTPError as e:resp=e
    with resp:
        assert resp.status==expected,(path,resp.status)
        assert resp.headers.get_content_type()=='application/json'
        raw=resp.read(524289);assert len(raw)<=524288;data=json.loads(raw)
        assert 'access_token' not in data and 'challenge_id' not in data
        if action:
            x=dict(action=action,url='https://s.kareta.kz/api/db.php?action='+action,method='POST' if body else 'GET',media=resp.headers['Content-Type'],redirected=False,status=resp.status,body=raw.decode())
            if body:x['payload']=json.loads(body)
            receipt.append(x)
        return data
for i in range(20):
    try:
        if req('/api/',200)['api']=='kareta-microcore':break
    except (OSError,AssertionError):time.sleep(.25)
else:raise RuntimeError('origin not ready')
s=req('/api/db.php?action=services.catalog',200,action='services.catalog');assert s['ok'] is True and len(s['data']['services'])==1;assert s['data']['services'][0]['id']=='fixture-public' and s['data']['services'][0]['active'] is True
m=req('/api/db.php?action=masters.catalog&type=all',200,action='masters.catalog&type=all');assert m['ok'] is True and [x['id'] for x in m['data']['masters']]==['fixture-m'] and [x['id'] for x in m['data']['stations']]==['fixture-s'];assert 'source_ref' not in str(s) and 'source_ref' not in str(m)
assert req('/api/db.php?action=auth.whatsapp.capabilities',200,action='auth.whatsapp.capabilities')['enabled'] is False
assert req('/api/db.php?action=auth.whatsapp.request',503,b'{"phone":"+77000000001","client_nonce":"fixture","idempotency_key":"fixture"}',action='auth.whatsapp.request')['error']=='provider_not_configured'
assert req('/api/db.php?action=auth.whatsapp.verify',503,b'{"challenge_id":"fixture","client_nonce":"fixture","code":"123456"}',action='auth.whatsapp.verify')['error']=='provider_not_configured'
assert req('/api/db.php?action=services.catalog&action=masters.catalog',400)['error']=='invalid_query'
assert req('/api/db.php?action=services.catalog&type=all',400)['error']=='invalid_query'
assert req('/api/db.php?action=auth.whatsapp.request',405)['error']=='method_not_allowed'
with open(sys.argv[2],'w') as out:json.dump(dict(isolated_fixture=True,mode='disabled',routes=receipt),out,ensure_ascii=False)
print('PASS actual isolated NGINX/FPM/PDO/MariaDB, approved-only catalog, reader deny write, repeat schema, disabled OTP; canonical URL is contract mapping, transport loopback')
PY
