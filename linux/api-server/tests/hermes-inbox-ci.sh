#!/bin/bash
# Disposable hosted runners only, after the existing owned schema fixture is installed.
set -euo pipefail
[[ ${GITHUB_ACTIONS:-} == true && ${RUNNER_ENVIRONMENT:-} == github-hosted && -n ${RUNNER_TEMP:-} && $(id -u) != 0 ]] || exit 1
p=$(cd "$(dirname "$0")/.." && pwd)
client=$(command -v mysql || command -v mariadb)
options=(--no-defaults)
[[ ${KARETA_CI_DB_VARIANT:-mariadb} != mysql ]] || options=(--defaults-file=/etc/kareta-microcore/mysql-admin.cnf)
admin(){ sudo "$client" "${options[@]}" --protocol=socket --socket=/run/mysqld/mysqld.sock --user=root --batch --skip-column-names "$@"; }
# Check fixture ownership, never repurpose real accounts.
[[ $(admin -e "SELECT COUNT(*) FROM kareta_ci_legacy_fixture.marker WHERE value='legacy-fixture'; SELECT COUNT(*) FROM mysql.user WHERE User='hermes_fixture_writer' AND Host='localhost';") == $'1\n0' ]]
admin < "$p/sql/002-hermes.sql"
secret=$(python3 -c 'import secrets; print(secrets.token_hex(32))')
admin >/dev/null 2>&1 <<SQL
CREATE USER 'hermes_fixture_writer'@'localhost' IDENTIFIED BY '$secret';
GRANT SELECT, INSERT ON kareta_microcore_api.hermes_event_claim TO 'hermes_fixture_writer'@'localhost';
GRANT SELECT, INSERT ON kareta_microcore_api.hermes_inbox TO 'hermes_fixture_writer'@'localhost';
GRANT SELECT, INSERT ON kareta_microcore_api.hermes_delivery TO 'hermes_fixture_writer'@'localhost';
SQL
umask 077; config=$(mktemp "$RUNNER_TEMP/hermes-fixture.XXXXXX");trap 'rm -f -- "$config"' EXIT
printf '%s\n' "$secret" | python3 -c 'import sys,json,secrets;print(json.dumps({"password":sys.stdin.readline().strip(),"key":secrets.token_hex(32)}))' > "$config";unset secret
php "$p/tests/HermesChannelsTest.php"
php "$p/tests/hermes-inbox-integration.php" "$config" normal
# Real failure injected in isolated fixture only. Claim must be rolled back with the failed insert.
admin -e "CREATE TRIGGER kareta_microcore_api.hermes_ci_fail BEFORE INSERT ON kareta_microcore_api.hermes_inbox FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='fixture rollback';"
php "$p/tests/hermes-inbox-integration.php" "$config" rollback
admin -e 'DROP TRIGGER kareta_microcore_api.hermes_ci_fail'
# Idempotent schema replay and separate original marker preservation.
admin < "$p/sql/002-hermes.sql"
[[ $(admin -e "SELECT COUNT(*) FROM kareta_microcore_api.hermes_event_claim; SELECT COUNT(*) FROM kareta_microcore_api.hermes_inbox; SELECT COUNT(*) FROM kareta_microcore_api.hermes_delivery; SELECT COUNT(*) FROM kareta_ci_legacy_fixture.marker WHERE value='legacy-fixture';") == $'3\n2\n1\n1' ]]
echo 'PASS real Hermes storage checks; isolated fixture only, no live sends'
