#!/usr/bin/env python3
"""Isolated test of the actual Linux stage commit + canonical Android schema."""
import errno, fcntl, hashlib, importlib.util, json, os, pathlib, shutil, sqlite3, subprocess, sys, tempfile
sys.dont_write_bytecode=True
here=pathlib.Path(__file__).resolve().parent
def load(name,path):
    s=importlib.util.spec_from_file_location(name,path)
    m=importlib.util.module_from_spec(s);s.loader.exec_module(m);return m
def main():
    stage=load('stage',here/'stage-catalog-generation.py')
    schema=load('schema',here/'validate-catalog-reader-schema.py')
    fixture=load('fixture',here/'test-prepare-catalog-snapshot.py')
    pre=fixture.pre
    contract=here.parent/'android/app/CatalogSchemaSpec.java'
    dbspec,_=schema.schema(contract)
    with tempfile.TemporaryDirectory(prefix='catalog-stage-fixture-') as td:
        root=pathlib.Path(td);src=root/'src';fixture.fixture(src);dest=root/'stages';dest.mkdir(mode=0o700)
        for id,tables in dbspec.items():
            p=src/(id+'.sqlite')
            with sqlite3.connect(p) as db:
                for table,fields in tables.items():
                    exists=db.execute('select 1 from sqlite_master where type="table" and name=?',(table,)).fetchone()
                    if exists:
                        current={x[1] for x in db.execute('pragma table_info("'+table+'")')}
                        for field in fields:
                            if field not in current:db.execute('alter table "'+table+'" add column "'+field+'" TEXT')
                    else:
                        db.execute('create table "'+table+'"('+','.join('"'+f+'" TEXT' for f in fields)+')')
                        if table not in schema.OPTIONAL_EMPTY:
                            db.execute('insert into "'+table+'" values('+','.join('?' for f in fields)+')',['x']*len(fields))
            (src/(id+'.sha256')).write_text(pre.digest(p))
        index=src/'off-mobile-barcode-shards.json';v=json.loads(index.read_bytes())
        for shard in v['shards']:
            p=src/shard['file'];shard['size']=p.stat().st_size;shard['sha256']=pre.digest(p)
        index.write_text(json.dumps(v))
        reader=lambda p:schema.run(p,contract)
        prior=None;successor=None
        try:
            result=stage.stage(src,dest,1,pre,reader);prior=pathlib.Path(result['snapshot'])
            assert result['databases']==19 and result['companions']==9 and result['reader_schema_tables']==47
            prior_files={p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in prior.iterdir()}
            assert prior.stat().st_mode&0o777==0o500
            assert all(p.stat().st_mode&0o777==0o400 for p in prior.iterdir())
            assert all((src/p.name).stat().st_ino != p.stat().st_ino for p in prior.iterdir() if p.name!='STAGING-REPORT.json')
            def reject(g,reason,preflight_accepts=False):
                if preflight_accepts:assert pre.run(src)['databases']==19
                try:stage.stage(src,dest,g,pre,reader)
                except (ValueError,OSError) as e:
                    assert (isinstance(e,OSError) and e.errno in (errno.EAGAIN,errno.EWOULDBLOCK)) if reason=="locked" else reason in str(e),(reason,str(e))
                else:raise AssertionError('invalid accepted')
                assert not list(dest.glob('.unpublished-*')) and list(dest.glob('g-*'))==[prior]
                assert {p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in prior.iterdir()}==prior_files
            reject(1,'strictly exceed')
            # A live WAL can contain committed rows not in the checksumed base.
            # The previous staging helper copied only the base and silently
            # discarded these rows. Refuse until the source is checkpointed.
            wal=src/'vpic-raw.sqlite';walside=src/'vpic-raw.sha256'
            primary=dbspec['vpic-raw']['vehicle_model_raw'][0]
            conn=sqlite3.connect(wal)
            try:
                assert conn.execute('PRAGMA journal_mode=WAL').fetchone()[0]=='wal'
                conn.execute('PRAGMA wal_checkpoint(TRUNCATE)')
                walside.write_text(pre.digest(wal))
                conn.execute('UPDATE vehicle_model_raw SET "'+primary+'"=?',('pending-wal',));conn.commit()
                assert (src/'vpic-raw.sqlite-wal').stat().st_size>0
                assert conn.execute('SELECT "'+primary+'" FROM vehicle_model_raw').fetchone()==('pending-wal',)
                with sqlite3.connect(wal.resolve().as_uri()+'?mode=ro&immutable=1',uri=True) as sealed:
                    assert sealed.execute('SELECT "'+primary+'" FROM vehicle_model_raw').fetchone()!=('pending-wal',)
                reject(2,'uncheckpointed SQLite sidecar')
            finally:
                conn.close()
                with sqlite3.connect(wal) as cp:cp.execute('PRAGMA journal_mode=DELETE')
                walside.write_text(pre.digest(wal))

            with (dest/'.catalog-stage.lock').open('r+b') as lock:
                fcntl.flock(lock,fcntl.LOCK_EX|fcntl.LOCK_NB)
                reject(2,'locked')
            file=src/'OSM-ATTRIBUTION.txt';ble=src/'extra-link'
            os.link(file,ble);reject(2,'independent regular file');ble.unlink()
            file.rename(ble);file.symlink_to(ble);reject(2,'independent regular file');file.unlink();ble.rename(file)
            p=src/'vpic-raw.sqlite';side=src/'vpic-raw.sha256'
            with sqlite3.connect(p) as db:
                db.execute('alter table vehicle_model_raw rename to old_vehicle')
                db.execute('create view vehicle_model_raw as select * from old_vehicle')
            side.write_text(pre.digest(p));reject(2,'not ordinary table',True)
            with sqlite3.connect(p) as db:
                db.execute('drop view vehicle_model_raw');db.execute('alter table old_vehicle rename to vehicle_model_raw');db.execute('delete from vehicle_model_raw')
            side.write_text(pre.digest(p));reject(2,'empty required table',True)
            # Restore a valid changed table, prove CLI default schema resolution
            # in the detached package layout, and preserve generation 1.
            fields=dbspec['vpic-raw']['vehicle_model_raw']
            with sqlite3.connect(p) as db:
                db.execute('insert into vehicle_model_raw('+','.join('"'+f+'"' for f in fields)+') values('+','.join('?' for _ in fields)+')',['y']*len(fields))
            side.write_text(pre.digest(p))
            package=root/'catalog-tools';package.mkdir()
            for f in ['stage-catalog-generation.py','validate-catalog-reader-schema.py','validate-catalog-snapshot.py','prepare-catalog-snapshot.py','export-catalog-envelope.py']:
                shutil.copy2(here/f,package/f)
            shutil.copy2(contract,package/'CatalogSchemaSpec.java')
            proc=subprocess.run([sys.executable,str(package/'stage-catalog-generation.py'),str(src),str(dest),'2'],check=True,capture_output=True,text=True)
            second=json.loads(proc.stdout);successor=pathlib.Path(second['snapshot'])
            assert second['generation']==2 and second['reader_schema_tables']==47
            assert {p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in prior.iterdir()}==prior_files
            assert not list(dest.glob('.unpublished-*')) and sorted(dest.glob('g-*'))==[prior,successor]
            print('PASS immutable generation: 19 DB/47 tables/9 companions; same generation, live WAL, lock, hardlink, symlink, fake view, empty required refused; packaged helper generation2 verified; prior bytes unchanged')
        finally:
            for staged in dest.glob("g-*"):staged.chmod(0o700)
            if successor is not None:successor.chmod(0o700)
            if prior is not None:prior.chmod(0o700)
if __name__=='__main__':main()
