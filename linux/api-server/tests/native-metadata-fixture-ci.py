from pathlib import Path
import copy,hashlib,importlib.util,json,os,sqlite3,sys,tempfile
base=Path(__file__).resolve().parent
repo=base.parents[2]
if len(sys.argv)!=2:raise SystemExit('usage: native-metadata-fixture-ci.py EXTRACTED_NATIVE_BUNDLE')
lib=Path(sys.argv[1]).resolve()
if not (lib/'microcore-node').is_file() or not (lib/'catalog-tools').is_dir():raise ValueError('missing extracted node or tools')
sys.dont_write_bytecode=True
def load(name,path):
 spec=importlib.util.spec_from_file_location(name,path);mod=importlib.util.module_from_spec(spec);spec.loader.exec_module(mod);return mod
m=load('prep',repo/'linux/api-server/packaging/prepare.py')
fixture=load('native_fixture',base/'native-catalog-fixture.py')
def require(ok,msg):
 if not ok:raise RuntimeError(msg)
def digest(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def rejects(f):
 try:f()
 except ValueError:return
 raise RuntimeError('malformed metadata did not fail closed')
def write(p,b):
 os.chmod(p,0o600);p.write_bytes(b)
def encoded(d):return json.dumps(d).encode()
with tempfile.TemporaryDirectory(prefix='native-metadata-') as tmp:
 t=Path(tmp);root=t/'state';source=t/'fixture';fixture.generate(repo,source)
 d=m.prepare(root,lib,source)
 require(d['generation']==1,'fresh generation');key=digest(root/'node/device.key');cur=root/'current.json';old=cur.read_bytes()
 snap,_=m.committed(root,d,lib)
 require(m.prepare(root,lib,source)==d and cur.read_bytes()==old,'repeat disturbed state')
 cases=[b'[]',b'null',encoded(dict(d,generation=True)),encoded(dict(d,owner=123)),old.rstrip()[:-1]+b',"generation":1}',b' '*4097,b'{"x":NaN}',b'\xff']
 for x in cases:
  write(cur,x);rejects(lambda:m.prepare(root,lib,source));require(cur.read_bytes()==x and digest(root/'node/device.key')==key,'malformed current changed state')
 write(cur,old);require(m.current(root)==d,'restored current mismatch')
 mp=source/'PACKAGE-SHA256.json';orig=mp.read_bytes();manifest=json.loads(orig);field=next(iter(manifest));bad=dict(manifest);bad[field]=None
 for x in (encoded(bad),orig[:-1]+b','+encoded(field)+b':'+encoded(manifest[field])+b'}',b' '*65537):
  write(mp,x);rejects(lambda:m.prepare(root,lib,source));require(cur.read_bytes()==old and digest(root/'node/device.key')==key,'malformed source changed state')
 write(mp,orig)
 report=snap/'STAGING-REPORT.json';raw=report.read_bytes();r=json.loads(raw);field=next(iter(r['files']))
 cases=[b'null',b'{}',encoded(dict(r,generation=True)),encoded(dict(r,files=[])),b' '*262145,b'{"files":NaN}',raw.rstrip()[:-1]+b',"generation":1}']
 for invalid in (None,{},dict(r['files'][field],size=True),dict(r['files'][field],sha256=12)):
  q=copy.deepcopy(r);q['files'][field]=invalid;cases.append(encoded(q))
 for x in cases:
  write(report,x);rejects(lambda:m.committed(root,d,lib));require(cur.read_bytes()==old and digest(root/'node/device.key')==key,'malformed report changed state')
 # Actual earlier bug: missing staging fields raised KeyError and prevented
 # repair; leave the fixture damaged and invoke full native recovery.
 write(report,b'{}');new=m.prepare(root,lib,source)
 require(new['generation']==2 and digest(root/'node/device.key')==key and snap.is_dir(),'recovery lost generation or identity')
 target,_=m.committed(root,new,lib);dbs=list(target.glob('*.sqlite'));require(len(dbs)==19,'wrong database count')
 for f in dbs:
  with sqlite3.connect(f.as_uri()+'?mode=ro&immutable=1',uri=True) as db:require(db.execute('pragma quick_check').fetchall()==[('ok',)],'SQLite quick_check')
 require(m.prepare(root,lib,source)==new,'new generation not retained')
 print('PASS native fresh/repeat, 8 malformed current, 3 malformed package, 11 malformed staging, actual signed replacement with 19 DBs and same key; old generation retained')
