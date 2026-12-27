#!/usr/bin/python3
"""Initialize a private node and commit one immutable generation; never open a network listener."""
import contextlib,fcntl,hashlib,json,os,pathlib,re,stat,subprocess,sys,tempfile
P=pathlib.Path
ROOT=P('/var/lib/kareta-microcore');LIB=P('/usr/lib/kareta-microcore');SOURCE=P('/usr/share/kareta-microcore/catalog-source')
def require(ok,msg):
 if not ok:raise ValueError(msg)
def unique_json(p,limit):
 def unique(pairs):
  out={}
  for k,v in pairs:
   require(k not in out,'duplicate JSON field');out[k]=v
  return out
 def invalid(_):raise ValueError('invalid JSON constant')
 with p.open('rb') as f:raw=f.read(limit+1)
 require(len(raw)<=limit,'JSON metadata exceeds bound')
 try:return json.loads(raw,object_pairs_hook=unique,parse_constant=invalid)
 except (UnicodeError,RecursionError):raise ValueError('invalid JSON metadata') from None
def digest_field(value):
 return isinstance(value,str) and re.fullmatch(r'[0-9a-f]{64}',value) is not None
def sha(p):
 h=hashlib.sha256()
 with p.open('rb') as f:
  for b in iter(lambda:f.read(1<<20),b''):h.update(b)
 return h.hexdigest()
def private_dir(p):
 p.mkdir(mode=0o700,exist_ok=True);m=p.lstat();require(stat.S_ISDIR(m.st_mode) and m.st_uid==os.geteuid() and stat.S_IMODE(m.st_mode)==0o700 and p.resolve()==p,'unsafe private directory: '+str(p));return p
def secure_file(p):
 m=p.lstat();require(stat.S_ISREG(m.st_mode) and m.st_uid==os.geteuid() and m.st_nlink==1 and stat.S_IMODE(m.st_mode)==0o600,'unsafe private file: '+str(p));return p
def syncdir(p):
 d=os.open(p,os.O_RDONLY|os.O_DIRECTORY|os.O_NOFOLLOW);os.fsync(d);os.close(d)
@contextlib.contextmanager
def lock(root):
 fd=os.open(root/'operator.lock',os.O_CREAT|os.O_RDWR|os.O_NOFOLLOW,0o600)
 try:
  m=os.fstat(fd);require(stat.S_ISREG(m.st_mode) and m.st_uid==os.geteuid() and m.st_nlink==1 and stat.S_IMODE(m.st_mode)==0o600,'unsafe lock');fcntl.flock(fd,fcntl.LOCK_EX|fcntl.LOCK_NB);yield
 finally:os.close(fd)
def run(args,output=None):
 if output is None:subprocess.run([str(x) for x in args],check=True,timeout=300);return
 with output.open('xb') as f:subprocess.run([str(x) for x in args],stdout=f,check=True,timeout=300);f.flush();os.fsync(f.fileno())
def manifest(source):
 m=source/'PACKAGE-SHA256.json';require(m.is_file() and not m.is_symlink(),'missing package manifest');d=unique_json(m,65536);require(isinstance(d,dict) and len(d)==52 and len([x for x in d if x.endswith('.sqlite')])==19,'catalog file count');require(set(d)=={p.name for p in source.iterdir() if p.name!=m.name},'catalog file list mismatch')
 for n,h in d.items():
  p=source/n;require(re.fullmatch(r'[A-Za-z0-9_.-]+',n) and n not in ('.','..') and digest_field(h) and p.is_file() and not p.is_symlink() and p.stat().st_nlink==1 and sha(p)==h,'package checksum failed: '+n)
 return sha(m)
def current(root):
 p=root/'current.json'
 if not p.exists() and not p.is_symlink():return None
 d=unique_json(secure_file(p),4096);require(isinstance(d,dict) and set(d)=={'generation','source','envelope','owner'} and type(d['generation']) is int and 0<d['generation']<2**63 and all(digest_field(d[k]) for k in ('source','envelope','owner')),'invalid current state');return d
def paths(root,g):
 name=f'g-{g:019d}';return root/'generations'/name,root/'control'/name/'signed-envelope'
def committed(root,d,lib=LIB):
 snap,env=paths(root,d['generation']);require(snap.is_dir() and snap.resolve()==snap and secure_file(env).is_file() and sha(env)==d['envelope'],'committed envelope or snapshot missing')
 report=snap/'STAGING-REPORT.json';require(report.is_file() and not report.is_symlink(),'missing staging report');r=unique_json(report,262144);require(isinstance(r,dict) and type(r.get('generation')) is int and r['generation']==d['generation'] and isinstance(r.get('files'),dict) and len(r['files'])==49,'invalid staging report')
 for n,info in r['files'].items():
  require(isinstance(info,dict) and set(info)=={'size','sha256'} and type(info['size']) is int and 0<=info['size']<2**63 and digest_field(info['sha256']),'invalid staging file entry');p=snap/n;require(re.fullmatch(r'[A-Za-z0-9_.-]+',n) and n not in ('.','..') and p.is_file() and not p.is_symlink() and p.stat().st_size==info['size'] and sha(p)==info['sha256'],'committed bytes changed: '+n)
 # The JSON staging report is not signed. Recompute the *native* canonical
 # manifest with the existing node identity, and compare the deterministic
 # signed envelope byte-for-byte. Do not create a key or publish this proof.
 # The native command loads an existing identity and does not open a listener.
 observed=subprocess.check_output([str(lib/'microcore-node'),'catalog-manifest',str(root/'node'),str(snap),str(d['generation'])],timeout=120)
 require(0<len(observed)<=16384 and observed==secure_file(env).read_bytes(),'committed snapshot differs from signed envelope')
 require(observed.startswith(('owner='+d['owner']+'\n').encode('ascii')),'committed owner differs from signed envelope')
 return snap,env
def publish(root,d):
 prev=root/'current.json'
 if prev.exists() or prev.is_symlink():secure_file(prev)
 fd,name=tempfile.mkstemp(prefix='.current-',dir=root)
 try:
  with os.fdopen(fd,'w') as f:json.dump(d,f,sort_keys=True);f.write('\n');f.flush();os.fsync(f.fileno())
  os.replace(name,prev);syncdir(root)
 finally:
  if os.path.exists(name):os.unlink(name)
def prepare(root=ROOT,lib=LIB,source=SOURCE):
 os.umask(0o077);root=private_dir(root)
 with lock(root):
  state=private_dir(root/'node');gens=private_dir(root/'generations');control=private_dir(root/'control');old=current(root);finger=manifest(source);node=lib/'microcore-node';tools=lib/'catalog-tools'
  histories=[int(m.group(1)) for p in gens.iterdir() if (m:=re.fullmatch(r'g-([0-9]{19})',p.name))]
  control_history=[int(m.group(1)) for p in control.iterdir() if (m:=re.fullmatch(r'g-([0-9]{19})',p.name))]
  key=state/'device.key';require(key.exists() or not(old or histories or control_history or any(state.iterdir())),'identity missing; restore backup, never silently regenerate')
  owner=subprocess.check_output([str(node),'id',str(state)],text=True,timeout=20).strip();require(re.fullmatch('[0-9a-f]{64}',owner),'bad node identity')
  if old:
   require(old['owner']==owner,'stored node identity changed')
   try:
    snap,env=committed(root,old,lib)
    if old['source']==finger:
     # Check full semantic snapshot on reuse; no new generation for unchanged bytes.
     run([sys.executable,tools/'validate-catalog-snapshot.py',snap]);run([sys.executable,tools/'validate-catalog-reader-schema.py',snap,tools/'CatalogSchemaSpec.java']);print('Existing verified generation retained:',old['generation']);return old
   except (OSError,ValueError,subprocess.SubprocessError) as failure:
    print('Prior generation unavailable; retained without reuse, preparing a replacement:',failure,file=sys.stderr)
  g=max([0]+histories+control_history+([old['generation']] if old else []))+1;require(g<2**63,'generation exhausted')
  work=private_dir(control/f'g-{g:019d}');run([sys.executable,tools/'stage-catalog-generation.py',source,gens,g],work/'stage.json');snap,env=paths(root,g)
  run([sys.executable,tools/'prepare-catalog-snapshot.py',node,state,snap,g],work/'signed-report.json');run([sys.executable,tools/'export-catalog-envelope.py',work/'signed-report.json',env]);d={'generation':g,'source':finger,'envelope':sha(env),'owner':owner};committed(root,d,lib);publish(root,d);print('Ready generation:',g);return d
if __name__=='__main__':
 try:prepare()
 except (OSError,ValueError,subprocess.SubprocessError) as e:print('KARETA preparation refused:',e,file=sys.stderr);sys.exit(1)
