#!/usr/bin/env python3
"""Generate only synthetic 19-database source, never read real catalogs."""
import hashlib, importlib.util, json, pathlib, sqlite3, sys
sys.dont_write_bytecode=True
def load(name,path):
    spec=importlib.util.spec_from_file_location(name,path)
    mod=importlib.util.module_from_spec(spec);spec.loader.exec_module(mod);return mod
def digest(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def generate(repo,src):
    fixture=load('fixture',repo/'docs/test-prepare-catalog-snapshot.py')
    schema=load('schema',repo/'docs/validate-catalog-reader-schema.py')
    contract=repo/'android/app/CatalogSchemaSpec.java'
    fixture.fixture(src)
    dbspec,_=schema.schema(contract)
    for ident,tables in dbspec.items():
        p=src/(ident+'.sqlite')
        with sqlite3.connect(p) as db:
            for table,fields in tables.items():
                exists=db.execute("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?",(table,)).fetchone()
                if exists:
                    current={r[1] for r in db.execute('PRAGMA table_info("'+table+'")')}
                    for field in fields:
                        if field not in current:db.execute('ALTER TABLE "'+table+'" ADD COLUMN "'+field+'" TEXT')
                else:
                    db.execute('CREATE TABLE "'+table+'"('+','.join('"'+f+'" TEXT' for f in fields)+')')
                    if table not in schema.OPTIONAL_EMPTY:
                        db.execute('INSERT INTO "'+table+'" VALUES('+','.join('?' for f in fields)+')',['x']*len(fields))
        (src/(ident+'.sha256')).write_text(digest(p))
    index=src/'off-mobile-barcode-shards.json';data=json.loads(index.read_bytes())
    for shard in data['shards']:
        p=src/shard['file'];shard.update(size=p.stat().st_size,sha256=digest(p))
    index.write_text(json.dumps(data))
    for stem in ('kz-city-region-boundaries','off-mobile-barcode-shards'):
        (src/(stem+'.sha256')).write_text(digest(src/(stem+'.json')))
    (src/'NodeMotive-LICENSE.txt').write_text('Synthetic test fixture, no third-party data.')
    (src/'inventory.json').write_text('{"fixture":true}')
    (src/'SHA256SUMS.txt').write_text('Synthetic test fixture; PACKAGE-SHA256.json binds actual bytes.')
    if len(list(src.iterdir()))!=52:raise ValueError('unexpected source file count')
    (src/'PACKAGE-SHA256.json').write_text(json.dumps({p.name:digest(p) for p in sorted(src.iterdir())},sort_keys=True))
    result=fixture.pre.run(src)
    reader=schema.run(src,contract)
    if result['databases']!=19 or reader['tables']!=47:raise ValueError('wrong synthetic contract')
    print('PASS synthetic 19 databases, 47 reader tables and 52 source files')
if __name__=='__main__':
    if len(sys.argv)!=3:raise SystemExit('Usage: native-catalog-fixture.py REPO NEW_SOURCE')
    generate(pathlib.Path(sys.argv[1]).resolve(),pathlib.Path(sys.argv[2]).resolve())
