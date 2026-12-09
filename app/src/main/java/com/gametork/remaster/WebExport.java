package com.gametork.remaster;
import java.io.*;
import java.util.*;
import java.util.zip.*;

final class WebExport {
 static final long LIMIT=4L*1024*1024*1024;
 static final String[] ROOTS={"assets/public/","assets/www/","assets/","www/","public/",""};
 static String root(ZipFile z){for(String r:ROOTS)if(z.getEntry(r+"index.html")!=null)return r;
  Enumeration<? extends ZipEntry> es=z.entries();String found=null;while(es.hasMoreElements()){String n=es.nextElement().getName();if(n.endsWith("/index.html")&&(n.startsWith("assets/")||!n.startsWith("META-INF/"))){String p=n.substring(0,n.length()-10);if(found!=null&&!found.equals(p))return null;found=p;}}return found;
 }
 static boolean nativePath(String n){return n.startsWith("META-INF/")||n.startsWith("lib/")||n.startsWith("res/")||n.equals("AndroidManifest.xml")||n.endsWith(".dex")||n.endsWith(".apk")||n.endsWith(".obb")||n.equals("resources.arsc")||n.equals("toc.pb");}
 static class Item {final ZipFile zip;final ZipEntry entry;Item(ZipFile z,ZipEntry e){zip=z;entry=e;}}
 static File extract(File input,File dir)throws IOException{
  File output=new File(dir,input.getName()+"-HTML5.zip");File scratch=new File(dir,"web-"+UUID.randomUUID());if(!scratch.mkdir())throw new IOException("Web çalışma alanı açılamadı");
  List<ZipFile> zips=new ArrayList<>();boolean ok=false;
  try{
   ZipFile main=new ZipFile(input);zips.add(main);
   if(root(main)==null){
    long total=0;Enumeration<? extends ZipEntry> es=main.entries();while(es.hasMoreElements()){JobControl.check();ZipEntry e=es.nextElement();String n=e.getName().toLowerCase(Locale.ROOT);if(e.isDirectory()||!n.endsWith(".apk"))continue;
     if(zips.size()>=128||e.getSize()<0||e.getSize()>LIMIT-total||scratch.getUsableSpace()<e.getSize()+64L*1024*1024)throw new IOException("Bölünmüş APK web kaynak boyutu sınırı");total+=e.getSize();
     File f=new File(scratch,"part-"+zips.size()+".apk");try(InputStream in=main.getInputStream(e);OutputStream out=new FileOutputStream(f)){Engine.copy(in,out);}zips.add(new ZipFile(f));
    }
   }
   String prefix=null;ZipFile primary=null;for(ZipFile z:zips){String r=root(z);if(r==null)continue;if(primary!=null)throw new IOException("Birden fazla HTML5 giriş paketi bulundu; tek oyun/cihaz varyantı seçin");primary=z;prefix=r;}
   if(primary==null)throw new IOException("HTML5 giriş dosyası yok. Yerel Unity için kaynak proje ve WebGL derlemesi gerekir; APK/OBB tek başına yeterli değildir.");
   Map<String,Item> items=new LinkedHashMap<>();long total=0;
   List<ZipFile> ordered=new ArrayList<>();ordered.add(primary);for(ZipFile z:zips)if(z!=primary&&z!=main)ordered.add(z);
   for(ZipFile z:ordered){Enumeration<? extends ZipEntry> es=z.entries();while(es.hasMoreElements()){JobControl.check();ZipEntry e=es.nextElement();if(e.isDirectory()||!e.getName().startsWith(prefix))continue;
    String n=e.getName().substring(prefix.length());if(n.isEmpty()||n.startsWith("/")||n.contains("\\")||Arrays.asList(n.split("/")).contains(".."))throw new IOException("Güvensiz ZIP yolu");
    if(prefix.isEmpty()&&nativePath(n))continue;
    Item prev=items.get(n);if(prev!=null){if(prev.entry.getSize()!=e.getSize()||prev.entry.getCrc()!=e.getCrc())throw new IOException("Çakışan web kaynağı: "+n);continue;}
    if(e.getSize()<0||e.getSize()>1024L*1024*1024||e.getSize()>LIMIT-total)throw new IOException("Web arşiv boyutu sınırı");total+=e.getSize();items.put(n,new Item(z,e));
   }}
   if(!items.containsKey("index.html"))throw new IOException("HTML5 giriş dosyası eksik");
   try(ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(output)))){for(Map.Entry<String,Item> pair:items.entrySet()){Item item=pair.getValue();out.putNextEntry(new ZipEntry(pair.getKey()));try(InputStream in=item.zip.getInputStream(item.entry)){Engine.copy(in,out);}out.closeEntry();}}
   try(ZipFile check=new ZipFile(output)){if(check.size()!=items.size()||check.getEntry("index.html")==null)throw new IOException("Web ZIP doğrulanamadı");}
   ok=true;return output;
  }finally{for(ZipFile z:zips)try{z.close();}catch(IOException ignored){}JobControl.deleteTree(scratch);if(!ok)output.delete();}
 }
}
