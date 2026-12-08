package com.gametork.remaster;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import com.google.mlkit.nl.translate.Translator;

final class SplitExport {
 // Re-sign all selected splits consistently. Generic ZIP avoids stale bundletool toc.pb.
 static File process(File input,File dir,Engine.Options o,Upscale ai,Translator tr,Map<String,String> cache,Engine.Result r,Engine.Progress p)throws Exception{
  File outFile=new File(dir,input.getName()+"-signed-splits.zip");File scratch=new File(dir,"split-"+UUID.randomUUID());if(!scratch.mkdir())throw new IOException("Geçici klasör oluşturulamadı");
  int count=0;boolean ok=false;int original=r.changes();
  try{try(ZipFile z=new ZipFile(input);ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(outFile)))){
   Enumeration<? extends ZipEntry> entries=z.entries();Set<String> names=new HashSet<>();
   while(entries.hasMoreElements()){
    ZipEntry e=entries.nextElement();String n=e.getName();if(e.isDirectory())continue;
    if(n.startsWith("/")||n.contains("\\")||Arrays.asList(n.split("/")).contains("..")||!names.add(n))throw new IOException("Geçersiz paket yolu");
    String lower=Engine.lower(n);
    if(lower.endsWith(".apk")){
     File raw=new File(scratch,"input-"+count+".apk"), signed=new File(scratch,"signed-"+count+".apk");
     try{try(InputStream in=z.getInputStream(e);OutputStream w=new FileOutputStream(raw)){Engine.copy(in,w);}
      boolean changed=Engine.repack(raw,signed,o,ai,tr,cache,r,p,0);
      if(!changed)Engine.sign(raw,signed);
      out.putNextEntry(new ZipEntry(n));try(InputStream in=new FileInputStream(signed)){Engine.copy(in,out);}out.closeEntry();count++;
     }finally{raw.delete();signed.delete();}
    }else if(lower.endsWith(".obb")){
     File raw=new File(scratch,"data.obb"),edited=new File(scratch,"edited.obb");
     try{try(InputStream in=z.getInputStream(e);OutputStream w=new FileOutputStream(raw)){Engine.copy(in,w);}
      boolean changed=false;try{changed=Engine.repack(raw,edited,o,ai,tr,cache,r,p,0);}catch(IOException ex){r.note("OBB korunuyor: "+n);}
      out.putNextEntry(new ZipEntry(n));try(InputStream in=new FileInputStream(changed?edited:raw)){Engine.copy(in,out);}out.closeEntry();
     }finally{raw.delete();edited.delete();}
    }
   }
   if(count==0)throw new IOException("Paket içinde APK bulunamadı");
   out.putNextEntry(new ZipEntry("TORK-README.txt"));out.write(("Tüm "+count+" APK aynı yerel anahtarla imzalandı. Doğru cihaz varyantını seçin. Bu bir genel ZIP arşividir; bundletool APKS/XAPK meta verileri yeniden oluşturulmadı. Cihaz testi yapılmadı.").getBytes(java.nio.charset.StandardCharsets.UTF_8));out.closeEntry();
  }ok=true;r.note("Split dışa aktarma: "+count+" APK. Doğru cihaz varyantı ve kurulum ayrıca doğrulanmalı.");return outFile;
  }finally{File[] temp=scratch.listFiles();if(temp!=null)for(File x:temp)x.delete();scratch.delete();if(!ok)outFile.delete();}
 }
}