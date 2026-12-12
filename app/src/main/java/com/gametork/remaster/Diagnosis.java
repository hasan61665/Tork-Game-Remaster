package com.gametork.remaster;
import android.os.Build;
import android.system.Os;
import android.system.OsConstants;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.zip.*;
final class Diagnosis {
 final Set<String> abis=new TreeSet<>();String motor="Bilinmiyor";int specialCount,images,oldAlign;long pageSize=4096;
 static boolean special(String n){n=Engine.lower(n);return n.endsWith(".xxx")||n.endsWith(".upk")||n.endsWith(".tfc")||n.endsWith(".u")||n.endsWith(".pcc")||n.endsWith(".pak")||n.endsWith(".assets")||n.endsWith(".bundle")||n.endsWith(".txd")||n.endsWith(".dat")||n.endsWith(".resource")||n.endsWith(".pck");}
 static Diagnosis scan(File f)throws IOException{
  Diagnosis d=new Diagnosis();try{d.pageSize=Os.sysconf(OsConstants._SC_PAGESIZE);}catch(Exception ignored){}
  if(HtmlGraphics.isHtml(f.getName())){d.motor="HTML5 (gömülü raster görseller işlem sırasında taranır)";return d;}
  try(ZipFile z=new ZipFile(f)){Enumeration<? extends ZipEntry> es=z.entries();while(es.hasMoreElements()){
   ZipEntry e=es.nextElement();if(e.isDirectory())continue;String n=Engine.lower(e.getName());
   if(n.contains("libunrealengine3.so"))d.motor="Unreal Engine 3";else if(n.contains("libue4.so"))d.motor="Unreal Engine 4";else if(n.contains("libunreal.so"))d.motor="Unreal Engine";else if(n.contains("libunity.so"))d.motor="Unity";else if(n.contains("libgodot"))d.motor="Godot";else if(n.contains("libgtasa.so"))d.motor="RenderWare";
   if(n.startsWith("lib/")&&n.endsWith(".so")){String[] parts=n.split("/");if(parts.length>=3){d.abis.add(parts[1]);try(InputStream in=z.getInputStream(e)){byte[] buf=new byte[65536];int pos=0,k;while(pos<buf.length&&(k=in.read(buf,pos,buf.length-pos))>0)pos+=k;if(oldElf(buf,pos))d.oldAlign++;}catch(Exception ignored){}}}
   if(Engine.image(n)&&(!Engine.lower(f.getName()).endsWith(".apk")||n.startsWith("assets/")))d.images++;
   if(special(n))d.specialCount++;
  }}return d;
 }
 static boolean oldElf(byte[] a,int len){if(len<64||a[0]!=127||a[1]!=69||a[2]!=76||a[3]!=70||a[5]!=1)return false;ByteBuffer b=ByteBuffer.wrap(a).order(ByteOrder.LITTLE_ENDIAN);boolean x64=a[4]==2;if(!x64&&a[4]!=1)return false;long offset=x64?b.getLong(32):Integer.toUnsignedLong(b.getInt(28));int stride=b.getShort(x64?54:42)&65535,count=b.getShort(x64?56:44)&65535;if(offset<0||stride<(x64?56:32)||offset>len||(long)stride*count>len-offset)return false;for(int i=0;i<count;i++){int p=(int)(offset+(long)i*stride);if(b.getInt(p)==1){long align=x64?b.getLong(p+48):Integer.toUnsignedLong(b.getInt(p+28));if(align<16384)return true;}}return false;}
 boolean abiMismatch(){return !abis.isEmpty()&&Collections.disjoint(abis,Arrays.asList(Build.SUPPORTED_ABIS));}
 String summary(){return "Motor: "+motor+"\nCihaz ABI: "+Arrays.toString(Build.SUPPORTED_ABIS)+"\nAPK ABI: "+abis+"\nCihaz bellek sayfası: "+pageSize+" bayt\n"+(abiMismatch()?"ENGEL: APK mimarisi cihazla eşleşmiyor. SDK yükseltme bunu çözmez.\n":"")+(oldAlign>0?oldAlign+" kütüphanede 16 KB altı ELF hizalaması. 16 KB cihazda risk.\n":"")+"İşlenebilir görseller: "+images+"\nÖzel kaynaklar (işlenmez): "+specialCount;}
}