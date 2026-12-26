#!/bin/bash
set -euo pipefail
[[ ${GITHUB_ACTIONS:-} == true && ${RUNNER_ENVIRONMENT:-} == github-hosted && -n ${RUNNER_TEMP:-} && $(id -u) != 0 ]] || exit 1
p=$(cd "$(dirname "$0")/.." && pwd);client=$(command -v mysql || command -v mariadb);options=(--no-defaults)
[[ ${KARETA_CI_DB_VARIANT:-mariadb} != mysql ]] || options=(--defaults-file=/etc/kareta-microcore/mysql-admin.cnf)
admin(){ sudo "$client" "${options[@]}" --protocol=socket --socket=/run/mysqld/mysqld.sock --user=root --batch --skip-column-names "$@"; }
[[ $(admin -e "SELECT COUNT(*) FROM kareta_ci_legacy_fixture.marker WHERE value='legacy-fixture'; SELECT COUNT(*) FROM mysql.user WHERE User='otp_fixture_writer' AND Host='localhost';") == $'1\n0' ]]
admin < "$p/sql/003-whatsapp-otp.sql"
admin -e 'CREATE TABLE kareta_microcore_api.otp_ci_sessions(challenge_id CHAR(48) PRIMARY KEY, subject_id CHAR(64) NOT NULL,token_digest CHAR(64) NOT NULL)'
secret=$(python3 -c 'import secrets;print(secrets.token_hex(32))')
admin >/dev/null 2>&1 <<SQL
CREATE USER 'otp_fixture_writer'@'localhost' IDENTIFIED BY '$secret';
GRANT SELECT, INSERT, UPDATE ON kareta_microcore_api.otp_subject_gate TO 'otp_fixture_writer'@'localhost';
GRANT SELECT, INSERT, UPDATE ON kareta_microcore_api.otp_rate_scope TO 'otp_fixture_writer'@'localhost';
GRANT SELECT, INSERT, UPDATE ON kareta_microcore_api.otp_challenge TO 'otp_fixture_writer'@'localhost';
GRANT SELECT, INSERT ON kareta_microcore_api.otp_ci_sessions TO 'otp_fixture_writer'@'localhost';
SQL
umask 077;cfg=$(mktemp "$RUNNER_TEMP/otp-fixture.XXXXXX");trap 'rm -f -- "$cfg"' EXIT
printf '%s\n' "$secret"|python3 -c 'import sys,json;print(json.dumps({"password":sys.stdin.readline().strip()}))' > "$cfg";unset secret
php "$p/tests/WhatsAppOtpPolicyTest.php"
php "$p/tests/whatsapp-otp-integration.php" "$cfg"
admin < "$p/sql/003-whatsapp-otp.sql"
[[ $(admin -e "SELECT COUNT(*) FROM kareta_microcore_api.otp_challenge; SELECT COUNT(*) FROM kareta_microcore_api.otp_ci_sessions; SELECT COUNT(*) FROM kareta_ci_legacy_fixture.marker WHERE value='legacy-fixture';") == $'39\n1\n1' ]]
echo 'PASS fixture replay, legacy marker, one session; no real provider or account'
