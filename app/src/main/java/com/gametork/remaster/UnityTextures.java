package com.gametork.remaster;
import android.graphics.Bitmap;
import android.opengl.ETC1;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
/**
 * Conservative Unity serialized Texture2D editor. Only Android player assets,
 * known schema versions and self-contained RGB24/RGBA32/ARGB32/ETC1 images.
 * Matching resource sidecars and mip chains are handled; atlas, unknown formats and bundles are skipped.
 */
final class UnityTextures {
 static final int MAX_FILE=64*1024*1024,MAX_OUT=96*1024*1024;
 static class Edited {byte[] bytes;int count,skipped,strings;String version;Edited(byte[] b,int n,int s,String v){bytes=b;count=n;skipped=s;version=v;}}
 static int align(int x,int n){return (x+n-1)&-n;}
 static void require(boolean b,String msg)throws IOException{if(!b)throw new IOException(msg);}
 static void skip(ByteBuffer b,long n)throws IOException{require(n>=0&&n<=b.remaining(),"Unity veri sınırı");b.position(b.position()+(int)n);}
 static String cstr(ByteBuffer b)throws IOException{ByteArrayOutputStream o=new ByteArrayOutputStream();while(b.hasRemaining()){int x=b.get()&255;if(x==0)return o.toString("UTF-8");require(o.size()<128,"Unity sürüm metni");o.write(x);}throw new IOException("Unity sürüm metni yok");}
 static class Entry{int pointer,size,start,clazz;Entry(int p,int s,int a,int c){pointer=p;size=s;start=a;clazz=c;}}
 static Edited edit(byte[] source,Engine.Options opts,Upscale ai,Engine.Progress progress,ZipFile archive,String assetName,com.google.mlkit.nl.translate.Translator tr,Map<String,String> cache)throws Exception{
  require(source.length>=32&&source.length<=MAX_FILE,"Unity dosya boyutu sınırı");
  ByteBuffer h=ByteBuffer.wrap(source).order(ByteOrder.BIG_ENDIAN);
  int meta=h.getInt(),fileSize=h.getInt(),format=h.getInt(),offset=h.getInt();
  require(format>=17&&format<=22&&source[16]==0,"Unity serialized sürümü/endian desteklenmiyor");
  int header=20;
  if(format==22){meta=h.getInt(20);long sz=h.getLong(24),off=h.getLong(32);require(sz==source.length&&off<=source.length&&off>=48,"Unity 64 bit başlık");fileSize=(int)sz;offset=(int)off;header=48;}
  require(fileSize==source.length&&meta>0&&offset>=header&&offset<=source.length&&meta<=offset,"Unity başlık geçersiz");
  ByteBuffer b=ByteBuffer.wrap(source).order(ByteOrder.LITTLE_ENDIAN);b.position(header);b.limit(offset);
  String version=cstr(b);String[] v=version.split("\\.");require(v.length>=2,"Unity sürümü");int major=Integer.parseInt(v[0]),minor=Integer.parseInt(v[1]);
  require((major>=2017&&major<=2022)||(major==5&&minor>=5),"Unity "+version+" şeması desteklenmiyor");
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
   int clazz=classes[type];if(clazz==213||clazz==687078895)hasSprites=true;if((clazz==28&&opts.images)||(clazz==49&&opts.translate&&tr!=null))entries.add(new Entry(pointer,size,(int)(offset+rel),clazz));
  }
  // Sprite rectangles are expressed in pixel coordinates. Do not resize a file containing sprite objects.
  
  byte[] updatedHeader=source.clone();ByteBuffer patch=ByteBuffer.wrap(updatedHeader).order(ByteOrder.LITTLE_ENDIAN);
  ByteArrayOutputStream extra=new ByteArrayOutputStream();int changed=0,skipped=0,strings=0;
  int processed=0;for(Entry e:entries){JobControl.check();progress.update("Unity kaynakları • "+assetName+" • nesne "+(processed+1)+"/"+entries.size(),processed++,entries.size());
   try{
    byte[] replacement;int textCount=0;if(e.clazz==49){UnityText.Edit t=UnityText.translate(source,e.start,e.size,tr,cache);replacement=t.bytes;textCount=t.count;}else{if(hasSprites){skipped++;continue;}replacement=texture(source,e,major,minor,opts,ai,archive,assetName);}
    if(replacement==null){skipped++;continue;}
    int absolute=align(source.length+extra.size(),8);if((long)absolute+replacement.length>MAX_OUT){skipped++;continue;}
    while(source.length+extra.size()<absolute)extra.write(0);
    extra.write(replacement);if(format>=22){patch.putLong(e.pointer,absolute-offset);patch.putInt(e.pointer+8,replacement.length);}else{patch.putInt(e.pointer,absolute-offset);patch.putInt(e.pointer+4,replacement.length);}
    if(e.clazz==49)strings+=textCount;else changed++;
   }catch(Exception|OutOfMemoryError ex){JobControl.check();skipped++;}
  }
  JobControl.check();if(changed==0&&strings==0)return new Edited(null,0,skipped,version);
  int size=source.length+extra.size();ByteBuffer big=ByteBuffer.wrap(updatedHeader).order(ByteOrder.BIG_ENDIAN);if(format>=22)big.putLong(24,size);else big.putInt(4,size);
  ByteArrayOutputStream out=new ByteArrayOutputStream(size);out.write(updatedHeader);extra.writeTo(out);Edited edited=new Edited(out.toByteArray(),changed,skipped,version);edited.strings=strings;return edited;
 }
 static byte[] texture(byte[] src,Entry e,int major,int minor,Engine.Options opts,Upscale ai,ZipFile archive,String assetName)throws Exception{
  ByteBuffer b=ByteBuffer.wrap(src,e.start,e.size).slice().order(ByteOrder.LITTLE_ENDIAN);
  int nameSize=b.getInt();require(nameSize>=0&&nameSize<=4096&&nameSize<=b.remaining(),"Texture name");byte[] nameBytes=new byte[nameSize];b.get(nameBytes);String name=new String(nameBytes,StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);b.position(align(b.position(),4));
  if(name.matches(".*(atlas|sprite|font|normal|lightmap|mask|roughness|metallic|occlusion|lookup|lut|icon|ui_|particle|shadow|depth|alpha|bump).*"))return null;
  if(major>=2017){skip(b,4);skip(b,1);if(major>=2020)skip(b,1);b.position(align(b.position(),4));}
  int dimPos=b.position(),w=b.getInt(),h=b.getInt(),complete=b.getInt();
  if(major>=2020){int stripped=b.getInt();if(stripped!=0)return null;}
  int formatPos=b.position(),fmt=b.getInt(),mips=b.getInt();if(mips<1||mips>16||w<32||h<32||w>2048||h>2048||(long)w*h>1048576||Math.max(w,h)>=opts.limit)return null;
  if(fmt!=2&&fmt!=3&&fmt!=4&&fmt!=5&&fmt!=13&&fmt!=34)return null;
  skip(b,1);if(major>=2020)skip(b,1);if(major>=2020||(major==2019&&minor>=3))skip(b,1);
  if(major>=2022){b.position(align(b.position(),4));int group=b.getInt();if(group<0||group>4096)return null;skip(b,group);b.position(align(b.position(),4));}
  boolean streaming=major>=2019||(major==2018&&minor>=2);
  if(streaming&&b.get()!=0)return null;b.position(align(b.position(),4));if(streaming)skip(b,4);
  int images=b.getInt(),dimension=b.getInt();if(images!=1||dimension!=2)return null;
  skip(b,major>=2017?24:16);int lightmap=b.getInt();if(lightmap!=0)return null;b.getInt();
  if(major>=2020&&(major>2020||minor>=2)){int blob=b.getInt();if(blob!=0)return null;b.position(align(b.position(),4));}
  int lenPos=b.position(),n=b.getInt(),pixelPos=b.position();
  int topSize=levelSize(w,h,fmt),expected=0;int mw=w,mh=h;
  for(int i=0;i<mips;i++){expected+=levelSize(mw,mh,fmt);mw=Math.max(1,mw/2);mh=Math.max(1,mh/2);}
  if(complete!=expected||n<0||n>b.remaining())return null;
  byte[] data;
  int streamBytes=major>=2020?16:12;
  if(n==expected){
   data=new byte[topSize];b.get(data);skip(b,n-topSize);
   b.position(align(b.position(),4));if(b.remaining()!=streamBytes)return null;
   while(b.hasRemaining())if(b.get()!=0)return null;
  }else if(n==0){
   if(b.remaining()<streamBytes||archive==null)return null;
   long streamOffset=major>=2020?b.getLong():Integer.toUnsignedLong(b.getInt());
   long streamSize=Integer.toUnsignedLong(b.getInt());int pathLen=b.getInt();
   if(pathLen<=0||pathLen>4096||pathLen>b.remaining()||streamOffset<0||streamSize!=expected)return null;
   byte[] pathBytes=new byte[pathLen];b.get(pathBytes);String path=new String(pathBytes,StandardCharsets.UTF_8);
   b.position(align(b.position(),4));if(b.hasRemaining())return null;
   String basename=path.replace('\\','/');basename=basename.substring(basename.lastIndexOf('/')+1);if(basename.isEmpty()||basename.equals(".")||basename.equals(".."))return null;
   String parent=assetName.substring(0,assetName.lastIndexOf('/')+1);ZipEntry resource=archive.getEntry(parent+basename);
   if(resource==null||resource.isDirectory()||resource.getSize()<0||streamOffset>resource.getSize()||streamSize>resource.getSize()-streamOffset)return null;
   data=new byte[topSize];try(InputStream in=archive.getInputStream(resource)){long left=streamOffset;while(left>0){long k=in.skip(left);if(k>0)left-=k;else if(in.read()<0)throw new EOFException("Unity resource");else left--;}new DataInputStream(in).readFully(data);}
  }else return null;
  int target=Math.min(opts.limit,Math.max(w,h)*2),nw=Math.round(w*(float)target/Math.max(w,h)),nh=Math.round(h*(float)target/Math.max(w,h));
  if((long)nw*nh>4194304)return null;
  Bitmap original=decode(data,w,h,fmt),scaled=null;
  try{scaled=ai==null?Bitmap.createScaledBitmap(original,nw,nh,true):ai.run(original,nw,nh);
   ByteArrayOutputStream encoded=new ByteArrayOutputStream();Bitmap level=scaled;
   try{for(int i=0;i<mips;i++){encoded.write(encode(level,fmt));if(i+1<mips){Bitmap next=Bitmap.createScaledBitmap(level,Math.max(1,level.getWidth()/2),Math.max(1,level.getHeight()/2),true);if(level!=scaled&&level!=next)level.recycle();level=next;}}}finally{if(level!=scaled)level.recycle();}
   byte[] payload=encoded.toByteArray();
   byte[] out=new byte[align(lenPos+4+payload.length,4)+streamBytes];
   System.arraycopy(src,e.start,out,0,pixelPos);System.arraycopy(payload,0,out,pixelPos,payload.length);
   ByteBuffer p=ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN);p.putInt(dimPos,nw);p.putInt(dimPos+4,nh);p.putInt(dimPos+8,payload.length);p.putInt(formatPos,fmt);p.putInt(lenPos,payload.length);
   return out;
  }finally{if(scaled!=null&&scaled!=original)scaled.recycle();original.recycle();}
 }
 static int levelSize(int w,int h,int fmt){return fmt==34?ETC1.getEncodedDataSize(w,h):w*h*(fmt==2||fmt==13?2:fmt==3?3:4);}
 static Bitmap decode(byte[] data,int w,int h,int fmt){
  if(fmt==34){ByteBuffer in=ByteBuffer.allocateDirect(data.length);in.put(data).rewind();ByteBuffer decoded=ByteBuffer.allocateDirect(w*h*3);ETC1.decodeImage(in,decoded,w,h,3,w*3);data=new byte[w*h*3];decoded.rewind();decoded.get(data);fmt=3;}
  int[] colors=new int[w*h];if(fmt==2||fmt==13){for(int i=0;i<colors.length;i++){int v=(data[2*i]&255)|((data[2*i+1]&255)<<8);int a=fmt==2?(v>>>12)&15:v&15,r=fmt==2?(v>>>8)&15:(v>>>12)&15,g=fmt==2?(v>>>4)&15:(v>>>8)&15,b=fmt==2?v&15:(v>>>4)&15;colors[i]=(a*17<<24)|(r*17<<16)|(g*17<<8)|b*17;}return Bitmap.createBitmap(colors,w,h,Bitmap.Config.ARGB_8888);}
  for(int i=0,j=0;i<colors.length;i++){int r,g,b,a=255;if(fmt==5)a=data[j++]&255;r=data[j++]&255;g=data[j++]&255;b=data[j++]&255;if(fmt==4)a=data[j++]&255;colors[i]=(a<<24)|(r<<16)|(g<<8)|b;}
  return Bitmap.createBitmap(colors,w,h,Bitmap.Config.ARGB_8888);
 }
 static byte[] encode(Bitmap bitmap,int fmt){int w=bitmap.getWidth(),h=bitmap.getHeight();int[] colors=new int[w*h];bitmap.getPixels(colors,0,w,0,0,w,h);if(fmt==2||fmt==13){byte[] packed=new byte[colors.length*2];for(int i=0;i<colors.length;i++){int c=colors[i],a=(c>>>28)&15,r=(c>>>20)&15,g=(c>>>12)&15,b=(c>>>4)&15;int v=fmt==2?(a<<12)|(r<<8)|(g<<4)|b:(r<<12)|(g<<8)|(b<<4)|a;packed[2*i]=(byte)v;packed[2*i+1]=(byte)(v>>>8);}return packed;}
  int stride=fmt==34||fmt==3?3:4;byte[] pixels=new byte[colors.length*stride];
  for(int i=0,j=0;i<colors.length;i++){int c=colors[i];if(fmt==5)pixels[j++]=(byte)(c>>>24);pixels[j++]=(byte)(c>>>16);pixels[j++]=(byte)(c>>>8);pixels[j++]=(byte)c;if(fmt==4)pixels[j++]=(byte)(c>>>24);}
  if(fmt!=34)return pixels;
  ByteBuffer input=ByteBuffer.allocateDirect(pixels.length);input.put(pixels).rewind();ByteBuffer output=ByteBuffer.allocateDirect(ETC1.getEncodedDataSize(w,h));ETC1.encodeImage(input,w,h,3,w*3,output);byte[] compressed=new byte[output.capacity()];output.rewind();output.get(compressed);return compressed;
 }
}