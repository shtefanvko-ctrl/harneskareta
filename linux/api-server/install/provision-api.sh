#!/bin/bash
# Only call on the authorized Linux host via package lifecycle. Dedicated names, no legacy DB/vhost changes.
set -euo pipefail
umask 077
[[ $(id -u) == 0 ]] || { echo 'KARETA API: root required' >&2; exit 1; }
base=/usr/lib/kareta-microcore/api-server
conf=/etc/kareta-microcore
state=/var/lib/kareta-api-install
[[ -f "$base/sql/001.sql" && ! -L "$base/sql/001.sql" ]] || exit 1
for p in "$conf" "$state" "$conf/api-db.php";do [[ ! -L "$p" ]] || { echo 'KARETA API: symlink rejected' >&2;exit 1;};done
if [[ -e "$state" ]];then [[ -d "$state" && $(stat -c '%u:%a' "$state") == 0:700 ]] || { echo 'KARETA API: unexpected installer state ownership' >&2;exit 1;};else install -d -m 0700 -o root -g root "$state";fi
exec 9>"$state/install.lock";flock -n 9 || { echo 'KARETA API: installer busy' >&2;exit 1;}
# Database is accessed by local privileged Unix socket only, not a remote or hard-coded password.
client=$(command -v mysql || command -v mariadb) || { echo "KARETA API: existing SQL client unavailable" >&2; exit 1; }
admin_options=(--no-defaults)
admin_file="$conf/mysql-admin.cnf"
if [[ -e "$admin_file" || -L "$admin_file" ]];then
 [[ -f "$admin_file" && ! -L "$admin_file" && $(stat -c '%u:%a' "$admin_file") == 0:600 ]] || { echo "KARETA API: administrator option file must be root-owned mode 0600" >&2;exit 1; }
 admin_options=(--defaults-file="$admin_file")
fi
mysql(){ "$client" "${admin_options[@]}" --protocol=socket --socket=/run/mysqld/mysqld.sock --user=root --batch --skip-column-names "$@"; }
mysql -e 'SELECT 1' >/dev/null 2>&1 || { echo 'KARETA API: existing database administrator authentication unavailable; no passwords changed.' >&2;exit 1; }
check_exists(){ mysql -e "SELECT COUNT(*) FROM information_schema.SCHEMATA WHERE SCHEMA_NAME='kareta_microcore_api'; SELECT COUNT(*) FROM mysql.user WHERE User='kareta_api_reader' AND Host='localhost';"; }
fail(){ printf '%s\n' "KARETA API: $*" >&2;exit 1; }
secret_file="$state/owner.secret"
if [[ ! -e "$secret_file" ]];then
 [[ $(check_exists) == $'0\n0' ]] || fail 'database/user already exists without ownership receipt; no changes made'
 ! getent passwd kareta-api >/dev/null || fail 'service user already exists without ownership receipt'
 ! getent group kareta-api >/dev/null || fail 'service group already exists without ownership receipt'
 [[ ! -e "$conf/api-db.php" ]] || fail 'existing API config without ownership receipt'
 tmp=$(mktemp "$state/secret.XXXXXX");python3 -c 'import secrets; print(secrets.token_hex(32))' > "$tmp"; chmod 0600 "$tmp"; sync -f "$tmp"; mv -T "$tmp" "$secret_file";sync -f "$state"
fi
[[ -f "$secret_file" && ! -L "$secret_file" && $(stat -c '%u:%a' "$secret_file") == 0:600 ]] || fail 'invalid ownership file'
secret=$(cat "$secret_file");[[ $secret =~ ^[0-9a-f]{64}$ ]]||fail 'invalid ownership receipt'
# Validate any prior config before touching the database or account.
if [[ -e "$conf/api-db.php" ]];then
 [[ -f "$conf/api-db.php" && ! -L "$conf/api-db.php" && $(stat -c '%u:%G:%a' "$conf/api-db.php") == 0:kareta-api:640 ]]||fail 'bad API config permissions'
 cmp -s "$conf/api-db.php" <(printf "<?php\nreturn ['user'=>'kareta_api_reader','password'=>'%s'];\n" "$secret")||fail 'API configuration changed; no overwrite'
fi
owner_hash=$(printf '%s' "$secret"|sha256sum|cut -d ' ' -f1)
mapfile -t exists < <(check_exists);[[ ${#exists[@]} == 2 ]]||fail 'cannot inspect database'
if [[ ${exists[0]} == 0 ]];then
 [[ ${exists[1]} == 0 ]]||fail 'reader exists without owned schema'
 mysql <<SQL
CREATE DATABASE kareta_microcore_api CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE TABLE kareta_microcore_api.install_owner (id INT PRIMARY KEY, owner_hash CHAR(64) NOT NULL, schema_version INT NOT NULL);
INSERT INTO kareta_microcore_api.install_owner VALUES (1,'$owner_hash',1);
SQL
fi
# A partial/unknown schema that has no matching receipt is deliberately not repaired destructively.
actual=$(mysql -e 'SELECT CONCAT(owner_hash,":",schema_version) FROM kareta_microcore_api.install_owner WHERE id=1' 2>/dev/null) || fail 'schema ownership cannot be verified'
[[ "$actual" == "$owner_hash:1" ]]||fail 'schema belongs to another installation or version'
mysql < "$base/sql/001.sql"
if [[ ${exists[1]} == 0 ]];then
 # Do not expose SQL text/credentials on error. An interrupted create can be safely resumed.
 if ! mysql > /dev/null 2>&1 <<SQL
CREATE USER 'kareta_api_reader'@'localhost' IDENTIFIED BY '$secret';
SQL
 then fail 'cannot create dedicated reader';fi
fi
# Prove the existing reader actually authenticates with the stored random secret. Never reset passwords.
reader_cnf=$(mktemp "$state/reader.XXXXXX");trap 'rm -f -- "$reader_cnf"' EXIT
printf '[client]\nuser=kareta_api_reader\npassword=%s\nprotocol=socket\nsocket=/run/mysqld/mysqld.sock\n' "$secret" > "$reader_cnf"
reader(){ "$client" --defaults-file="$reader_cnf" --batch --skip-column-names "$@"; }
[[ $(reader -e 'SELECT CURRENT_USER()' 2>/dev/null) == kareta_api_reader@localhost ]]||fail 'reader credential does not match owned installation'
# Reject every unrelated grant before repairing a missing allowed grant after interruption.
grants=$(mysql -e "SHOW GRANTS FOR 'kareta_api_reader'@'localhost'");
missing=$(printf '%s\n' "$grants"|python3 "$base/install/grant-policy.py")||fail 'unexpected reader privileges (not modified)'
if [[ -n "$missing" ]];then
 while IFS= read -r tab;do
  [[ "$tab" == public_service || "$tab" == public_provider ]]||fail 'invalid grant policy result'
  mysql -e "GRANT SELECT ON kareta_microcore_api.$tab TO 'kareta_api_reader'@'localhost'"
 done <<< "$missing"
fi
remaining=$(mysql -e "SHOW GRANTS FOR 'kareta_api_reader'@'localhost'" | python3 "$base/install/grant-policy.py")||fail 'cannot recheck reader privileges'
[[ -z "$remaining" ]]||fail 'incomplete reader privileges'
reader -e 'SELECT COUNT(*) FROM kareta_microcore_api.public_service; SELECT COUNT(*) FROM kareta_microcore_api.public_provider' >/dev/null || fail 'owned reader cannot query its tables'
rm -f -- "$reader_cnf";trap - EXIT
if ! getent passwd kareta-api >/dev/null;then adduser --system --group --no-create-home --home /nonexistent --shell /usr/sbin/nologin kareta-api >/dev/null;fi
[[ $(getent passwd kareta-api|cut -d: -f7) == /usr/sbin/nologin && $(getent passwd kareta-api|cut -d: -f6) == /nonexistent && $(id -gn kareta-api) == kareta-api && $(id -u kareta-api) -gt 0 && $(id -u kareta-api) -lt 1000 ]]||fail 'unexpected API service user'
# Config is outside public docroot; existing config is accepted only if exact owned content matches.
[[ ! -L "$conf" && ! -L "$conf/api-db.php" ]]||fail 'config symlink'
[[ -d "$conf" ]]||install -d -m 0755 -o root -g root "$conf"
[[ $(stat -c '%u' "$conf") == 0 ]]||fail 'config directory not root-owned'
tmp=$(mktemp "$conf/.api-db.XXXXXX");trap 'rm -f -- "$tmp"' EXIT
printf "<?php\nreturn ['user'=>'kareta_api_reader','password'=>'%s'];\n" "$secret" > "$tmp"
chown root:kareta-api "$tmp";chmod 0640 "$tmp"
if [[ -e "$conf/api-db.php" ]];then cmp -s "$tmp" "$conf/api-db.php"||fail 'API configuration changed; no overwrite';[[ $(stat -c '%u:%G:%a' "$conf/api-db.php") == 0:kareta-api:640 ]]||fail 'bad API config permissions';else sync -f "$tmp";mv -T "$tmp" "$conf/api-db.php";sync -f "$conf";fi
unset secret grants
printf '%s\n' 'KARETA API: owned schema and local read-only account prepared; external TLS/tunnel and WhatsApp remain separately gated.'
