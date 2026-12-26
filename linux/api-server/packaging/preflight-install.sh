#!/bin/bash
# Read-only preflight before apt starts changing dependencies. No automatic cleanup or migration.
set -euo pipefail
[[ $# == 1 && -f "$1" && ! -L "$1" ]] || { echo 'Usage: preflight-install.sh /absolute/path/to/kareta.deb' >&2; exit 1; }
pkg=$(realpath -- "$1")
[[ $(dpkg-deb -f "$pkg" Package) == kareta-microcore ]] || exit 1
audit=$(dpkg --audit)
[[ -z "$audit" ]] || { echo 'Package manager has pending repairs; do not install KARETA.' >&2; exit 1; }
[[ ! -e /var/lib/mysql-8.0 && ! -L /var/lib/mysql-8.0 ]] || { echo 'Previous MySQL data directory detected; verify database recovery first.' >&2; exit 1; }
u=$(df -Pk /usr|awk 'NR==2 {print $4}');v=$(df -Pk /var|awk 'NR==2 {print $4}')
if [[ $(stat -c %d /usr) == "$(stat -c %d /var)" ]];then
 [[ $u -ge 4000000 ]] || { echo 'Require at least 4 GB free before dependency installation.' >&2;exit 1; }
else
 [[ $u -ge 2000000 && $v -ge 2000000 ]] || { echo 'Require at least 2 GB free on each /usr and /var.' >&2;exit 1; }
fi
plan=$(LC_ALL=C apt-get -s --no-remove install "$pkg")
printf '%s\n' "$plan"
! grep -Eq '^Remv |^Purg ' <<< "$plan" || { echo 'APT plans removal; abort.' >&2; exit 1; }
echo 'Preflight only. Review package plan; if correct, install with sudo apt-get --no-remove install <exact path>.'
