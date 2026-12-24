package org.microcore.genesis.lab;
import java.util.*;
final class HistoricalFuelQuery {
 static final int PAGE=40;
 static String[] args(String q){String clean=CatalogSnapshot.query(q);if(clean.isEmpty())return new String[0];String[] words=clean.split("\\s+",12);for(int i=0;i<words.length;i++)words[i]=NationalRegistryQuery.like(words[i]);return words;}
 static String where(String[] args){return args.length==0?"1=1":String.join(" AND ",Collections.nCopies(args.length,"s.search_text LIKE ? ESCAPE '\\'"));}
 static final String FROM="search_index s JOIN vehicles v ON v.id=s.id JOIN sources src ON src.file=v.source_file";
 static final String SELECT="v.model_year,v.market,v.make,v.model,v.displacement,v.displacement_unit,v.cylinders,v.transmission,v.drive,v.fuel_code,v.city_rating,v.highway_rating,v.combined_rating,v.source_file,src.url";
 static final String ORDER="v.model_year DESC,v.make,v.model,v.id";
}
