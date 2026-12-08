package com.gametork.remaster;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.Build;
import java.io.*;
import java.util.*;
import java.util.zip.*;
final class SplitInstaller {
 static void install(Context c,File archive)throws Exception{
  PackageInstaller installer=c.getPackageManager().getPackageInstaller();
  File dir=new File(c.getCacheDir(),"install-"+UUID.randomUUID());if(!dir.mkdir())throw new IOException("Geçici klasör açılamadı");
  ArrayList<File> files=new ArrayList<>();String pkg=null;long version=-1;long total=0;int base=0;Set<String> names=new HashSet<>();int id=-1;boolean committed=false;
  try{
   try(ZipFile z=new ZipFile(archive)){Enumeration<? extends ZipEntry> es=z.entries();while(es.hasMoreElements()){
    ZipEntry e=es.nextElement();if(e.isDirectory())continue;String n=Engine.lower(e.getName());if(n.endsWith(".obb"))throw new IOException("OBB içeren paket otomatik kurulamaz; OBB ayrıca yerleştirilmelidir.");if(!n.endsWith(".apk"))continue;
    if(!names.add(e.getName())||files.size()>=128||e.getSize()<0||e.getSize()>dir.getUsableSpace())throw new IOException("Paket boyutu veya içeriği geçersiz");
    File f=new File(dir,"part-"+files.size()+".apk");try(InputStream in=z.getInputStream(e);OutputStream out=new FileOutputStream(f)){Engine.copy(in,out);}files.add(f);
    PackageInfo pi=c.getPackageManager().getPackageArchiveInfo(f.getAbsolutePath(),0);
    if(pi==null)throw new IOException("APK bilgisi okunamadı: "+e.getName());
    long ver=Build.VERSION.SDK_INT>=28?pi.getLongVersionCode():pi.versionCode;
    if(pkg==null){pkg=pi.packageName;version=ver;}else if(!pkg.equals(pi.packageName)||version!=ver)throw new IOException("Birden fazla oyun veya sürüm içeriyor");
    Diagnosis d=Diagnosis.scan(f);if(d.abiMismatch())throw new IOException("Cihaza uygun olmayan split: "+e.getName()+" "+d.abis);
    if(SplitManifest.isBase(f))base++;
    total+=f.length();
   }}
   if(files.isEmpty()||base!=1)throw new IOException("Tam olarak bir ana APK gerekli. Cihaza ait split paketleri seçin.");
   PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
   params.setAppPackageName(pkg);params.setSize(total);if(Build.VERSION.SDK_INT>=31)params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
   id=installer.createSession(params);
   try(PackageInstaller.Session s=installer.openSession(id)){
    int i=0;for(File f:files){try(InputStream in=new FileInputStream(f);OutputStream out=s.openWrite("part-"+(i++)+".apk",0,f.length())){Engine.copy(in,out);s.fsync(out);}}
    Intent callback=new Intent(c,InstallResultActivity.class).setAction("com.gametork.remaster.INSTALL_RESULT."+id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    PendingIntent pending=PendingIntent.getActivity(c,id,callback,PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0));
    s.commit(pending.getIntentSender());committed=true;
   }
  }finally{if(!committed&&id>=0)try{installer.abandonSession(id);}catch(Exception ignored){}for(File f:files)f.delete();dir.delete();}
 }
}