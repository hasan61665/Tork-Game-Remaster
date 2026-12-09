package com.gametork.remaster;
import java.io.*;
import java.util.*;
import java.util.zip.*;

final class MotorJob {
 static final class Info {
  boolean unitySource,godotSource,unrealSource,nativeSource,javaSource,web,unity,godot,unreal,android;
  void entry(String path){
   String n=path.toLowerCase(Locale.ROOT);
   if(n.endsWith("projectsettings/projectversion.txt"))unitySource=true;
   if(n.equals("project.godot")||n.endsWith("/project.godot"))godotSource=true;
   if(n.endsWith(".uproject"))unrealSource=true;
   if(n.endsWith("cmakelists.txt")||n.endsWith(".cpp")||n.endsWith(".c"))nativeSource=true;
   if(n.endsWith(".java")||n.endsWith(".kt"))javaSource=true;
   if(n.equals("index.html")||n.endsWith("/index.html"))web=true;
   if(n.contains("libunity.so")||n.contains("globalgamemanagers")||n.contains("global-metadata.dat"))unity=true;
   if(n.contains("libgodot")||n.endsWith(".pck"))godot=true;
   if(n.contains("libue4.so")||n.contains("libunreal")||n.endsWith(".upk")||n.endsWith(".xxx")||n.endsWith(".tfc")||n.endsWith(".pak"))unreal=true;
   if(n.endsWith(".dex")||n.equals("androidmanifest.xml"))android=true;
  }
  String report(){ArrayList<String> r=new ArrayList<>();
   if(web)r.add("Web: mevcut HTML5 kaynaklarını çıkar.");
   if(unitySource)r.add("Unity kaynak projesi: WebGL derlemesi.");
   else if(unity)r.add("Unity APK: AssetRipper kurtarma; eksik kod ve sahneler incelenmeli.");
   if(godotSource)r.add("Godot kaynak projesi: Web dışa aktarma.");
   else if(godot)r.add("Godot APK/PCK: GDRE Tools ile yetkili kaynak kurtarma.");
   if(unrealSource)r.add("Unreal kaynak: UE4.24/4.27 HTML5 uzantılı motorla derleme paketi oluşturulabilir.");
   else if(unreal)r.add("Unreal paket: UE Viewer ile kaynak çıkarımı; oynanış dönüşümü değildir.");
   if(nativeSource)r.add("C/C++ kaynak: Emscripten uyarlaması ve oyun bağımlılıklarının web portu gerekir.");
   if(javaSource)r.add("Java/Kotlin kaynak: Android API'leri web karşılıklarıyla değiştirilmelidir.");
   if(android&&!unity&&!godot&&!unreal)r.add("Android yerel paket: DEX/SO tek başına tarayıcıda çalışmaz.");
   if(r.isEmpty())r.add("Motor veya kaynak proje tanımlanamadı.");
   return String.join("\n",r);
  }
 }
 static Info scan(List<File> files)throws IOException{
  Info i=new Info();for(File f:files){JobControl.check();i.entry(f.getName());try(ZipFile z=new ZipFile(f)){Enumeration<? extends ZipEntry> es=z.entries();int count=0;while(es.hasMoreElements()){JobControl.check();if(++count>500000)throw new IOException("Arşiv giriş sınırı");ZipEntry e=es.nextElement();String n=e.getName();i.entry(n);
   if(n.toLowerCase(Locale.ROOT).endsWith(".apk")&&e.getSize()>0&&e.getSize()<=2L*1024*1024*1024){try(ZipInputStream inner=new ZipInputStream(z.getInputStream(e))){ZipEntry p;int k=0;long budget=0;while((p=inner.getNextEntry())!=null){JobControl.check();if(++k>50000)break;i.entry(p.getName());if(p.getSize()<0||p.getSize()>64L*1024*1024||(budget+=p.getSize())>128L*1024*1024)break;inner.closeEntry();}}catch(IOException ignored){}}
  }}catch(ZipException ignored){}}
  return i;
 }
 static File godot(List<File> files,File dir,String mode)throws Exception{return create(files,dir,mode);}
 static File create(List<File> files,File dir,String mode)throws Exception{
  if(files.isEmpty())throw new IOException("Önce dosya seçin.");
  Info info=scan(files);if(mode.equals("UnrealWeb")&&!info.unrealSource)throw new IOException(".uproject içeren Unreal kaynak proje ZIP gerekli.");
  if(mode.equals("ApkRecover")&&!files.stream().anyMatch(x->Engine.lower(x.getName()).matches(".*\\.(apk|apks|xapk|zip|obb|dex)$")))throw new IOException("APK/APKS/XAPK/ZIP/OBB/DEX seçin.");
  if(mode.equals("GodotWeb")&&!info.godotSource)throw new IOException("project.godot içeren kaynak proje ZIP gerekli. APK/PCK için önce kurtarma.");
  if(mode.equals("GodotRecover")&&!info.godot&&!info.android&&!info.godotSource)throw new IOException("Godot APK veya PCK seçin.");
  File out=new File(dir,"Tork-"+mode+"-job.zip");boolean ok=false;
  try{try(ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(out)))){
   org.json.JSONObject meta=new org.json.JSONObject();org.json.JSONArray names=new org.json.JSONArray();int index=0;
   for(File f:files){String n="inputs/"+(++index)+"-"+f.getName();names.put(n);z.putNextEntry(new ZipEntry(n));try(InputStream in=new FileInputStream(f)){Engine.copy(in,z);}z.closeEntry();}
   meta.put("schema",1);meta.put("operation",mode);meta.put("files",names);z.putNextEntry(new ZipEntry("tork-job.json"));z.write(meta.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));z.closeEntry();
  }ok=true;return out;}finally{if(!ok)out.delete();}
 }
}
