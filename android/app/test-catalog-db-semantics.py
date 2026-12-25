#!/usr/bin/env python3
"""Independent real SQLite SQL evidence, not Android runtime."""
import pathlib,sqlite3,re,sys
root=pathlib.Path(sys.argv[1]) if len(sys.argv)==2 else None
spec=pathlib.Path(__file__).with_name('CatalogSchemaSpec.java').read_text()
entries=re.findall(r'add\(m,"([^"]+)","([^"]+)","([^"]+)"\)',spec)
def old(c,t,cols):
 return c.execute('PRAGMA quick_check').fetchall()==[('ok',)] and set(cols.split()) <= {r[1] for r in c.execute(f'PRAGMA table_info("{t}")')}
def new(c,t,cols):
 if not old(c,t,cols):return False
 r=c.execute('SELECT type,sql FROM sqlite_master WHERE name=? COLLATE BINARY',(t,)).fetchall()
 if len(r)!=1 or r[0][0]!='table' or not r[0][1] or not r[0][1].strip().upper().startswith('CREATE TABLE '):return False
 return c.execute(f'SELECT 1 FROM "{t}" LIMIT 1').fetchone() is not None or t in ['duplicate_or_invalid','supplementary_rows']
c=sqlite3.connect(':memory:');c.execute('CREATE TABLE prices(id,price_kzt)')
assert old(c,'prices','id price_kzt') and not new(c,'prices','id price_kzt')
c.execute('INSERT INTO prices VALUES(1,5000)');assert new(c,'prices','id price_kzt')
c.execute('DROP TABLE prices');c.execute('CREATE VIEW prices AS SELECT 1 AS id, 5000 AS price_kzt')
assert old(c,'prices','id price_kzt') and not new(c,'prices','id price_kzt')
c.execute('CREATE TABLE duplicate_or_invalid(source_line,reason,raw_json)')
assert new(c,'duplicate_or_invalid','source_line reason raw_json')
print('BASELINE accepts empty primary and fake-shaped view; candidate rejects both; empty optional diagnostic evidence allowed.')
if root is not None:
 for id,t,cols in entries:
  with sqlite3.connect(f'file:{root/(id+".sqlite")}?mode=ro',uri=True) as c:
   assert new(c,t,cols),(id,t)
 print('PASS real restored snapshot:', len(set(e[0] for e in entries)), 'databases,',len(entries),'reader tables.')
else:
 print('PASS synthetic SQLite semantics only (real owner fixture optional).')
