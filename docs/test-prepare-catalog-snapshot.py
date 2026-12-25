#!/usr/bin/env python3
"""Small actual CLI fixture; never accesses production or real source datasets."""
import hashlib, importlib.util, json, pathlib, sqlite3, subprocess, sys, tempfile
here=pathlib.Path(__file__).resolve().parent
spec=importlib.util.spec_from_file_location('pre',here/'validate-catalog-snapshot.py')
pre=importlib.util.module_from_spec(spec);spec.loader.exec_module(pre)
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def fixture(root):
    root.mkdir()
    shards=[]
    for n,d in enumerate(pre.DATASETS):
        p=root/(d+'.sqlite')
        with sqlite3.connect(p) as db:
            if d.startswith('off-mobile-barcode-shard-'):
                code=str(n)
                db.execute('CREATE TABLE blocks(records INTEGER,first_code TEXT,last_code TEXT,payload BLOB)')
                db.execute('INSERT INTO blocks VALUES(1,?,?,?)',(code,code,b'abc'))
            else:db.execute('CREATE TABLE fixture(v INTEGER)')
        h=sha(p);(root/(d+'.sha256')).write_text(h)
        if d.startswith('off-mobile-barcode-shard-'):
            shards.append(dict(file=p.name,size=p.stat().st_size,sha256=h,records=1,blocks=1,first=code,last=code,payload_bytes=3))
    for name,(_,keys) in pre.METADATA.items():
        data={k:[] for k in keys}
        if name=='off-mobile-barcode-shards.json':data.update(shards=shards,total_unique_codes=3,nonempty_name_lists=3,empty_name_lists=0)
        (root/name).write_text(json.dumps(data))
    for name in pre.ATTRIBUTION:(root/name).write_text('test fixture')
    (root/'osk-overview.png').write_bytes(b'\x89PNG\r\n\x1a\nfixture')
def run(node):
    with tempfile.TemporaryDirectory() as d:
        root=pathlib.Path(d)/'snapshot';state=pathlib.Path(d)/'state';fixture(root)
        args=[sys.executable,str(here/'prepare-catalog-snapshot.py'),str(node),str(state),str(root),'1']
        no_identity=subprocess.run(args,capture_output=True);assert no_identity.returncode!=0 and not no_identity.stdout and not state.exists()
        owner=subprocess.check_output([str(node),'id',str(state)]).decode().strip()
        good=subprocess.run(args,capture_output=True);assert good.returncode==0,good.stderr
        data=json.loads(good.stdout);assert data['signed']['owner']==owner and data['snapshot']['databases']==19 and data['snapshot']['companions']==9
        # A committed row in a WAL is invisible to the immutable base reader,
        # even though the base hash agrees. Do not issue a signed receipt.
        db=root/'vpic-raw.sqlite';checksum=root/'vpic-raw.sha256'
        conn=sqlite3.connect(db)
        try:
            assert conn.execute('pragma journal_mode=WAL').fetchone()[0]=='wal'
            conn.execute('pragma wal_checkpoint(TRUNCATE)')
            checksum.write_text(sha(db));base=sha(db)
            conn.execute('insert into fixture values (42)');conn.commit()
            assert sha(db)==base and conn.execute('select * from fixture').fetchall()==[(42,)]
            wal=root/'vpic-raw.sqlite-wal';assert wal.stat().st_size>0
            b=wal.read_bytes();bad=subprocess.run(args,capture_output=True)
            assert bad.returncode!=0 and not bad.stdout and b'uncheckpointed SQLite sidecar' in bad.stderr
            assert wal.read_bytes()==b
        finally:conn.close()
        with sqlite3.connect(db) as conn:conn.execute('pragma journal_mode=DELETE')
        checksum.write_text(sha(db))
        assert subprocess.run(args,capture_output=True).returncode==0
        # During signing a new sidecar may appear after the preflight. The
        # actual native sign is used, then a test wrapper adds a marker.
        wrapper=pathlib.Path(d)/'late-sign';marker=root/'vpic-raw.sqlite-journal'
        wrapper.write_text('#!'+sys.executable+'\nimport pathlib,subprocess,sys\nr=subprocess.run(['+repr(str(node))+',*sys.argv[1:]],capture_output=True)\nif r.returncode==0:pathlib.Path('+repr(str(marker))+').write_bytes(b"late test marker")\nsys.stdout.buffer.write(r.stdout);sys.stderr.buffer.write(r.stderr);sys.exit(r.returncode)\n')
        wrapper.chmod(0o700);late=args.copy();late[2]=str(wrapper)
        bad=subprocess.run(late,capture_output=True)
        assert bad.returncode!=0 and not bad.stdout and b'uncheckpointed SQLite sidecar' in bad.stderr
        assert marker.read_bytes()==b'late test marker';marker.unlink()
        # Broken sidecar links are not absence.
        marker.symlink_to(pathlib.Path(d)/'absent')
        bad=subprocess.run(args,capture_output=True);assert bad.returncode!=0 and not bad.stdout and marker.is_symlink();marker.unlink()
        print('PASS committed WAL refused before signing, post-sign late marker refused, broken sidecar refused, source unchanged; sealed signing still works')
        (root/'off-mobile-barcode-shards.json').write_text('{}')
        bad=subprocess.run(args,capture_output=True);assert bad.returncode!=0 and not bad.stdout
        print('Operator preflight fixture: existing identity, 28 assets, malformed index refused')
if __name__=='__main__':run(pathlib.Path(sys.argv[1]).resolve())
