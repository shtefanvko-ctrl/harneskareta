#!/bin/bash
set -euo pipefail
[[ ${GITHUB_ACTIONS:-} == true && ${RUNNER_ENVIRONMENT:-} == github-hosted && -n ${RUNNER_TEMP:-} && $(id -u) != 0 ]] || exit 1
p=$(cd "$(dirname "$0")/.." && pwd);client=$(command -v mysql || command -v mariadb);options=(--no-defaults)
[[ ${KARETA_CI_DB_VARIANT:-mariadb} != mysql ]] || options=(--defaults-file=/etc/kareta-microcore/mysql-admin.cnf)
admin(){ sudo "$client" "${options[@]}" --protocol=socket --socket=/run/mysqld/mysqld.sock --user=root --batch --skip-column-names "$@"; }
[[ $(admin -e "SELECT COUNT(*) FROM kareta_ci_legacy_fixture.marker WHERE value='legacy-fixture'; SELECT COUNT(*) FROM mysql.user WHERE User='otp_ingress_budget_fixture' AND Host='localhost';") == $'1\n0' ]]
admin < "$p/sql/006-otp-ingress-budget.sql"
[[ $(admin -e "SELECT COUNT(*),MIN(bucket_id),MAX(bucket_id),SUM(last_seen) FROM kareta_microcore_api.otp_ingress_budget;") == $'4097\t0\t4096\t0' ]]
password=$(python3 -c 'import secrets;print(secrets.token_hex(32))')
admin >/dev/null 2>&1 <<SQL
CREATE USER 'otp_ingress_budget_fixture'@'localhost' IDENTIFIED BY '$password';
GRANT SELECT,UPDATE(history_json,last_seen) ON kareta_microcore_api.otp_ingress_budget TO 'otp_ingress_budget_fixture'@'localhost';
SQL
umask 077;cfg=$(mktemp "$RUNNER_TEMP/otp-ingress-budget.XXXXXX");trap 'rm -f -- "$cfg"' EXIT
printf '%s' "$password" > "$cfg";unset password
php "$p/tests/OtpIngressBudgetTest.php"
php "$p/tests/otp-ingress-budget-integration.php" "$cfg" unbound
# Explicit operator-approved binding for disposable CI only; checker cannot set it.
binding=$(php -r 'echo hash_hmac("sha256","kareta-otp-ingress-budget-binding-v1",str_repeat("x",32));')
admin -e "UPDATE kareta_microcore_api.otp_ingress_budget SET binding_id='$binding' WHERE bucket_id=4096 AND binding_id IS NULL;"
unset binding
php "$p/tests/otp-ingress-budget-integration.php" "$cfg" bound
# Synthetic failure AFTER the global update, on the second locked row.
admin <<'SQL'
USE kareta_microcore_api;
DELIMITER //
CREATE TRIGGER otp_ingress_ci_fail_second BEFORE UPDATE ON otp_ingress_budget FOR EACH ROW
BEGIN
 IF OLD.bucket_id=3361 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='fixture second-row failure'; END IF;
END//
DELIMITER ;
SQL
php "$p/tests/otp-ingress-budget-integration.php" "$cfg" rollback
admin -e "DROP TRIGGER kareta_microcore_api.otp_ingress_ci_fail_second;"
before=$(admin -e "SELECT SHA2(history_json,256),last_seen,binding_id FROM kareta_microcore_api.otp_ingress_budget WHERE bucket_id=4096;")
admin < "$p/sql/006-otp-ingress-budget.sql"
after=$(admin -e "SELECT SHA2(history_json,256),last_seen,binding_id FROM kareta_microcore_api.otp_ingress_budget WHERE bucket_id=4096;")
[[ "$before" == "$after" && $(admin -e "SELECT COUNT(*) FROM kareta_microcore_api.otp_ingress_budget; SELECT COUNT(*) FROM kareta_ci_legacy_fixture.marker WHERE value='legacy-fixture'; SELECT COUNT(*) FROM kareta_microcore_api.otp_ci_sessions;") == $'4097\n1\n1' ]]
echo 'PASS exact fixed row count, migration replay and unrelated legacy/session preservation; no live database'
