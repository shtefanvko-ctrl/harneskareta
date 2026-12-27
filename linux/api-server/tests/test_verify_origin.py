#!/usr/bin/env python3
"""Offline rejection fixture for the exact packaged localhost readiness gate."""
import importlib.util
import contextlib
import io
import json
import pathlib
import unittest
import threading
from http.server import ThreadingHTTPServer, BaseHTTPRequestHandler
import urllib.error
import urllib.request
from email.message import Message
from unittest.mock import patch

spec = importlib.util.spec_from_file_location('origin', pathlib.Path(__file__).resolve().parents[1]/'install'/'verify-origin.py')
origin = importlib.util.module_from_spec(spec)
spec.loader.exec_module(origin)


class Response:
    def __init__(self, raw, url=origin.BASE, content_type='application/json', status=200):
        self.raw = raw
        self.url = url
        self.status = status
        self.headers = Message()
        self.headers['Content-Type'] = content_type
    def __enter__(self): return self
    def __exit__(self, *args): return False
    def geturl(self): return self.url
    def read(self, size): return self.raw[:size]


class OriginTest(unittest.TestCase):
    def test_local_bounded_accept(self):
        with patch.object(origin.open_local, 'open', return_value=Response(b'{"api":"kareta-microcore"}')) as request:
            self.assertEqual(origin.get(''), {'api':'kareta-microcore'})
            request.assert_called_once_with(origin.BASE, timeout=3)
    def test_wrong_origin_type_status_and_json(self):
        for raw,url,mime,status in [
            (b'{}','https://example.invalid/api/','application/json',200),
            (b'{}',origin.BASE+'db.php','application/json',200),
            (b'{}',origin.BASE,'text/html',200),
            (b'{}',origin.BASE,'application/json',302),
            (b'{"api":1,"api":2}',origin.BASE,'application/json',200),
            (b' '* (origin.LIMIT+1),origin.BASE,'application/json',200),
            (b'{',origin.BASE,'application/json',200),
        ]:
            with self.subTest(url=url,mime=mime,status=status), patch.object(origin.open_local,'open',return_value=Response(raw,url,mime,status)):
                with self.assertRaises((ValueError,RuntimeError)): origin.get('')
    def test_strict_framing_and_utf8(self):
        raw=b'{"api":"kareta-microcore"}'
        for header,value in [('Content-Length',str(len(raw)+10)),
                             ('Content-Length','-1'),('Content-Length','4, 4'),
                             ('Content-Length',str(origin.LIMIT+1)),
                             ('Content-Encoding','gzip'),('Transfer-Encoding','gzip'),('Content-Type','text/html')]:
            with self.subTest(header=header,value=value):
                response=Response(raw);response.headers[header]=value
                with patch.object(origin.open_local,'open',return_value=response),self.assertRaises(RuntimeError):
                    origin.get('')
        for payload in (b'{"n":NaN}',b'{"n":Infinity}',b'{"n":-Infinity}',
                        '{"api":"kareta-microcore"}'.encode('utf-16'),b'{"s":"\xff"}'):
            with self.subTest(payload=payload),patch.object(origin.open_local,'open',return_value=Response(payload)),self.assertRaises(ValueError):
                origin.get('')
        response=Response(raw);response.headers['Content-Length']=str(len(raw))
        response.headers['Content-Length']=str(len(raw))
        with patch.object(origin.open_local,'open',return_value=response),self.assertRaises(RuntimeError):
            origin.get('')
        response=Response(raw);response.headers['Content-Length']=str(len(raw));response.headers['Transfer-Encoding']='chunked'
        with patch.object(origin.open_local,'open',return_value=response),self.assertRaises(RuntimeError):
            origin.get('')
    def test_actual_truncated_valid_json(self):
        raw=b'{"api":"kareta-microcore"}'
        seen=[]
        class Handler(BaseHTTPRequestHandler):
            def log_message(self,*args): pass
            def do_GET(self):
                seen.append(self.path)
                self.send_response(200)
                self.send_header('Content-Type','application/json')
                self.send_header('Content-Length',str(len(raw)+10))
                self.end_headers()
                self.wfile.write(raw)
        with ThreadingHTTPServer(('127.0.0.1',0),Handler) as server:
            thread=threading.Thread(target=server.serve_forever,daemon=True);thread.start()
            try:
                with patch.object(origin,'BASE',f'http://127.0.0.1:{server.server_port}/api/'):
                    with self.assertRaises(RuntimeError):origin.get('')
                self.assertEqual(seen,['/api/'])
            finally:
                server.shutdown();thread.join()
    def test_actual_chunked_json(self):
        raw=b'{"api":"kareta-microcore"}'
        class Handler(BaseHTTPRequestHandler):
            protocol_version='HTTP/1.1'
            def log_message(self,*args):pass
            def do_GET(self):
                self.send_response(200)
                self.send_header('Content-Type','application/json')
                self.send_header('Transfer-Encoding','chunked')
                self.end_headers()
                self.wfile.write(('%x\r\n'%len(raw)).encode()+raw+b'\r\n0\r\n\r\n')
        with ThreadingHTTPServer(('127.0.0.1',0),Handler) as server:
            thread=threading.Thread(target=server.serve_forever,daemon=True);thread.start()
            try:
                with patch.object(origin,'BASE',f'http://127.0.0.1:{server.server_port}/api/'):
                    self.assertEqual(origin.get(''),{'api':'kareta-microcore'})
            finally:
                server.shutdown();thread.join()
    def test_no_redirect_handler(self):
        for code in (301,302,303,307,308):
            for destination in (origin.BASE+'db.php','https://example.invalid/'):
                with self.subTest(code=code,destination=destination), self.assertRaises(urllib.error.HTTPError):
                    origin.NoRedirect().redirect_request(urllib.request.Request(origin.BASE),None,code,'redirect',{},destination)
    def test_actual_local_redirect_never_follows(self):
        seen=[]
        class Handler(BaseHTTPRequestHandler):
            def log_message(self, *args): pass
            def do_GET(self):
                seen.append(self.path)
                if self.path == '/api/':
                    self.send_response(302)
                    self.send_header('Location','/wrong')
                    self.end_headers()
                else:
                    self.send_response(200)
                    self.send_header('Content-Type','application/json')
                    self.end_headers()
                    self.wfile.write(b'{"api":"kareta-microcore"}')
        with ThreadingHTTPServer(('127.0.0.1',0), Handler) as server:
            thread=threading.Thread(target=server.serve_forever,daemon=True)
            thread.start()
            try:
                with patch.object(origin,'BASE',f'http://127.0.0.1:{server.server_port}/api/'):
                    with self.assertRaises(urllib.error.HTTPError) as error:
                        origin.get('')
                    self.assertEqual(error.exception.code,302)
                self.assertEqual(seen,['/api/'])
            finally:
                server.shutdown()
                thread.join()
    def test_all_four_actual_paths_and_fail_closed(self):
        routes={
            '/api/':{'api':'kareta-microcore'},
            '/api/db.php?action=services.catalog':{'ok':True,'data':{'services':[]}},
            '/api/db.php?action=masters.catalog&type=all':{'ok':True,'data':{'masters':[],'stations':[]}},
            '/api/db.php?action=auth.whatsapp.capabilities':{'version':1,'enabled':False},
        }
        seen=[]
        bad=[None]
        class Handler(BaseHTTPRequestHandler):
            def log_message(self,*args): pass
            def do_GET(self):
                seen.append((self.command,self.path))
                if self.path not in routes:
                    self.send_response(404);self.end_headers();return
                body=routes[self.path] if bad[0]!=self.path else {}
                encoded=json.dumps(body).encode('utf-8')
                self.send_response(200)
                self.send_header('Content-Type','application/json')
                self.send_header('Content-Length',str(len(encoded)))
                self.end_headers()
                self.wfile.write(encoded)
        with ThreadingHTTPServer(('127.0.0.1',0),Handler) as server:
            thread=threading.Thread(target=server.serve_forever,daemon=True)
            thread.start()
            try:
                with patch.object(origin,'BASE',f'http://127.0.0.1:{server.server_port}/api/'):
                    origin.verify_once()
                    expected=[('GET',x) for x in routes]
                    self.assertEqual(seen,expected)
                    for path in routes:
                        bad[0]=path
                        seen.clear()
                        with self.subTest(path=path),self.assertRaises(RuntimeError):
                            origin.verify_once()
                        self.assertTrue(seen)
                        self.assertTrue(all(method=='GET' and uri in routes for method,uri in seen))
            finally:
                server.shutdown()
                thread.join()
    def test_retry_reports_success_only_after_full_probe(self):
        out=io.StringIO()
        # Transient malformed/transport failures do not count as readiness.
        with patch.object(origin,'verify_once',side_effect=[ValueError('invalid JSON'),urllib.error.URLError('offline'),None]) as probe, patch.object(origin.time,'sleep') as sleep, contextlib.redirect_stdout(out):
            origin.main()
        self.assertEqual(probe.call_count,3)
        self.assertEqual(sleep.call_count,2)
        self.assertEqual(out.getvalue().count('verified'),1)
    def test_retry_exhaustion_never_prints_success(self):
        out=io.StringIO()
        with patch.object(origin,'verify_once',side_effect=RuntimeError('bad capability')) as probe, patch.object(origin.time,'sleep') as sleep, contextlib.redirect_stdout(out):
            with self.assertRaises(SystemExit) as failure:
                origin.main()
        self.assertIn('not ready',str(failure.exception))
        self.assertEqual(probe.call_count,30)
        self.assertEqual(sleep.call_count,30)
        self.assertEqual(out.getvalue(),'')
    def test_explicit_shape(self):
        paths=['','db.php?action=services.catalog','db.php?action=masters.catalog&type=all','db.php?action=auth.whatsapp.capabilities']
        good=[{'api':'kareta-microcore'},{'ok':True,'data':{'services':[]}},{'ok':True,'data':{'masters':[],'stations':[]}},{'version':1,'enabled':False}]
        origin.verify_once(dict(zip(paths,good)).__getitem__)
        for index,wrong in [(0,{}),(1,{'ok':True,'data':{'services':{}}}),(2,{'ok':True,'data':{'masters':[]}}),(3,{'enabled':True,'version':1}),(3,{'enabled':False,'version':True}),(3,{'enabled':0,'version':1})]:
            with self.subTest(index=index,wrong=wrong):
                bad=good.copy();bad[index]=wrong
                with self.assertRaises(RuntimeError): origin.verify_once(dict(zip(paths,bad)).__getitem__)


if __name__ == '__main__': unittest.main()
