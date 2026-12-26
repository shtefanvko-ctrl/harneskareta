USE kareta_microcore_api;
CREATE TEMPORARY TABLE assertions (ok INT NOT NULL CHECK(ok=1));
INSERT INTO assertions SELECT COUNT(*)=3 FROM public_service;
INSERT INTO assertions SELECT COUNT(*)=1 FROM public_service WHERE published=1 AND active=1;
INSERT INTO assertions SELECT COUNT(*)=1 FROM public_provider WHERE published=1 AND kind='masters';
INSERT INTO assertions SELECT COUNT(*)=1 FROM public_provider WHERE published=1 AND kind='stations';
INSERT INTO assertions SELECT COUNT(*)=3 FROM public_provider;
