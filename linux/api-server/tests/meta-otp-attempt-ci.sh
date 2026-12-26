#!/bin/bash
set -euo pipefail
[[ ${GITHUB_ACTIONS:-} == true && ${RUNNER_ENVIRONMENT:-} == github-hosted && -n ${RUNNER_TEMP:-} && $(id -u) != 0 ]] || exit 1
p=$(cd "$(dirname "$0")/.." && pwd);client=$(command -v mysql || command -v mariadb);options=(--no-defaults)
[[ ${KARETA_CI_DB_VARIANT:-mariadb} != mysql ]] || options=(--defaults-file=/etc/kareta-microcore/mysql-admin.cnf)
admin(){ sudo "$client" "${options[@]}" --protocol=socket --socket=/run/mysqld/mysqld.sock --user=root --batch --skip-column-names "$@"; }
[[ $(admin -e "SELECT COUNT(*) FROM kareta_ci_legacy_fixture.marker WHERE value='legacy-fixture'; SELECT COUNT(*) FROM mysql.user WHERE User='otp_provider_fixture' AND Host='localhost';") == $'1\n0' ]]
admin < "$p/sql/004-otp-provider-attempt.sql"
secret=$(python3 -c 'import secrets;print(secrets.token_hex(32))')
admin >/dev/null 2>&1 <<SQL
CREATE USER 'otp_provider_fixture'@'localhost' IDENTIFIED BY '$secret';
GRANT SELECT,INSERT,UPDATE ON kareta_microcore_api.otp_subject_gate TO 'otp_provider_fixture'@'localhost';
GRANT SELECT,INSERT,UPDATE ON kareta_microcore_api.otp_rate_scope TO 'otp_provider_fixture'@'localhost';
GRANT SELECT,INSERT,UPDATE ON kareta_microcore_api.otp_challenge TO 'otp_provider_fixture'@'localhost';
GRANT SELECT,INSERT,UPDATE ON kareta_microcore_api.otp_provider_attempt TO 'otp_provider_fixture'@'localhost';
SQL
umask 077;cfg=$(mktemp "$RUNNER_TEMP/provider-fixture.XXXXXX");trap 'rm -f -- "$cfg"' EXIT
printf '%s\n' "$secret"|python3 -c 'import sys,json;print(json.dumps({"password":sys.stdin.readline().strip()}))' > "$cfg";unset secret
php -r 'if (!extension_loaded("curl")) exit(1); echo "PASS hosted PHP curl loaded; no provider send\n";'
for test in MetaOtpTemplateContractTest MetaOtpTransportTest MetaOtpAttemptPolicyTest MetaOtpCoordinatorTest;do php "$p/tests/$test.php";done
php "$p/tests/meta-otp-attempt-integration.php" "$cfg"
admin < "$p/sql/004-otp-provider-attempt.sql"
[[ $(admin -e "SELECT COUNT(*) FROM kareta_microcore_api.otp_provider_attempt; SELECT COUNT(*) FROM kareta_ci_legacy_fixture.marker WHERE value='legacy-fixture';") == $'5\n1' ]]
echo 'PASS provider attempt migration replay and legacy preservation; no external sends'
