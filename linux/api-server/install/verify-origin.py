#!/usr/bin/env python3
"""Real local health gate; no provider messages, no public DNS, no mutation."""
import json, time, urllib.request, urllib.error
base='http://127.0.0.1:17887/api/'
open_local=urllib.request.build_opener(urllib.request.ProxyHandler({}))
def get(path):
    with open_local.open(base+path,timeout=3) as r:
        if r.status!=200 or r.headers.get_content_type()!='application/json':raise RuntimeError('invalid response')
        raw=r.read(524289)
        if len(raw)>524288:raise RuntimeError('too large')
        return json.loads(raw)
last="not started"
for i in range(30):
    try:
        assert get('')['api']=='kareta-microcore'
        s=get('db.php?action=services.catalog');m=get('db.php?action=masters.catalog&type=all');c=get('db.php?action=auth.whatsapp.capabilities')
        assert s['ok'] is True and isinstance(s['data']['services'],list)
        assert m['ok'] is True and isinstance(m['data']['masters'],list) and isinstance(m['data']['stations'],list)
        assert c['version']==1 and c['enabled'] is False
        print('KARETA API: real localhost catalog + disabled WhatsApp capability verified')
        break
    except (OSError, ValueError, KeyError, AssertionError, RuntimeError) as exc:
        last=type(exc).__name__ + (f" HTTP {exc.code}" if isinstance(exc,urllib.error.HTTPError) else "")
        time.sleep(1)
else:raise SystemExit('KARETA API: localhost integration verification failed; not ready: '+last)
