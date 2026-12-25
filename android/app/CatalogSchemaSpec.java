package org.microcore.genesis.lab;
import java.util.*;
/** Version 1 required reader schema; permits additional columns, rejects missing expected tables/fields. */
final class CatalogSchemaSpec {
 static final Map<String,Map<String,Set<String>>> DB;
 static {
  Map<String,Map<String,Set<String>>> m=new LinkedHashMap<>();
  add(m,"archive-extras","codes","source_id code name_ru name_kz name_en version source_url is_leaf search_text");
  add(m,"archive-reference-prices","prices","id item price_kzt city period unit_note publication_date footnote source_url search_text");
  add(m,"epa-vehicle-mobile","dimension","id value");
  add(m,"epa-vehicle-mobile","configs","id model_year make model testgroup displacement_l drive transmission gears fuel hybrid vehicle_class tests_count search_text");
  add(m,"epa-vehicle-mobile","certificates","id model_year manufacturer division carline engine_family certificate exhaust_standard evap_standard search_text");
  add(m,"epa-vehicle-mobile","tests","row_no config_id procedure fuel region emission result cert_level standard");
  add(m,"global-products-mobile","products","code name brand quantity category search_text");
  add(m,"historical-fuel-guide-mobile","sources","file title url bytes sha256 checked_date");
  add(m,"historical-fuel-guide-mobile","vehicles","id model_year market make model displacement displacement_unit cylinders transmission drive fuel_code city_rating highway_rating combined_rating source_class source_file source_member source_line source_row_sha256 raw_record");
  add(m,"historical-fuel-guide-mobile","supplementary_rows","source_file source_member source_line kind raw_record");
  add(m,"historical-fuel-guide-mobile","metadata","key value");
  add(m,"historical-fuel-guide-mobile","search_index","id search_text");
  add(m,"kz-food-products-mobile","products","code name brand quantity category search_text");
  add(m,"national-classifiers","codes","source_id code name_ru name_kz name_en version source_url is_leaf search_text");
  add(m,"national-geo","places","osm_key name kind category city address latitude longitude source_url search_text region region_code region_source");
  add(m,"national-geo","territories","geoname_id name ascii_name alternate_names latitude longitude feature_class feature_code admin1_code admin2_code admin3_code admin4_code region district population modified status search_text");
  add(m,"national-geo","geonames_metadata","key value");
  add(m,"national-prices","prices","period city category item unit_note price_kzt publication_date source_url raw_value footnote search_text");
  add(m,"nhtsa-recall-mobile","dimension","id value search_text");
  add(m,"nhtsa-recall-mobile","records","id campaign make model year component manufacturer received_date kind component_name raw_number do_not_drive park_outside");
  add(m,"nhtsa-recall-mobile","links","record_id part_id");
  add(m,"nhtsa-recall-mobile","part_codes","id code display record_count campaign_count");
  add(m,"nhtsa-tsb-packed","bulletins","id nhtsa_id document_id communication_date communication_type received");
  add(m,"nhtsa-tsb-packed","vehicles","id make model model_year search_text");
  add(m,"nhtsa-tsb-packed","components","id name");
  add(m,"nhtsa-tsb-packed","packed_links","vehicle_id association_count bulletin_count payload");
  add(m,"nhtsa-tsb-packed","metadata","key value");
  add(m,"obdex-mobile","dtc","code category title_en title_de description_en description_de reviewed source_count raw_zlib");
  add(m,"obdex-mobile","dtc_sources","code url");
  add(m,"obdex-mobile","pid","mode pid title_en raw_zlib title_de unit byte_count sources_json");
  add(m,"obdex-mobile","metadata","key value");
  add(m,"off-mobile-barcode-shard-01","blocks","prefix first_code last_code records raw_bytes payload");
  add(m,"off-mobile-barcode-shard-01","duplicate_or_invalid","source_line reason raw_json");
  add(m,"off-mobile-barcode-shard-01","meta","key value");
  add(m,"off-mobile-barcode-shard-02","blocks","prefix first_code last_code records raw_bytes payload");
  add(m,"off-mobile-barcode-shard-02","duplicate_or_invalid","source_line reason raw_json");
  add(m,"off-mobile-barcode-shard-02","meta","key value");
  add(m,"off-mobile-barcode-shard-03","blocks","prefix first_code last_code records raw_bytes payload");
  add(m,"off-mobile-barcode-shard-03","duplicate_or_invalid","source_line reason raw_json");
  add(m,"off-mobile-barcode-shard-03","meta","key value");
  add(m,"onet-mobile","entries","id kind code title detail search_text");
  add(m,"open-observed-prices","prices","id item price_kzt city period unit_note publication_date footnote source_url search_text");
  add(m,"open-repair-mobile","dimension","id value search_text");
  add(m,"open-repair-mobile","events","row_id kind row_no provider country category brand manufacture_year age_years status barrier event_date problem_tags");
  add(m,"open-repair-mobile","tags","bit tag description");
  add(m,"vpic-raw","vehicle_model_raw","make_id model_id make_name model_name");
  add(m,"vpic-raw","metadata","key value");
  DB=Collections.unmodifiableMap(m);
 }
 // All current required reader tables are ordinary tables; a view can mimic
 // column names but hide or synthesize the catalog. Empty whole primary groups
 // are incompatible with this full-snapshot schema. Optional audit-only rows
 // and historical supplements may legitimately be empty.
 static boolean requiresRows(String id,String table){
  if(table.equals("duplicate_or_invalid")||table.equals("supplementary_rows"))return false;
  return DB.containsKey(id)&&DB.get(id).containsKey(table);
 }
 private static void add(Map<String,Map<String,Set<String>>> m,String id,String table,String columns){
  Map<String,Set<String>> tables=m.get(id);if(tables==null){tables=new LinkedHashMap<>();m.put(id,tables);}
  tables.put(table,Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(columns.split(" ")))));
 }
}
