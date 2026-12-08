package com.gametork.remaster;
import java.io.*;
import java.util.*;
import java.util.zip.*;

final class WebExport {
 static File extract(File input,File dir)throws IOException{
  try(ZipFile z=new ZipFile(input)){
   String root=null;
   for(String candidate:new String[]{"assets/public/index.html","assets/www/index.html","assets/index.html","www/index.html","public/index.html","index.html"}){
    if(z.getEntry(candidate)!=null){root=candidate.substring(0,candidate.length()-10);break;}
   }
   if(root==null)throw new IOException("HTML5 giriş dosyası bulunamadı; yerel oyun motoru HTML'ye dönüştürülemez.");
   File output=new File(dir,input.getName()+"-HTML5.zip");
   boolean ok=false;
   try{try(ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(output)))){
    Enumeration<? extends ZipEntry> entries=z.entries();Set<String> names=new HashSet<>();
    long total=0;
    while(entries.hasMoreElements()){
     ZipEntry e=entries.nextElement();if(e.isDirectory()||!e.getName().startsWith(root))continue;
     String n=e.getName().substring(root.length());if(n.startsWith("/")||n.contains("\\")||Arrays.asList(n.split("/")).contains("..")||!names.add(n))throw new IOException("Güvensiz ZIP yolu");
     if(root.isEmpty()&&(n.startsWith("META-INF/")||n.startsWith("lib/")||n.startsWith("res/")||n.equals("AndroidManifest.xml")||n.endsWith(".dex")||n.endsWith(".apk")||n.equals("resources.arsc")))continue;
     if(e.getSize()<0||e.getSize()>1024L*1024*1024||(total+=e.getSize())>4L*1024*1024*1024)throw new IOException("Web arşiv boyutu sınırı");
     out.putNextEntry(new ZipEntry(n));try(InputStream in=z.getInputStream(e)){Engine.copy(in,out);}out.closeEntry();
    }
   }ok=true;return output;}finally{if(!ok)output.delete();}
  }
 }
}