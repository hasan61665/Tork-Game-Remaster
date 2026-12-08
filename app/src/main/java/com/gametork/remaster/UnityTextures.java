package com.gametork.remaster;
import android.graphics.Bitmap;
import android.opengl.ETC1;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
/**
 * Conservative Unity serialized Texture2D editor. Only Android player assets,
 * known schema versions and self-contained RGB24/RGBA32/ARGB32/ETC1 images.
 * No external streams, atlas, mip chains, unknown formats or bundles are modified.
 */
final class UnityTextures {
 static final int MAX_FILE=64*1024*1024,MAX_OUT=96*1024*1024;
 static class Edited {byte[] bytes;int count,skipped;String version;Edited(byte[] b,int n,int s,String v){bytes=b;count=n;skipped=s;version=v;}}
 static int align(int x,int n){return (x+n-1)&-n;}
 static void require(boolean b,String msg)throws IOException{if(!b)throw new IOException(msg);}
 static void skip(ByteBuffer b,long n)throws IOException{require(n>=0&&n<=b.remaining(),"Unity veri sınırı");b.position(b.position()+(int)n);}
 static String cstr(ByteBuffer b)throws IOException{ByteArrayOutputStream o=new ByteArrayOutputStream();while(b.hasRemaining()){int x=b.get()&255;if(x==0)return o.toString("UTF-8");require(o.size()<128,"Unity sürüm metni");o.write(x);}throw new IOException("Unity sürüm metni yok");}
 static class Entry{int pointer,size,start,clazz;Entry(int p,int s,int a,int c){pointer=p;size=s;start=a;clazz=c;}}
 static Edited edit(byte[] source,Engine.Options opts,Upscale ai,Engine.Progress progress)throws Exception{
  require(source.length>=32&&source.length<=MAX_FILE,"Unity dosya boyutu sınırı");
  ByteBuffer h=ByteBuffer.wrap(source).order(ByteOrder.BIG_ENDIAN);
  int meta=h.getInt(),fileSize=h.getInt(),format=h.getInt(),offset=h.getInt();
  require(format>=17&&format<=22&&source[16]==0,"Unity serialized sürümü/endian desteklenmiyor");
  int header=20;
  if(format==22){meta=h.getInt(20);long sz=h.getLong(24),off=h.getLong(32);require(sz==source.length&&off<=source.length&&off>=48,"Unity 64 bit başlık");fileSize=(int)sz;offset=(int)off;header=48;}
  require(fileSize==source.length&&meta>0&&offset>=header&&offset<=source.length&&meta<=offset,"Unity başlık geçersiz");
  ByteBuffer b=ByteBuffer.wrap(source).order(ByteOrder.LITTLE_ENDIAN);b.position(header);b.limit(offset);
  String version=cstr(b);String[] v=version.split("\\.");require(v.length>=2,"Unity sürümü");int major=Integer.parseInt(v[0]),minor=Integer.parseInt(v[1]);
  require((major>=2017&&major<=2021)||(major==5&&minor>=5),"Unity "+version+" şeması desteklenmiyor");
  int platform=b.getInt();require(platform==13,"Yalnız Android Unity player dosyası");
  boolean tree=b.get()!=0;int types=b.getInt();require(types>=0&&types<=20000,"Unity type tablosu");
  int[] classes=new int[types];for(int i=0;i<types;i++){
   int clazz=b.getInt();classes[i]=clazz;skip(b,3);if(clazz==114)skip(b,16);skip(b,16);
   if(tree){int nodes=b.getInt(),str=b.getInt();require(nodes>=0&&str>=0,"Unity type tree");skip(b,(long)nodes*(format>=19?32:24)+str);if(format>=21){int deps=b.getInt();skip(b,4L*deps);}}
  }
  int count=b.getInt();require(count>=0&&count<=500000,"Unity nesne tablosu");ArrayList<Entry> entries=new ArrayList<>();
  boolean hasSprites=false;
  for(int i=0;i<count;i++){b.position(align(b.position(),4));b.getLong();int pointer=b.position();long rel=format>=22?b.getLong():Integer.toUnsignedLong(b.getInt());int size=b.getInt(),type=b.getInt();
   require(type>=0&&type<types&&size>=0&&rel>=0&&rel<=source.length-offset&&size<=source.length-offset-rel,"Unity nesne sınırı");
   int clazz=classes[type];if(clazz==213||clazz==687078895)hasSprites=true;if(clazz==28)entries.add(new Entry(pointer,size,(int)(offset+rel),clazz));
  }
  // Sprite rectangles are expressed in pixel coordinates. Do not resize a file containing sprite objects.
  if(hasSprites)return new Edited(null,0,entries.size(),version+" (Sprite/atlas korunuyor)");
  byte[] updatedHeader=source.clone();ByteBuffer patch=ByteBuffer.wrap(updatedHeader).order(ByteOrder.LITTLE_ENDIAN);
  ByteArrayOutputStream extra=new ByteArrayOutputStream();int changed=0,skipped=0;
  for(Entry e:entries){progress.update("Unity Texture2D "+(changed+skipped+1)+"/"+entries.size(),changed+skipped+1,entries.size());
   try{
    byte[] replacement=texture(source,e,major,minor,opts,ai);
    if(replacement==null){skipped++;continue;}
    int absolute=align(source.length+extra.size(),8);if((long)absolute+replacement.length>MAX_OUT){skipped++;continue;}
    while(source.length+extra.size()<absolute)extra.write(0);
    extra.write(replacement);if(format>=22){patch.putLong(e.pointer,absolute-offset);patch.putInt(e.pointer+8,replacement.length);}else{patch.putInt(e.pointer,absolute-offset);patch.putInt(e.pointer+4,replacement.length);}
    changed++;
   }catch(Exception|OutOfMemoryError ex){skipped++;}
  }
  if(changed==0)return new Edited(null,0,skipped,version);
  int size=source.length+extra.size();ByteBuffer big=ByteBuffer.wrap(updatedHeader).order(ByteOrder.BIG_ENDIAN);if(format>=22)big.putLong(24,size);else big.putInt(4,size);
  ByteArrayOutputStream out=new ByteArrayOutputStream(size);out.write(updatedHeader);extra.writeTo(out);return new Edited(out.toByteArray(),changed,skipped,version);
 }
 static byte[] texture(byte[] src,Entry e,int major,int minor,Engine.Options opts,Upscale ai)throws Exception{
  ByteBuffer b=ByteBuffer.wrap(src,e.start,e.size).slice().order(ByteOrder.LITTLE_ENDIAN);
  int nameSize=b.getInt();require(nameSize>=0&&nameSize<=4096&&nameSize<=b.remaining(),"Texture name");byte[] nameBytes=new byte[nameSize];b.get(nameBytes);String name=new String(nameBytes,StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);b.position(align(b.position(),4));
  if(name.matches(".*(atlas|sprite|font|normal|lightmap|mask|roughness|metallic|occlusion|lookup|lut|icon|ui_|particle|shadow|depth|alpha|bump).*"))return null;
  if(major>=2017){skip(b,4);skip(b,1);if(major>=2020)skip(b,1);b.position(align(b.position(),4));}
  int dimPos=b.position(),w=b.getInt(),h=b.getInt(),complete=b.getInt();
  if(major>=2020){int stripped=b.getInt();if(stripped!=0)return null;}
  int formatPos=b.position(),fmt=b.getInt(),mips=b.getInt();if(mips!=1||w<32||h<32||w>2048||h>2048||(long)w*h>1048576||Math.max(w,h)>=opts.limit)return null;
  if(fmt!=3&&fmt!=4&&fmt!=5&&fmt!=34)return null;
  skip(b,1);if(major>=2020)skip(b,1);if(major>=2020||(major==2019&&minor>=3))skip(b,1);
  boolean streaming=major>=2019||(major==2018&&minor>=2);
  if(streaming&&b.get()!=0)return null;b.position(align(b.position(),4));if(streaming)skip(b,4);
  int images=b.getInt(),dimension=b.getInt();if(images!=1||dimension!=2)return null;
  skip(b,major>=2017?24:16);int lightmap=b.getInt();if(lightmap!=0)return null;b.getInt();
  if(major>=2020&&(major>2020||minor>=2)){int blob=b.getInt();if(blob!=0)return null;b.position(align(b.position(),4));}
  int lenPos=b.position(),n=b.getInt(),pixelPos=b.position();
  int expected=fmt==34?ETC1.getEncodedDataSize(w,h):w*h*(fmt==3?3:4);
  if(n!=expected||complete!=n||n>b.remaining())return null;
  byte[] data=new byte[n];b.get(data);
  // For supported versions, the inline payload is followed by a zeroed StreamingInfo.
  int remaining=b.remaining(),streamBytes=major>=2020?16:12;if(remaining!=streamBytes)return null;
  while(b.hasRemaining())if(b.get()!=0)return null;
  int target=Math.min(opts.limit,Math.max(w,h)*2),nw=Math.round(w*(float)target/Math.max(w,h)),nh=Math.round(h*(float)target/Math.max(w,h));
  if((long)nw*nh>4194304)return null;
  Bitmap original=decode(data,w,h,fmt),scaled=null;
  try{scaled=ai==null?Bitmap.createScaledBitmap(original,nw,nh,true):ai.run(original,nw,nh);
   byte[] encoded=encode(scaled,fmt);byte[] out=new byte[lenPos+4+encoded.length+streamBytes];
   System.arraycopy(src,e.start,out,0,pixelPos);System.arraycopy(encoded,0,out,pixelPos,encoded.length);
   ByteBuffer p=ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN);p.putInt(dimPos,nw);p.putInt(dimPos+4,nh);p.putInt(dimPos+8,encoded.length);p.putInt(formatPos,fmt);p.putInt(lenPos,encoded.length);
   return out;
  }finally{if(scaled!=null&&scaled!=original)scaled.recycle();original.recycle();}
 }
 static Bitmap decode(byte[] data,int w,int h,int fmt){
  if(fmt==34){ByteBuffer in=ByteBuffer.allocateDirect(data.length);in.put(data).rewind();ByteBuffer decoded=ByteBuffer.allocateDirect(w*h*3);ETC1.decodeImage(in,decoded,w,h,3,w*3);data=new byte[w*h*3];decoded.rewind();decoded.get(data);fmt=3;}
  int[] colors=new int[w*h];for(int i=0,j=0;i<colors.length;i++){int r,g,b,a=255;if(fmt==5)a=data[j++]&255;r=data[j++]&255;g=data[j++]&255;b=data[j++]&255;if(fmt==4)a=data[j++]&255;colors[i]=(a<<24)|(r<<16)|(g<<8)|b;}
  return Bitmap.createBitmap(colors,w,h,Bitmap.Config.ARGB_8888);
 }
 static byte[] encode(Bitmap bitmap,int fmt){int w=bitmap.getWidth(),h=bitmap.getHeight();int[] colors=new int[w*h];bitmap.getPixels(colors,0,w,0,0,w,h);int stride=fmt==34||fmt==3?3:4;byte[] pixels=new byte[colors.length*stride];
  for(int i=0,j=0;i<colors.length;i++){int c=colors[i];if(fmt==5)pixels[j++]=(byte)(c>>>24);pixels[j++]=(byte)(c>>>16);pixels[j++]=(byte)(c>>>8);pixels[j++]=(byte)c;if(fmt==4)pixels[j++]=(byte)(c>>>24);}
  if(fmt!=34)return pixels;
  ByteBuffer input=ByteBuffer.allocateDirect(pixels.length);input.put(pixels).rewind();ByteBuffer output=ByteBuffer.allocateDirect(ETC1.getEncodedDataSize(w,h));ETC1.encodeImage(input,w,h,3,w*3,output);byte[] compressed=new byte[output.capacity()];output.rewind();output.get(compressed);return compressed;
 }
}