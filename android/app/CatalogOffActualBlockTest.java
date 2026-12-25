package org.microcore.genesis.lab;
import java.nio.file.*;import java.util.*;
final class CatalogOffActualBlockTest {
 public static void main(String[] args)throws Exception{
  Path root=Paths.get(args[0]);
  for(int i=0;i<4;i++){
   List<String> x=Files.readAllLines(root.resolve(i+".txt"));
   String[] hit=PackedBarcode.find(x.get(0),x.get(1),x.get(2),Integer.parseInt(x.get(3)),Integer.parseInt(x.get(4)),Files.readAllBytes(root.resolve(i+".bin")));
   if(hit==null||!hit[0].equals(x.get(0)))throw new AssertionError("actual block lookup");
  }
  System.out.println("Four real OFF blocks: common code + first code in each shard decoded, leading zeros preserved PASS");
 }
}
