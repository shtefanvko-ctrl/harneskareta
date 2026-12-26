#!/bin/bash
set -euo pipefail
[[ ${GITHUB_ACTIONS:-} == true && ${RUNNER_ENVIRONMENT:-} == github-hosted && -n ${RUNNER_TEMP:-} && $(id -u) != 0 ]] || exit 1
p=$(cd "$(dirname "$0")/.." && pwd);client=$(command -v mysql || command -v mariadb);options=(--no-defaults)
[[ ${KARETA_CI_DB_VARIANT:-mariadb} != mysql ]] || options=(--defaults-file=/etc/kareta-microcore/mysql-admin.cnf)
admin(){ sudo "$client" "${options[@]}" --protocol=socket --socket=/run/mysqld/mysqld.sock --user=root --batch --skip-column-names "$@"; }
[[ $(admin -e "SELECT COUNT(*) FROM kareta_ci_legacy_fixture.marker WHERE value='legacy-fixture'; SELECT COUNT(*) FROM mysql.user WHERE User IN ('otp_expiry_writer_fixture','otp_expiry_maint_fixture') AND Host='localhost';") == $'1\n0' ]]
writer=$(python3 -c 'import secrets;print(secrets.token_hex(32))');maint=$(python3 -c 'import secrets;print(secrets.token_hex(32))')
admin >/dev/null 2>&1 <<SQL
CREATE USER 'otp_expiry_writer_fixture'@'localhost' IDENTIFIED BY '$writer';
GRANT SELECT,INSERT,UPDATE ON kareta_microcore_api.otp_subject_gate TO 'otp_expiry_writer_fixture'@'localhost';
GRANT SELECT,INSERT,UPDATE ON kareta_microcore_api.otp_rate_scope TO 'otp_expiry_writer_fixture'@'localhost';
GRANT SELECT,INSERT,UPDATE ON kareta_microcore_api.otp_challenge TO 'otp_expiry_writer_fixture'@'localhost';
GRANT SELECT,INSERT,UPDATE ON kareta_microcore_api.otp_provider_attempt TO 'otp_expiry_writer_fixture'@'localhost';
CREATE USER 'otp_expiry_maint_fixture'@'localhost' IDENTIFIED BY '$maint';
GRANT SELECT (id,state,expires_at), UPDATE (state,code_hash) ON kareta_microcore_api.otp_challenge TO 'otp_expiry_maint_fixture'@'localhost';
SQL
umask 077;cfg=$(mktemp "$RUNNER_TEMP/expiry-fixture.XXXXXX");trap 'rm -f -- "$cfg"' EXIT
printf '%s\n%s\n' "$writer" "$maint"|python3 -c 'import sys,json;print(json.dumps({"writer":sys.stdin.readline().strip(),"maint":sys.stdin.readline().strip()}))' > "$cfg";unset writer maint
php "$p/tests/otp-expiry-integration.php" "$cfg"
[[ $(admin -e "SELECT COUNT(*) FROM kareta_ci_legacy_fixture.marker WHERE value='legacy-fixture'; SELECT COUNT(*) FROM kareta_microcore_api.otp_ci_sessions;") == $'1\n1' ]]
echo 'PASS legacy and synthetic session retained'
