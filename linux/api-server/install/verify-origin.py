#!/usr/bin/env python3
"""Real local health gate; no provider messages, no public DNS, no mutation."""
import json
import http.client
import time
import urllib.error
import urllib.request

BASE = 'http://127.0.0.1:17887/api/'
LIMIT = 524288


class NoRedirect(urllib.request.HTTPRedirectHandler):
    """The localhost proof must never accept another origin or path."""
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        raise urllib.error.HTTPError(req.full_url, code, 'unexpected redirect', headers, fp)


open_local = urllib.request.build_opener(urllib.request.ProxyHandler({}), NoRedirect())


def distinct_members(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError('duplicate JSON member')
        result[key] = value
    return result


def reject_constant(value):
    raise ValueError('non-finite JSON constant')


def get(path):
    url = BASE + path
    with open_local.open(url, timeout=3) as response:
        if response.status != 200 or response.geturl() != url or response.headers.get_content_type() != 'application/json' or len(response.headers.get_all('Content-Type', [])) != 1:
            raise RuntimeError('invalid response')
        # Explicit framing: a valid JSON prefix must not hide a truncated or
        # ambiguous HTTP response. Chunked responses may omit Content-Length.
        lengths = response.headers.get_all('Content-Length', [])
        if len(lengths) > 1:
            raise RuntimeError('ambiguous content length')
        transfer = response.headers.get_all('Transfer-Encoding', [])
        if transfer and [x.lower() for x in transfer] != ['chunked']:
            raise RuntimeError('unexpected transfer encoding')
        declared = None
        if lengths:
            value = lengths[0]
            if not value.isascii() or not value.isdecimal() or len(value) > 10:
                raise RuntimeError('invalid content length')
            declared = int(value)
            if declared > LIMIT or transfer:
                raise RuntimeError('invalid response framing')
        encodings = response.headers.get_all('Content-Encoding', [])
        if encodings and [x.lower() for x in encodings] != ['identity']:
            raise RuntimeError('unexpected content encoding')
        raw = response.read(LIMIT + 1)
        if len(raw) > LIMIT or (declared is not None and len(raw) != declared):
            raise RuntimeError('invalid response size')
        return json.loads(raw.decode('utf-8'), object_pairs_hook=distinct_members,
                          parse_constant=reject_constant)


def require(condition):
    # Explicit checks also run when the installer inherits PYTHONOPTIMIZE.
    if not condition:
        raise RuntimeError('unexpected capability or catalog shape')


def verify_once(fetch=get):
    root = fetch('')
    require(isinstance(root, dict) and root.get('api') == 'kareta-microcore')
    services = fetch('db.php?action=services.catalog')
    masters = fetch('db.php?action=masters.catalog&type=all')
    capability = fetch('db.php?action=auth.whatsapp.capabilities')
    require(isinstance(services, dict) and services.get('ok') is True
            and isinstance(services.get('data'), dict)
            and isinstance(services['data'].get('services'), list))
    require(isinstance(masters, dict) and masters.get('ok') is True
            and isinstance(masters.get('data'), dict)
            and isinstance(masters['data'].get('masters'), list)
            and isinstance(masters['data'].get('stations'), list))
    require(isinstance(capability, dict) and type(capability.get('version')) is int
            and capability['version'] == 1 and capability.get('enabled') is False)


def main():
    last = 'not started'
    for _ in range(30):
        try:
            verify_once()
            print('KARETA API: real localhost catalog + disabled WhatsApp capability verified')
            return
        except (OSError, ValueError, KeyError, AssertionError, RuntimeError, http.client.HTTPException) as exc:
            last = type(exc).__name__ + (f' HTTP {exc.code}' if isinstance(exc, urllib.error.HTTPError) else '')
            time.sleep(1)
    raise SystemExit('KARETA API: localhost integration verification failed; not ready: ' + last)


if __name__ == '__main__':
    main()
