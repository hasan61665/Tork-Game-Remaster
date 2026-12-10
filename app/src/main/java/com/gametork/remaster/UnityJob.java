package com.gametork.remaster;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;

final class UnityJob {
 static File create(List<File> files,File dir,String mode)throws Exception{
  if(files.isEmpty())throw new IOException("Önce oyun veya Unity proje ZIP dosyasını seçin.");
  if(!Arrays.asList("recover","WebGL","AutoWebGL","Android").contains(mode))throw new IOException("Bilinmeyen işlem");
  boolean project=false,game=false;
  for(File f:files){
   if(Engine.lower(f.getName()).matches(".*\\.(assets|bundle|unity3d|resource|ress|data)$")||Engine.lower(f.getName()).endsWith(".apk")||Engine.lower(f.getName()).endsWith(".obb")||Engine.lower(f.getName()).endsWith(".xapk")||Engine.lower(f.getName()).endsWith(".apks"))game=true;
   try(ZipFile z=new ZipFile(f)){
    Enumeration<? extends ZipEntry> e=z.entries();while(e.hasMoreElements()){String n=e.nextElement().getName();if(n.equals("ProjectSettings/ProjectVersion.txt")||n.endsWith("/ProjectSettings/ProjectVersion.txt"))project=true;if(n.contains("libunity.so")||n.contains("globalgamemanagers")||n.endsWith(".assets")||n.endsWith(".bundle"))game=true;}
   }catch(IOException ignored){}
  }
  if(mode.equals("recover")&&!game)throw new IOException("Unity oyun kaynakları tespit edilemedi.");
  if(mode.equals("AutoWebGL")&&!project&&!game)throw new IOException("Unity kaynak projesi veya APK/OBB/DATA seçin.");
  if(!mode.equals("recover")&&!mode.equals("AutoWebGL")&&!project)throw new IOException("WebGL/Android derlemesi için Assets ve ProjectSettings içeren Unity proje ZIP dosyası gerekir. Önce kurtarma işlemini çalıştırın.");
  File output=new File(dir,"Tork-Unity-"+mode+"-job.zip");boolean ok=false;
  try{try(ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(output)))){
   JSONObject meta=new JSONObject();meta.put("schema",1);meta.put("operation",mode);meta.put("sourceProjectDetected",project);JSONArray names=new JSONArray();int i=0;
   for(File f:files){String name="inputs/"+(++i)+"/"+f.getName();names.put(name);z.putNextEntry(new ZipEntry(name));try(InputStream in=new FileInputStream(f)){Engine.copy(in,z);}z.closeEntry();}
   meta.put("files",names);z.putNextEntry(new ZipEntry("tork-job.json"));z.write(meta.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));z.closeEntry();
  }ok=true;return output;}finally{if(!ok)output.delete();}
 }
}