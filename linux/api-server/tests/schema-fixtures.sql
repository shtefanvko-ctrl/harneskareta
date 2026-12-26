USE kareta_microcore_api;
INSERT IGNORE INTO public_service(id,name,short_desc,active,published,source_ref) VALUES ('fixture-public','Проверка','Лаборатория',1,1,'fixture'),('fixture-hidden','Скрытая','Лаборатория',1,0,'fixture'),('fixture-inactive','Отключена','Лаборатория',0,1,'fixture');
INSERT IGNORE INTO public_provider(id,kind,name,spec,city,published,source_ref) VALUES ('fixture-m','masters','Тест','Ремонт','Город',1,'fixture'),('fixture-s','stations','Тест','Ремонт','Город',1,'fixture'),('fixture-hidden','masters','Скрыт','Ремонт','Город',0,'fixture');
