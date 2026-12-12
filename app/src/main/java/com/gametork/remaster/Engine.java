package com.gametork.remaster;
import android.content.*;
import android.graphics.*;
import android.security.keystore.*;
import com.android.apksig.*;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.nl.translate.*;
import org.json.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.zip.*;

final class Engine {
 interface Progress{void update(String msg,int done,int total);}
 static class Result{int images,strings,patches,skipped;List<File> outputs=new ArrayList<>();List<String> notes=new ArrayList<>();int changes(){return images+strings+patches;}void note(String s){if(notes.size()<150)notes.add(s);}}
 static class Options{int limit=2048;boolean images=true,translate=false,repair=false;String source="en";File model;}
 static void copy(InputStream in,OutputStream out)throws IOException{byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){JobControl.check();if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();out.write(b,0,n);}}
 static byte[] read(InputStream in,int max)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){JobControl.check();if(out.size()+n>max)throw new IOException("Dosya sınırı");out.write(b,0,n);}return out.toByteArray();}
 static String lower(String n){return n.toLowerCase(Locale.ROOT);}
 static boolean protectedTexture(String n){
  n=lower(n);return n.matches(".*(terrain|ground|floor|landscape|splat|control|height|atlas|sprite|font|normal|lightmap|mask|roughness|metallic|occlusion|lookup|lut|icon|ui_|particle|shadow|depth|alpha|bump|shader|weightmap|blendmap|light_map|light-map|lightprobe|reflection|cubemap|_ao|_nrm|_orm|_mra|zemin|arazi).*");
 }
 static boolean opaque(Bitmap b){if(!b.hasAlpha())return true;int[] row=new int[b.getWidth()];for(int y=0;y<b.getHeight();y++){b.getPixels(row,0,row.length,0,y,row.length,1);for(int c:row)if((c>>>24)!=255)return false;}return true;}
 static double brightness(Bitmap b){long sum=0,count=0;int dx=Math.max(1,b.getWidth()/64),dy=Math.max(1,b.getHeight()/64);for(int y=0;y<b.getHeight();y+=dy)for(int x=0;x<b.getWidth();x+=dx){int c=b.getPixel(x,y);if((c>>>24)<16)continue;sum+=((c>>>16)&255)*3+((c>>>8)&255)*6+(c&255);count++;}return count==0?0:sum/(10.0*count);}
 static boolean validTexture(Bitmap src,Bitmap dst){if(dst==null||dst.getWidth()<1||dst.getHeight()<1)return false;double a=brightness(src),b=brightness(dst);return (a<3||b>=Math.max(2,a*0.45))&&(a>245||b<=Math.max(12,a*2.5));}
 static boolean image(String n){n=lower(n);return !protectedTexture(n)&&!n.endsWith(".9.png")&&(n.endsWith(".png")||n.endsWith(".jpg")||n.endsWith(".jpeg")||n.endsWith(".webp"));}
 static boolean lang(String n,String source){n=lower(n);if(!n.endsWith(".json")&&!n.endsWith(".csv"))return false;String path="/"+n;if(!(path.contains("/locales/")||path.contains("/locale/")||path.contains("/i18n/")||path.contains("/l10n/")||path.contains("/localization/")||path.contains("/localisation/")||path.contains("/languages/")||path.contains("/lang/")||path.contains("/translations/")))return false;String b=n.substring(n.lastIndexOf('/')+1,n.lastIndexOf('.'));return b.equals(source)||b.startsWith(source+"-")||b.startsWith(source+"_")||Arrays.asList("strings","messages","text","english","dialogue","dialog","quests","tutorial","subtitles","ui","menus","localization").contains(b)&&source.equals("en");}
 static boolean signature(String n){n=n.toUpperCase(Locale.ROOT);return n.startsWith("META-INF/")&&(n.endsWith(".SF")||n.endsWith(".RSA")||n.endsWith(".DSA")||n.endsWith(".EC")||n.equals("META-INF/MANIFEST.MF"));}
 static final Set<String> SIMPLE=new HashSet<>(Arrays.asList("play","start","exit","settings","pause","resume","continue","back","yes","no","cancel","save","load","quit","options","new","help","retry","menu","loading","game","easy","normal","hard","english","credits","next","previous","on","off","attack","jump","run","inventory","shop","close","open","ok","sound","music","language","select","health","armor","armour","damage","speed","strength","defense","defence","stamina","energy","level","rank","score","mission","missions","quest","quests","map","world","fight","shoot","reload","aim","crouch","sprint","walk","move","equip","unequip","sell","buy","upgrade","reward","rewards","continue","campaign","career","multiplayer","singleplayer","offline","online","tutorial","controls","graphics","audio","video","quality","resolution","low","medium","high","ultra","brightness","volume","difficulty","confirm","accept","decline","delete","reset","restart","victory","defeat","success","failed","locked","unlocked","available","completed","complete","objectives","objective","achievement","achievements","character","characters","weapon","weapons","ammo","food","water","gold","silver","wood","stone","iron","coins","money","price","free","name","description","shop","store","exit","warning","error","distance","time","day","night","horse","forest","town","village"));
 // Preserve simple runtime placeholders and rich-text tags exactly; unsupported syntax is left alone.
 static final java.util.regex.Pattern TOKEN=java.util.regex.Pattern.compile("\\{[0-9]+(?:[^{}]*?)\\}|%\\d*\\$?[sdif]|%%|</?[A-Za-z][^<>]*>|\\\\[nrt]");
 static String translateHuman(String s,Translator tr,Map<String,String> cache)throws Exception{
  if(s==null||s.trim().isEmpty()||s.length()>3000||s.contains("://"))return s;
  String known=cache.get(s);if(known!=null)return known;
  java.util.regex.Matcher matcher=TOKEN.matcher(s);ArrayList<String> tokens=new ArrayList<>();StringBuffer masked=new StringBuffer();
  while(matcher.find()){String tag="ZXQTOKEN"+tokens.size()+"QXZ";if(s.contains(tag))return s;tokens.add(matcher.group());matcher.appendReplacement(masked,tag);}
  matcher.appendTail(masked);String text=masked.toString();
  String plain=TOKEN.matcher(s).replaceAll("").trim();
  if(plain.isEmpty()||!plain.matches("(?s).*[\\p{L}].*")||plain.matches("(?s).*[<>{}%\\\\].*")||(plain.matches("[A-Za-z0-9_.:/-]+")&&!SIMPLE.contains(lower(plain))))return s;
  JobControl.check();String v=JobControl.await(tr.translate(text),30,"Metin çevirisi");if(v==null||v.trim().isEmpty())return s;
  for(int i=0;i<tokens.size();i++){String tag="ZXQTOKEN"+i+"QXZ";int at=v.indexOf(tag);if(at<0||v.indexOf(tag,at+tag.length())>=0)return s;v=v.replace(tag,tokens.get(i));}
  if(v.contains("ZXQTOKEN"))return s;if(cache.size()<10000)cache.put(s,v);return v;
 }
 static Object translate(Object o,Translator tr,Map<String,String> cache,Result r)throws Exception{
  if(o instanceof JSONObject){JSONObject j=(JSONObject)o;Iterator<String> it=j.keys();while(it.hasNext()){String k=it.next();j.put(k,translate(j.get(k),tr,cache,r));}return j;}
  if(o instanceof JSONArray){JSONArray a=(JSONArray)o;for(int i=0;i<a.length();i++)a.put(i,translate(a.get(i),tr,cache,r));return a;}
  if(!(o instanceof String))return o;String s=(String)o;JobControl.stage("JSON metni Türkçeleştiriliyor",0,0);String v=translateHuman(s,tr,cache);if(!v.equals(s))r.strings++;return v;
 }
 // Android binary XML: change only an existing literal integer android:targetSdkVersion attribute.
 static byte[] repair(byte[] raw)throws IOException{
  ByteBuffer b=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);if(raw.length<8||(b.getShort(0)&65535)!=3)return null;int[] ids=null;int p=b.getShort(2)&65535;
  while(p<=raw.length-8){int type=b.getShort(p)&65535,head=b.getShort(p+2)&65535,size=b.getInt(p+4);if(head<8||size<head||size>raw.length-p)throw new IOException("AXML bozuk");
   if(type==0x0180){ids=new int[(size-head)/4];for(int i=0;i<ids.length;i++)ids[i]=b.getInt(p+head+i*4);}
   if(type==0x0102&&head>=16&&size>=head+20&&ids!=null){int ext=p+head,start=b.getShort(ext+8)&65535,stride=b.getShort(ext+10)&65535,count=b.getShort(ext+12)&65535;if(stride<20||start<20||start+(long)stride*count>size-head)throw new IOException("AXML öznitelik sınırı");
    for(int i=0;i<count;i++){int a=ext+start+i*stride,name=b.getInt(a+4);if(name<0||name>=ids.length||ids[name]!=0x01010270)continue;int t=b.get(a+15)&255,val=b.getInt(a+16);if(t==0x10&&val>=1&&val<24){b.putInt(a+8,-1);b.putInt(a+16,24);return raw;}return null;}
   }p+=size;
  }return null;
 }
 static void sign(File unsigned,File dest)throws Exception{
  String alias="TorkRemasterLocal";KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
  if(!ks.containsAlias(alias)){KeyPairGenerator g=KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA,"AndroidKeyStore");g.initialize(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY).setKeySize(2048).setDigests(KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA512,KeyProperties.DIGEST_SHA1).setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1,KeyProperties.SIGNATURE_PADDING_RSA_PSS).build());g.generateKeyPair();}
  ApkSigner.SignerConfig sc=new ApkSigner.SignerConfig.Builder("Tork",(PrivateKey)ks.getKey(alias,null),Collections.singletonList((X509Certificate)ks.getCertificate(alias))).build();
  new ApkSigner.Builder(Collections.singletonList(sc)).setInputApk(unsigned).setOutputApk(dest).setV1SigningEnabled(true).setV2SigningEnabled(true).setV3SigningEnabled(false).build().sign();
  if(!new ApkVerifier.Builder(dest).build().verify().isVerified())throw new IOException("APK imza doğrulanamadı");
 }
 static byte[] upscale(byte[] bytes,String n,Options o,Upscale ai)throws Exception{
  BitmapFactory.Options b=new BitmapFactory.Options();b.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,b);int ow=b.outWidth,oh=b.outHeight,longest=Math.max(ow,oh);if(ow<1||oh<1||longest<32||longest>=o.limit||(long)ow*oh>16000000)return null;
  int desired=Math.min(o.limit,longest*2),nw=Math.max(1,Math.round(ow*(float)desired/longest)),nh=Math.max(1,Math.round(oh*(float)desired/longest));
  if((long)nw*nh>17000000)throw new IOException("Bellek sınırı");
  Bitmap src=BitmapFactory.decodeByteArray(bytes,0,bytes.length),dst=null;if(src==null)throw new IOException("Doku okunamadı");
  try{if(!opaque(src))return null;dst=ai==null?Bitmap.createScaledBitmap(src,nw,nh,true):ai.run(src,nw,nh);if(!validTexture(src,dst))return null;ByteArrayOutputStream out=new ByteArrayOutputStream();Bitmap.CompressFormat fmt=lower(n).endsWith(".png")?Bitmap.CompressFormat.PNG:lower(n).endsWith(".webp")?Bitmap.CompressFormat.WEBP:Bitmap.CompressFormat.JPEG;if(!dst.compress(fmt,95,out))throw new IOException("Doku yazılamadı");return out.toByteArray();}finally{if(dst!=null&&dst!=src)dst.recycle();src.recycle();}
 }
 static Result process(List<File> files,File dir,Options o,Progress p)throws Exception{
  Result r=new Result();Translator tr=null;Upscale ai=null;Map<String,String> cache=new HashMap<>();try{
   if(o.translate&&!o.source.equals("tr")){tr=Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(o.source).setTargetLanguage("tr").build());p.update("Çeviri modeli hazırlanıyor",0,1);try{JobControl.await(tr.downloadModelIfNeeded(),120,"Çeviri modeli indirme");}catch(Exception ex){JobControl.check();r.note("Çeviri modeli indirilemedi; yalnız çevrimdışı doğrulanmış IL2CPP eşleşmeleri uygulanabilir.");tr.close();tr=null;}}
   if(o.images&&o.model!=null){JobControl.stage("Yapay zekâ modeli açılıyor",0,0);try{ai=new Upscale(o.model);}catch(Exception ex){JobControl.check();r.note("AI modeli açılamadı; Unity dokuları korunuyor: "+ex.getMessage());}JobControl.check();}if(o.images&&ai==null)r.note("ONNX modeli seçilmedi: bağımsız görsellerde klasik ölçekleme; Unity dokuları korunur.");
   for(File f:files){JobControl.check();try{File dest=new File(dir,f.getName());if(dest.exists())throw new IOException("Aynı adlı çıktı");if(lower(f.getName()).endsWith(".xapk")||lower(f.getName()).endsWith(".apks")){r.outputs.add(SplitExport.process(f,dir,o,ai,tr,cache,r,p));continue;}
    if(HtmlGraphics.isHtml(f.getName())){
     if(!o.images){r.note(f.getName()+": HTML için grafik işlemini etkinleştirin.");continue;}
     int count=HtmlGraphics.file(f,dest,o,ai,r,p);r.images+=count;
     if(count>0)r.outputs.add(dest);else r.note(f.getName()+": değiştirilebilir gömülü görsel bulunmadı.");
     continue;
    }
    int prev=r.changes();if(repack(f,dest,o,ai,tr,cache,r,p,0)&&r.changes()>prev)r.outputs.add(dest);else r.note(f.getName()+": desteklenen değişiklik yok; orijinal arşiv değiştirilmedi.");
   }catch(Exception|OutOfMemoryError ex){JobControl.check();r.skipped++;r.note(f.getName()+": "+ex.getMessage());}}
   JobControl.check();return r;
  }finally{if(tr!=null)tr.close();if(ai!=null)ai.close();}
 }
 static boolean repack(File f,File dest,Options o,Upscale ai,Translator tr,Map<String,String> cache,Result r,Progress p,int depth)throws Exception{
  boolean apk=lower(f.getName()).endsWith(".apk");int prev=r.changes();File tmp=new File(dest.getParentFile(),dest.getName()+".partial");boolean ok=false;
  try{
   try(ZipFile z=new ZipFile(f);ZipOutputStream w=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)))){
    int done=0;Set<String> replacedParts=new HashSet<>();Enumeration<? extends ZipEntry> es=z.entries();
    while(es.hasMoreElements()){JobControl.check();ZipEntry e=es.nextElement();String n=e.getName();p.update(n,++done,z.size());if(replacedParts.contains(n)||(apk&&signature(n)))continue;
     if((o.images||o.translate)&&lower(n).endsWith(".assets.split0")&&(!apk||n.startsWith("assets/"))){
      UnityTextures.Edited edit=null;ArrayList<String> parts=new ArrayList<>();String base=n.substring(0,n.length()-1);
      try{ByteArrayOutputStream combined=new ByteArrayOutputStream();for(int i=0;i<64;i++){ZipEntry part=z.getEntry(base+i);if(part==null)break;if(part.getSize()<0||part.getSize()>1048576||combined.size()+part.getSize()>UnityTextures.MAX_FILE)throw new IOException("Unity split sınırı");if(i>0&&z.getEntry(base+(i-1)).getSize()!=1048576)throw new IOException("Unity split sırası");parts.add(part.getName());try(InputStream in=z.getInputStream(part)){copy(in,combined);}}
       if(parts.size()>0&&z.getEntry(base+parts.size())==null){edit=UnityTextures.edit(combined.toByteArray(),o,ai,p,z,base.substring(0,base.length()-6),tr,cache);r.skipped+=edit.skipped;}
      }catch(Exception|OutOfMemoryError ex){JobControl.check();r.note("Unity parçaları korundu: "+n+" / "+ex.getMessage());r.skipped++;}
      if(edit!=null&&edit.bytes!=null){for(int pos=0,i=0;pos<edit.bytes.length;pos+=1048576,i++){int len=Math.min(1048576,edit.bytes.length-pos);ZipEntry part=new ZipEntry(base+i);if(e.getTime()>=0)part.setTime(e.getTime());if(e.getMethod()==ZipEntry.STORED){CRC32 crc=new CRC32();crc.update(edit.bytes,pos,len);part.setMethod(ZipEntry.STORED);part.setSize(len);part.setCrc(crc.getValue());}w.putNextEntry(part);w.write(edit.bytes,pos,len);w.closeEntry();}replacedParts.addAll(parts);r.images+=edit.count;r.strings+=edit.strings;r.note("Unity split: "+base+" — "+edit.count+" doku, "+edit.strings+" metin.");continue;}
     }
     byte[] changed=null;File nested=null,nestedOut=null;boolean useNested=false;
     try{
      if(!e.isDirectory()&&apk&&o.repair&&n.equals("AndroidManifest.xml")){try(InputStream in=z.getInputStream(e)){changed=repair(read(in,4*1024*1024));if(changed!=null){r.patches++;r.note("Hedef SDK 24 olarak değiştirildi; çalışma testi gerekli.");}}}
      else if(!e.isDirectory()&&(!apk||n.startsWith("assets/"))){
       if(o.images&&HtmlGraphics.isHtml(n)&&ai!=null){
        nestedOut=File.createTempFile("html-improved",".tmp",dest.getParentFile());
        try(InputStream in=z.getInputStream(e);OutputStream out=new FileOutputStream(nestedOut)){
         int count=HtmlGraphics.rewrite(in,out,o,ai,r,p);if(count>0){useNested=true;r.images+=count;}
        }
       }
       else if(o.images&&image(n)&&e.getSize()<=32L*1024*1024){try(InputStream in=z.getInputStream(e)){changed=upscale(read(in,32*1024*1024),n,o,ai);if(changed!=null)r.images++;}}
       else if((o.images||o.translate)&&(lower(n).endsWith(".assets")||lower(n).matches("assets/bin/data/[0-9a-f]{32}"))&&e.getSize()>0&&e.getSize()<=UnityTextures.MAX_FILE){try(InputStream in=z.getInputStream(e)){UnityTextures.Edited u=UnityTextures.edit(read(in,UnityTextures.MAX_FILE),o,ai,p,z,n,tr,cache);changed=u.bytes;r.images+=u.count;r.strings+=u.strings;r.skipped+=u.skipped;r.note("Unity "+u.version+" • "+n+": "+u.count+" doku yükseltildi, "+u.strings+" metin çevrildi, "+u.skipped+" atlandı.");}}
       else if(o.translate&&o.source.equals("en")&&lower(n).endsWith("/global-metadata.dat")&&e.getSize()>0&&e.getSize()<=32L*1024*1024){try(InputStream in=z.getInputStream(e)){Il2cppText.Result t=Il2cppText.translate(read(in,32*1024*1024));changed=t.bytes;r.strings+=t.count;r.note("IL2CPP v31: "+t.count+" doğrulanmış metin eşleşmesi; deneysel, açılış testi gerekli.");}}
       else if(tr!=null&&lang(n,o.source)&&e.getSize()<=1024*1024){try(InputStream in=z.getInputStream(e)){byte[] raw=read(in,1024*1024);if(lower(n).endsWith(".csv")){UnityText.Edit t=UnityText.csv(raw,"localization",tr,cache);changed=t.bytes;r.strings+=t.count;}else{Object obj=new JSONTokener(new String(raw,StandardCharsets.UTF_8)).nextValue();Result local=new Result();if(obj instanceof JSONObject||obj instanceof JSONArray){Object v=translate(obj,tr,cache,local);if(local.strings>0){changed=v.toString().getBytes(StandardCharsets.UTF_8);r.strings+=local.strings;}}}}}
       else if(depth<4&&(lower(n).endsWith(".zip")||lower(n).endsWith(".obb"))){long size=e.getSize();if(size<0||size>ObbInspector.MAX||dest.getParentFile().getUsableSpace()<2L*size+64L*1024*1024)throw new IOException("İç arşiv için yeterli boş alan yok veya 8 GB sınırı aşıldı");nested=File.createTempFile("nested",lower(n).endsWith(".obb")?".obb":".zip",dest.getParentFile());nestedOut=new File(nested.getPath()+".out");try(InputStream in=z.getInputStream(e);OutputStream out=new FileOutputStream(nested)){copy(in,out);}useNested=repack(nested,nestedOut,o,ai,tr,cache,r,p,depth+1);}
       else if(Diagnosis.special(n)||lower(n).endsWith(".dds")||lower(n).endsWith(".zip")||lower(n).endsWith(".obb")){r.skipped++;r.note("Özel motor biçimi korundu: "+n);}
      }
     }catch(Exception|OutOfMemoryError ex){r.skipped++;r.note("Atlandı: "+n+" / "+ex.getMessage());}
     try{ZipEntry ne=new ZipEntry(n);if(e.getTime()>=0)ne.setTime(e.getTime());if(e.getMethod()==ZipEntry.STORED&&!useNested){ne.setMethod(ZipEntry.STORED);if(changed==null){ne.setSize(e.getSize());ne.setCrc(e.getCrc());}else{CRC32 c=new CRC32();c.update(changed);ne.setSize(changed.length);ne.setCrc(c.getValue());}}w.putNextEntry(ne);if(changed!=null)w.write(changed);else if(useNested){try(InputStream in=new FileInputStream(nestedOut)){copy(in,w);}}else if(!e.isDirectory()){try(InputStream in=z.getInputStream(e)){copy(in,w);}}w.closeEntry();}finally{if(nested!=null)nested.delete();if(nestedOut!=null)nestedOut.delete();}
    }
   }
   JobControl.check();if(r.changes()==prev)return false;
   if(apk){p.update("APK imzalanıyor",0,1);sign(tmp,dest);r.note("İmza doğrulandı; kurulum ve çalışma henüz doğrulanmadı.");}else if(!tmp.renameTo(dest))throw new IOException("Çıktı taşınamadı");
   JobControl.check();ok=true;return true;
  }finally{tmp.delete();if(!ok)dest.delete();}
 }
}