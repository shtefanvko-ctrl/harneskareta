#!/usr/bin/env bash
# Only disposable GitHub-hosted CI, never a user machine.
set -euo pipefail
# Ubuntu hosted images begin with an unrelated disposable MySQL installation.
# This job intentionally tests MariaDB, not migration of a customer host.
[[ ${GITHUB_ACTIONS:-} == true && ${RUNNER_ENVIRONMENT:-} == github-hosted && -n ${RUNNER_TEMP:-} && $(id -u) != 0 ]] || { echo "Hosted non-root CI only" >&2; exit 1; }
[[ ! -e /var/lib/mysql-8.0 && ! -L /var/lib/mysql-8.0 ]]
sudo apt-get update
sudo DEBIAN_FRONTEND=noninteractive apt-get install -y mariadb-server mariadb-client php-fpm php-cli php-mysql php-curl nginx
# MariaDB packaging may preserve the preinstalled image database here.
# Preserve it intact under a separate sibling name in this ephemeral VM;
# do not weaken the real DEB recovery guard or delete any directory.
if [[ -e /var/lib/mysql-8.0 || -L /var/lib/mysql-8.0 ]]; then
  [[ -d /var/lib/mysql-8.0 && ! -L /var/lib/mysql-8.0 ]]
  saved="/var/lib/mysql-8.0.kareta-ci-preserved"
  [[ ! -e "$saved" && ! -L "$saved" ]]
  original=$(sudo stat -c '%d:%i' /var/lib/mysql-8.0)
  sudo mv -T /var/lib/mysql-8.0 "$saved"
  [[ $(sudo stat -c '%d:%i' "$saved") == "$original" ]]
  echo 'PASS disposable runner image MySQL backup preserved, separate MariaDB test fixture'
fi
