from pathlib import Path
import json,hashlib,sys
d=Path(sys.argv[2]).resolve();d.mkdir(parents=True,exist_ok=True)
(d/'synthetic').mkdir(exist_ok=True);(d/'original').mkdir(exist_ok=True)
source=Path(sys.argv[1]).read_text()
old_size='static final long ARCHIVE_SIZE=524380;'
old_sha='static final String ARCHIVE_SHA="31ea322c8a24ad258db2c565878400e377fa42d99f94ca29ea3f156130ec972a";'
if source.count(old_size)!=1 or source.count(old_sha)!=1:
 raise RuntimeError('Production pin changed, strict review required')
cats=['maintenance','diagnostics','wash','detailing','engine','fuel','cooling_heating','climate','exhaust','transmission','suspension_steering','electrical','lighting','multimedia_security','brakes','tires','alignment','body_welding','paint','glass']+['test-extra-'+str(i) for i in range(1,7)]
data={'schema':1,'source':'SYNTHETIC UI TEST ONLY — not offers, not real user data','service_snapshot_date':'2026-01-01','product_snapshot_date':'2026-01-01',
 # Two category titles deliberately match known domain identity+caption;
 # all 52 service titles remain synthetic. The older test pair 01/02,
 # page-26 and global result count remain unchanged.
 'service_categories':[{'id':c,'title':{'wash':'Автомойка','detailing':'Детейлинг'}.get(c,f'ТЕСТ категория {i+1:02d}')} for i,c in enumerate(cats)],
 'services':[{'id':f'test-{i+1:02d}-{j+1}','title':f'ТЕСТ услуга {i+1:02d}-{j+1}','category':c} for i,c in enumerate(cats) for j in range(2)],
 'product_categories':[{'id':'test-product-group','title':'ТЕСТ товарная группа'}],
 'products':[{'id':'test-product','title':'ТЕСТ товар','category':'test-product-group','sku':'TEST-ONLY-NOT-A-REAL-SKU'}],
 'oem':[{'id':'test-oe','oe_number':'TEST-ONLY-NOT-A-REAL-OE','source_url':'https://example.invalid/synthetic-oe','date':'2026-01-01'}],
 'vehicles':[{'id':'test-vehicle','title':'ТЕСТ автомобиль (не реальный)','source':'synthetic QA fixture','date':'2026-01-01'}]}
raw=json.dumps(data,ensure_ascii=False,separators=(',',':'),sort_keys=True).encode()
digest=hashlib.sha256(raw).hexdigest()
(d/'seed.json').write_bytes(raw)
# Exact source copy for disposable synthetic *test build only*, never production.
# Keep all byte-size, SHA, semantic and reader verification logic intact.
fixture=source.replace(old_size,f'static final long ARCHIVE_SIZE={len(raw)};').replace(old_sha,f'static final String ARCHIVE_SHA="{digest}";')
(d/'synthetic/CatalogSeedReader.java').write_text(fixture)
(d/'original/CatalogSeedReader.java').write_text(source)
print(len(raw),digest)
