#!/bin/bash
# Read-only preflight before apt starts changing dependencies. No automatic cleanup or migration.
set -euo pipefail
[[ $# == 1 && -f "$1" && ! -L "$1" ]] || { echo 'Usage: preflight-install.sh /absolute/path/to/kareta.deb' >&2; exit 1; }
pkg=$(realpath -- "$1")
[[ $(dpkg-deb -f "$pkg" Package) == kareta-microcore ]] || { echo 'Unexpected package; abort.' >&2; exit 1; }
# The delivered server is amd64. Do not reach APT on a foreign architecture.
package_arch=$(dpkg-deb -f "$pkg" Architecture)
host_arch=$(dpkg --print-architecture)
[[ "$package_arch" == amd64 && "$host_arch" == amd64 ]] || { echo 'Require an amd64 package and host; abort.' >&2; exit 1; }
audit=$(dpkg --audit)
[[ -z "$audit" ]] || { echo 'Package manager has pending repairs; do not install KARETA.' >&2; exit 1; }
[[ ! -e /var/lib/mysql-8.0 && ! -L /var/lib/mysql-8.0 ]] || { echo 'Previous MySQL data directory detected; verify database recovery first.' >&2; exit 1; }
# Check both bytes AND inodes before APT can modify dependencies.
# Fail closed on missing/ambiguous non-numeric output; avoid Bash octal/overflow.
available() {
 local mode=$1 target=$2 n
 n=$(LC_ALL=C df "$mode" "$target" | awk 'NR==2 {print $4} END {if (NR!=2) exit 1}') || return 1
 [[ $n =~ ^[0-9]{1,15}$ ]] || return 1
 printf '%s\n' "$((10#$n))"
}
u=$(available -Pk /usr) && v=$(available -Pk /var) &&
iu=$(available -Pi /usr) && iv=$(available -Pi /var) || { echo 'Cannot confirm disk/inode availability; abort.' >&2; exit 1; }
ud=$(stat -c %d /usr) && vd=$(stat -c %d /var) || { echo 'Cannot confirm filesystem identity; abort.' >&2; exit 1; }
[[ $ud =~ ^[0-9]+$ && $vd =~ ^[0-9]+$ ]] || { echo 'Invalid filesystem identity; abort.' >&2; exit 1; }
if [[ $ud == "$vd" ]];then
 [[ $u -ge 4000000 && $v -ge 4000000 ]] || { echo 'Require at least 4 GB free before dependency installation.' >&2;exit 1; }
 [[ $iu -ge 4000 && $iv -ge 4000 ]] || { echo 'Require at least 4000 free inodes before dependency installation.' >&2;exit 1; }
else
 [[ $u -ge 2000000 && $v -ge 2000000 ]] || { echo 'Require at least 2 GB free on each /usr and /var.' >&2;exit 1; }
 [[ $iu -ge 2000 && $iv -ge 2000 ]] || { echo 'Require at least 2000 free inodes on each /usr and /var.' >&2;exit 1; }
fi
# Even a no-removal simulation can upgrade or reconfigure an installed SQL
# engine. The user may have existing unrelated databases; a clean host may
# install its first engine, but do not modify an installed one implicitly.
if ! inventory=$(LC_ALL=C dpkg-query -W -f='${binary:Package}\t${db:Status-Status}\n');then
 echo 'Cannot confirm installed database packages; abort.' >&2;exit 1
fi
if ! has_engine=$(awk -F '\t' '
 NF!=2 || $1 !~ /^[a-z0-9][a-z0-9+.-]*(:[a-z0-9-]+)?$/ || $2 !~ /^(not-installed|config-files|half-installed|unpacked|half-configured|triggers-awaited|triggers-pending|installed)$/ {bad=1}
 $2=="installed" && $1 ~ /^(mysql|mariadb)-server($|[-:])/ {found=1}
 END {if(bad || NR==0)exit 1;print found+0}
' <<< "$inventory");then
 echo 'Cannot confirm installed database packages; abort.' >&2;exit 1
fi
if ! plan=$(LC_ALL=C apt-get -s --no-remove install "$pkg" 2>&1);then
 printf '%s\n' "$plan" >&2
 echo 'APT simulation failed; do not install KARETA.' >&2
 exit 1
fi
printf '%s\n' "$plan"
! grep -Eq '^Remv |^Purg ' <<< "$plan" || { echo 'APT plans removal; abort.' >&2; exit 1; }
if [[ "$has_engine" == 1 ]] && grep -Eq '^(Inst|Conf)[[:space:]]+(mysql|mariadb)-server($|[-:[:space:]])' <<< "$plan";then
 echo 'APT plans to change an installed database engine; abort.' >&2;exit 1
fi
echo 'Preflight only. Review package plan; if correct, install with sudo apt-get --no-remove install <exact path>.'
