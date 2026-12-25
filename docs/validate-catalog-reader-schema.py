#!/usr/bin/env python3
"""Linux read-only schema compatibility audit matching Android CatalogSchemaSpec.
Pass does not authorize signing, designate an owner, or prove Android queries execute.
"""
import argparse,hashlib,json,pathlib,re,sqlite3,stat,sys
OPTIONAL_EMPTY={'duplicate_or_invalid','supplementary_rows'}
def need(ok,msg):
    if not ok:raise ValueError(msg)
def schema(source):
    raw=pathlib.Path(source).read_bytes()
    text=raw.decode('utf-8')
    entries=re.findall(r'^[ \t]*add\(m,"([a-z0-9-]+)","([a-z0-9_]+)","([a-z0-9_ ]+)"\);[ \t]*$',text,re.M)
    need(len(entries)==len(re.findall(r'\badd\(m,',text)) and len(entries)==47,'unsupported schema declaration; inspect source')
    db={}
    for id,table,fields in entries:
        g=db.setdefault(id,{})
        cols=fields.split();need(table not in g and len(cols)==len(set(cols)) and cols,'duplicate/invalid schema')
        g[table]=cols
    need(len(db)==19,'19 database schema entries required')
    need(all(x in text for x in ['table.equals("duplicate_or_invalid")','table.equals("supplementary_rows")']),'optional empty contract changed')
    return db,hashlib.sha256(raw).hexdigest()
def checked(path):
    p=pathlib.Path(path);s=p.lstat();need(stat.S_ISREG(s.st_mode) and s.st_nlink==1 and not s.st_mode&0o022,'protected independent database required')
    need(p.resolve()==p.absolute(),'symbolic path refused')
    return(s.st_dev,s.st_ino,s.st_size,s.st_mtime_ns,s.st_ctime_ns,s.st_mode,s.st_nlink)
def verify_db(path,requirements):
    before=checked(path); counts={}
    uri=path.resolve().as_uri()+'?mode=ro&immutable=1'
    with sqlite3.connect(uri,uri=True) as db:
        db.execute('PRAGMA query_only=ON')
        db.execute('PRAGMA trusted_schema=OFF')
        need(db.execute('PRAGMA quick_check').fetchall()==[('ok',)],str(path.name)+': SQLite integrity')
        for table,expected in requirements.items():
            actual=db.execute('SELECT type,sql FROM sqlite_master WHERE name=? COLLATE BINARY',(table,)).fetchall()
            need(len(actual)==1 and actual[0][0]=='table' and actual[0][1] and actual[0][1].strip().upper().startswith('CREATE TABLE '),f'{path.name}.{table}: not ordinary table')
            cols={x[1] for x in db.execute('PRAGMA table_info("'+table+'")')}
            need(set(expected)<=cols,f'{path.name}.{table}: missing required columns '+','.join(sorted(set(expected)-cols)))
            row=db.execute('SELECT 1 FROM "'+table+'" LIMIT 1').fetchone()
            need(row is not None or table in OPTIONAL_EMPTY,f'{path.name}.{table}: empty required table')
            counts[table]='present' if row is not None else 'optional_empty'
    need(checked(path)==before,f'{path.name}: changed during audit')
    return counts
def run(root,source):
    root=pathlib.Path(root).absolute()
    need(root.resolve()==root and root.is_dir(),'real source directory required')
    db,sha=schema(source);out={}
    for id,required in db.items():out[id]=verify_db(root/(id+'.sqlite'),required)
    return {'status':'reader_schema_compatible','schema_source_sha256':sha,'databases':len(out),'tables':sum(map(len,out.values())),'details':out}
def main():
    p=argparse.ArgumentParser();p.add_argument('snapshot');p.add_argument('schema_source');a=p.parse_args()
    print(json.dumps(run(a.snapshot,a.schema_source),ensure_ascii=False,sort_keys=True))
if __name__=='__main__':
    try:main()
    except (ValueError,OSError,sqlite3.Error) as e:print(str(e),file=sys.stderr);sys.exit(2)
