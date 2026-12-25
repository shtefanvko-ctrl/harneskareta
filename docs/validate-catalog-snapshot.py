#!/usr/bin/env python3
"""Read-only preflight for the fixed reference catalog snapshot, not an authorization or signature."""
import argparse, hashlib, json, pathlib, sqlite3, zipfile
DATASETS=(
'archive-extras','archive-reference-prices','epa-vehicle-mobile','global-products-mobile',
'historical-fuel-guide-mobile','kz-food-products-mobile','national-classifiers','national-geo',
'national-prices','nhtsa-recall-mobile','nhtsa-tsb-packed','obdex-mobile',
'off-mobile-barcode-shard-01','off-mobile-barcode-shard-02','off-mobile-barcode-shard-03',
'onet-mobile','open-observed-prices','open-repair-mobile','vpic-raw')
METADATA={
'kareta-offline-seed.json':(8<<20,('schema','source','services','products','oem','vehicles')),
'kz-city-region-boundaries.json':(16<<20,('source','cities','regions')),
'off-mobile-barcode-shards.json':(1<<20,('source','license','source_url','total_unique_codes','nonempty_name_lists','empty_name_lists','shards')),
'osk-open-places.json':(8<<20,('meta','places'))}
ATTRIBUTION=('OBDEX-ATTRIBUTION.txt','OBDEX-LICENSE-DATA.txt','OFF-ATTRIBUTION.txt','OSM-ATTRIBUTION.txt')
def require(condition,message):
    if not condition: raise ValueError(message)
def digest(p):
    h=hashlib.sha256()
    with p.open('rb') as f:
        for block in iter(lambda:f.read(1<<20),b''):h.update(block)
    return h.hexdigest()
def file(root,name,limit):
    p=root/name
    require(p.is_file() and not p.is_symlink(),f'{name}: missing or symlink')
    require(0<p.stat().st_size<=limit,f'{name}: invalid size')
    return p
def require_checkpointed(root):
    # The immutable SQLite URI deliberately ignores WAL. No signed distribution
    # may depend on journal state or a broken/symlink sidecar.
    for id in DATASETS:
        for suffix in ('-wal','-shm','-journal'):
            sidecar=root/(id+'.sqlite'+suffix)
            try:sidecar.lstat()
            except FileNotFoundError:continue
            raise ValueError('uncheckpointed SQLite sidecar: '+sidecar.name)
def run(root,archive=None):
    require_checkpointed(root)
    info={};shards=[]
    for id in DATASETS:
        p=file(root,id+'.sqlite',512<<20)
        h=digest(p)
        sc=file(root,id+'.sha256',128).read_text().strip()
        require(h==sc,id+': SHA256 sidecar mismatch')
        with sqlite3.connect(p.resolve().as_uri()+'?mode=ro&immutable=1',uri=True) as db:
            require(db.execute('PRAGMA quick_check').fetchall()==[('ok',)],id+': SQLite quick_check')
            info[id]={'name':p.name,'size':p.stat().st_size,'sha256':h}
            if id.startswith('off-mobile-barcode-shard-'):
                b,n,lo,hi,payload=db.execute('SELECT count(*),sum(records),min(first_code),max(last_code),sum(length(payload)) FROM blocks').fetchone()
                require(b>0 and n>0 and lo and hi,id+': invalid blocks')
                shards.append(dict(file=p.name,size=p.stat().st_size,sha256=h,records=n,blocks=b,first=lo,last=hi,payload_bytes=payload))
    metadata={}
    for name,(limit,keys) in METADATA.items():
        p=file(root,name,limit); v=json.loads(p.read_bytes())
        require(isinstance(v,dict) and all(k in v for k in keys),name+': missing keys')
        metadata[name]=v
        if (root/(p.stem+'.sha256')).exists():
            require(digest(p)==file(root,p.stem+'.sha256',128).read_text().strip(),name+': SHA mismatch')
    m=metadata['off-mobile-barcode-shards.json']
    require(len(m['shards'])==len(shards) and m['shards']==shards,'OFF shard index differs from actual DBs')
    require(all(a['last']<b['first'] for a,b in zip(shards,shards[1:])),'OFF ranges overlap')
    require(sum(a['records'] for a in shards)==m['total_unique_codes']==m['nonempty_name_lists']+m['empty_name_lists'],'OFF count mismatch')
    for name in ATTRIBUTION:
        require(file(root,name,64<<10).read_text().strip(),name+': empty attribution')
    if archive: # Read-only existing full signed APK fixture; serving directory needs actual map file.
        with zipfile.ZipFile(archive) as z:
            image=z.read('assets/osk-overview.png')
    else:image=file(root,'osk-overview.png',1<<20).read_bytes()
    require(image.startswith(b'\x89PNG\r\n\x1a\n') and len(image)<=1<<20,'map PNG invalid')
    require_checkpointed(root)
    return {'databases':len(info),'companions':len(METADATA)+len(ATTRIBUTION)+1,'off_records':m['total_unique_codes'],'sqlite_bytes':sum(x['size'] for x in info.values()),'off_shards':shards,'map_from_existing_apk_fixture':archive is not None}
if __name__=='__main__':
    ap=argparse.ArgumentParser();ap.add_argument('root',type=pathlib.Path);ap.add_argument('--fixture-apk',type=pathlib.Path)
    a=ap.parse_args(); print(json.dumps(run(a.root,a.fixture_apk),ensure_ascii=False,indent=2))
