#!/bin/bash
set -euo pipefail
[[ ${GITHUB_ACTIONS:-} == true && ${RUNNER_ENVIRONMENT:-} == github-hosted && -n ${RUNNER_TEMP:-} && $(id -u) != 0 ]] || exit 1
p=$(cd "$(dirname "$0")/.." && pwd);client=$(command -v mysql || command -v mariadb);options=(--no-defaults)
[[ ${KARETA_CI_DB_VARIANT:-mariadb} != mysql ]] || options=(--defaults-file=/etc/kareta-microcore/mysql-admin.cnf)
admin(){ sudo "$client" "${options[@]}" --protocol=socket --socket=/run/mysqld/mysqld.sock --user=root --batch --skip-column-names "$@"; }
[[ $(admin -e "SELECT COUNT(*) FROM kareta_ci_legacy_fixture.marker WHERE value='legacy-fixture'; SELECT COUNT(*) FROM mysql.user WHERE User IN ('otp_device_checker_fixture','otp_device_registry_fixture') AND Host='localhost';") == $'1\n0' ]]
admin < "$p/sql/005-otp-device-proof.sql"
checker=$(python3 -c 'import secrets;print(secrets.token_hex(32))');registry=$(python3 -c 'import secrets;print(secrets.token_hex(32))')
admin >/dev/null 2>&1 <<SQL
CREATE USER 'otp_device_checker_fixture'@'localhost' IDENTIFIED BY '$checker';
GRANT SELECT ON kareta_microcore_api.otp_device_authority TO 'otp_device_checker_fixture'@'localhost';
GRANT SELECT,INSERT,UPDATE ON kareta_microcore_api.otp_device_proof_window TO 'otp_device_checker_fixture'@'localhost';
CREATE USER 'otp_device_registry_fixture'@'localhost' IDENTIFIED BY '$registry';
GRANT SELECT,INSERT,UPDATE ON kareta_microcore_api.otp_device_authority TO 'otp_device_registry_fixture'@'localhost';
SQL
umask 077;cfg=$(mktemp "$RUNNER_TEMP/device-proof-fixture.XXXXXX");trap 'rm -f -- "$cfg"' EXIT
printf '%s\n%s\n' "$checker" "$registry"|python3 -c 'import sys,json;print(json.dumps({"checker":sys.stdin.readline().strip(),"registry":sys.stdin.readline().strip()}))' > "$cfg";unset checker registry
php "$p/tests/OtpDeviceProofTest.php"
php "$p/tests/otp-device-proof-integration.php" "$cfg"
admin < "$p/sql/005-otp-device-proof.sql"
[[ $(admin -e "SELECT COUNT(*) FROM kareta_microcore_api.otp_device_authority; SELECT COUNT(*) FROM kareta_microcore_api.otp_device_proof_window; SELECT COUNT(*) FROM kareta_ci_legacy_fixture.marker WHERE value='legacy-fixture'; SELECT COUNT(*) FROM kareta_microcore_api.otp_ci_sessions;") == $'4\n3\n1\n1' ]]
echo 'PASS registry/window replay and legacy/synthetic session retained; no live database'
