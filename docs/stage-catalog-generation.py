#!/usr/bin/env python3
"""Prepare one immutable reference snapshot, without signing or opening a listener."""
import argparse,ctypes,errno,fcntl,hashlib,importlib.util,json,os,pathlib,re,shutil,stat,sys,tempfile
sys.dont_write_bytecode=True
def validator(path):
    spec=importlib.util.spec_from_file_location('kareta_preflight',path)
    m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m);return m
def need(ok,msg):
    if not ok:raise ValueError(msg)
def root(path):
    p=pathlib.Path(os.path.abspath(path));s=p.lstat()
    need(p.resolve()==p and stat.S_ISDIR(s.st_mode) and not s.st_mode&0o022,'protected real directory required')
    return p
def stamp(s):
    need(stat.S_ISREG(s.st_mode) and s.st_nlink==1 and not s.st_mode&0o022,'protected independent regular file required')
    return(s.st_dev,s.st_ino,s.st_size,s.st_mtime_ns,s.st_ctime_ns,s.st_mode,s.st_nlink)
def syncdir(p):
    fd=os.open(p,os.O_RDONLY|os.O_DIRECTORY|os.O_NOFOLLOW)
    try:os.fsync(fd)
    finally:os.close(fd)
def copy_checked(source,target,before):
    fd=os.open(source,os.O_RDONLY|os.O_NOFOLLOW);h=hashlib.sha256();count=0
    with os.fdopen(fd,'rb') as src:
        need(stamp(os.fstat(src.fileno()))==before,'input changed before copy')
        with open(target,'xb') as out:
            for block in iter(lambda:src.read(1<<20),b''):
                count+=len(block);need(count<=before[2],'source grew')
                h.update(block);out.write(block)
            need(count==before[2] and stamp(os.fstat(src.fileno()))==before and stamp(source.lstat())==before,'input changed while copying')
            out.flush();os.fchmod(out.fileno(),0o400);os.fsync(out.fileno())
    return {'size':count,'sha256':h.hexdigest()}
def no_replace(src,dst):
    libc=ctypes.CDLL(None,use_errno=True)
    fn=libc.renameat2;fn.argtypes=[ctypes.c_int,ctypes.c_char_p,ctypes.c_int,ctypes.c_char_p,ctypes.c_uint];fn.restype=ctypes.c_int
    if fn(-100,os.fsencode(src),-100,os.fsencode(dst),1)!=0:
        n=ctypes.get_errno();raise OSError(n,os.strerror(n))
def require_checkpointed(source,ids):
    # A sealed distribution SQLite must not depend on a journal or WAL.
    # Copying just the main file while committed rows live in its WAL loses
    # data despite a matching main-file SHA and a successful quick_check.
    for id in ids:
        for suffix in ('-wal','-shm','-journal'):
            sidecar=source/(id+'.sqlite'+suffix)
            try:sidecar.lstat()
            except FileNotFoundError:continue
            raise ValueError('uncheckpointed SQLite sidecar: '+sidecar.name)
def stage(source,parent,generation,pre,reader_schema):
    source=root(source);parent=root(parent)
    need(source!=parent and source not in parent.parents and parent not in source.parents,'separate snapshot/source roots required')
    need(parent.stat().st_uid==os.geteuid() and not parent.stat().st_mode&0o077,'destination must be private to operator (0700)')
    need(0<generation<=2**63-1,'generation bounds')
    lock=os.open(parent/'.catalog-stage.lock',os.O_RDWR|os.O_CREAT|os.O_NOFOLLOW,0o600)
    try:
        st=os.fstat(lock);need(stat.S_ISREG(st.st_mode) and st.st_nlink==1 and st.st_uid==os.geteuid() and not st.st_mode&0o077,'invalid stage lock')
        fcntl.flock(lock,fcntl.LOCK_EX|fcntl.LOCK_NB)
        history=[int(m.group(1)) for f in parent.iterdir() if (m:=re.fullmatch(r'g-([0-9]{19})',f.name))]
        need(not history or generation>max(history),'generation must strictly exceed existing stages')
        target=parent/f'g-{generation:019d}'
        need(not target.exists() and not target.is_symlink(),'cannot replace generation')
        names=[x+'.sqlite' for x in pre.DATASETS]+[x+'.sha256' for x in pre.DATASETS]+list(pre.METADATA)+list(pre.ATTRIBUTION)+['osk-overview.png']
        names += [pathlib.Path(x).stem+'.sha256' for x in pre.METADATA if (source/(pathlib.Path(x).stem+'.sha256')).exists() or (source/(pathlib.Path(x).stem+'.sha256')).is_symlink()]
        require_checkpointed(source,pre.DATASETS)
        source_dir=source.lstat()
        before={n:stamp((source/n).lstat()) for n in names}
        required=sum(s[2] for s in before.values())
        need(shutil.disk_usage(parent).free>=required+(32<<20),'insufficient space; prior stages retained')
        temp=pathlib.Path(tempfile.mkdtemp(prefix='.unpublished-',dir=parent))
        try:
            entries={n:copy_checked(source/n,temp/n,before[n]) for n in names}
            report=pre.run(temp)
            need(report['databases']==19 and report['companions']==9,'incomplete validation')
            schema_report=reader_schema(temp)
            need(schema_report['status']=='reader_schema_compatible' and schema_report['databases']==19 and schema_report['tables']>0,'reader schema incompatible')
            require_checkpointed(source,pre.DATASETS)
            need({n:stamp((source/n).lstat()) for n in names}==before,'source changed before commit')
            check=source.lstat();need((check.st_dev,check.st_ino)==(source_dir.st_dev,source_dir.st_ino),'source directory replaced')
            with open(temp/'STAGING-REPORT.json','x',encoding='utf-8') as out:
                json.dump({'generation':generation,'state':'validated_staged_not_signed','files':entries,'preflight':report,'reader_schema':schema_report},out,ensure_ascii=False,sort_keys=True);out.write('\n');out.flush();os.fchmod(out.fileno(),0o400);os.fsync(out.fileno())
            syncdir(temp);os.chmod(temp,0o500);syncdir(temp);no_replace(temp,target);temp=None;syncdir(parent)
            return {'generation':generation,'snapshot':str(target),'state':'validated_staged_not_signed','databases':19,'companions':9,'files':len(names),'bytes':required,'off_records':report['off_records'],'reader_schema_tables':schema_report['tables'],'reader_schema_source_sha256':schema_report['schema_source_sha256']}
        finally:
            if temp is not None:
                os.chmod(temp,0o700);shutil.rmtree(temp)
    finally:os.close(lock)
def main():
    here=pathlib.Path(__file__).resolve().parent
    # The checkout consumes the canonical Android reader contract; the Linux
    # package contains that exact same source alongside these tools.
    java=here/"CatalogSchemaSpec.java"
    if not java.is_file():java=here.parent/"android/app/CatalogSchemaSpec.java"
    p=argparse.ArgumentParser();p.add_argument('source');p.add_argument('destination');p.add_argument('generation',type=int);p.add_argument('--validator',type=pathlib.Path,default=pathlib.Path(__file__).with_name('validate-catalog-snapshot.py'));p.add_argument('--schema-source',type=pathlib.Path,default=java);a=p.parse_args()
    schema_validator=validator(pathlib.Path(__file__).with_name('validate-catalog-reader-schema.py'))
    print(json.dumps(stage(a.source,a.destination,a.generation,validator(a.validator),lambda root:schema_validator.run(root,a.schema_source)),ensure_ascii=False))
if __name__=='__main__':
    try:main()
    except (OSError,ValueError,AttributeError) as e:print(str(e),file=sys.stderr);sys.exit(2)
