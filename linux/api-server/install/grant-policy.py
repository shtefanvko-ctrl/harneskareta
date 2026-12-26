#!/usr/bin/env python3
"""Accept only exact local reader USAGE and SELECT on the two owned tables.
Input may contain password hashes; never echo it. Return names of missing allowed grants.
"""
import re,sys
account=r"(?:`kareta_api_reader`|'kareta_api_reader')@(?:`localhost`|'localhost')"
# MariaDB versions may include the native-password hash or no authentication detail in SHOW GRANTS.
usage=re.compile(r'GRANT USAGE ON \*\.\* TO '+account+r"(?: IDENTIFIED BY PASSWORD '[*][0-9A-Fa-f]{40}'| IDENTIFIED VIA mysql_native_password USING '[*][0-9A-Fa-f]{40}')?\Z")
select=re.compile(r'GRANT SELECT ON `?kareta_microcore_api`?\.`?(public_service|public_provider)`? TO '+account+r'\Z')
lines=sys.stdin.read(16385)
if len(lines)>16384:raise SystemExit('Unexpected reader grants (no alteration)')
seen=set();u=0
for line in lines.splitlines():
    if usage.fullmatch(line):u+=1;continue
    m=select.fullmatch(line)
    if not m or m[1] in seen:raise SystemExit('Unexpected reader grants (no alteration)')
    seen.add(m[1])
if u!=1:raise SystemExit('Unexpected reader account grants (no alteration)')
for name in ('public_service','public_provider'):
    if name not in seen:print(name)
