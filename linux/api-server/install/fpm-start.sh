#!/bin/sh
set -eu
# Distribution-selected PHP-FPM; don't rewrite global FPM config.
for fpm in /usr/sbin/php-fpm8.4 /usr/sbin/php-fpm8.3 /usr/sbin/php-fpm8.2 /usr/sbin/php-fpm8.1;do
 if [ -x "$fpm" ];then exec "$fpm" -F -y /usr/lib/kareta-microcore/api-server/install/php-fpm.conf;fi
done
printf '%s\n' 'Supported PHP-FPM 8.1–8.4 missing' >&2;exit 1
