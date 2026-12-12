package com.gametork.remaster;

import android.graphics.*;
import android.os.Build;
import android.util.Base64;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Arrays;

// Stream the original bytes; never execute or reserialize HTML/JavaScript.
final class HtmlGraphics {
 static final int MAX_ENCODED=8*1024*1024;
 static final long MAX_PIXELS=2_000_000L;
 static boolean isHtml(String name){String n=Engine.lower(name);return n.endsWith(".html")||n.endsWith(".htm");}
 static boolean b64(int c){return c>='A'&&c<='Z'||c>='a'&&c<='z'||c>='0'&&c<='9'||c=='+'||c=='/'||c=='=';}
 static boolean end(int c){return c==-1||c=='"'||c=='\''||c==')'||c==96||c=='>';}
 static byte[] enhance(byte[] bytes,String type,Engine.Options opts,Upscale ai)throws Exception{
  BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
  BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
  int w=bounds.outWidth,h=bounds.outHeight;
  if(w<32||h<32||Math.max(w,h)>Math.min(opts.limit,2048)||(long)w*h>MAX_PIXELS||!("image/"+type).equals(bounds.outMimeType))return null;
  Bitmap src=BitmapFactory.decodeByteArray(bytes,0,bytes.length),dst=null;
  if(src==null)return null;
  try{
   // Keep sprite coordinates, texture dimensions, and transparent images intact.
   if(!Engine.opaque(src))return null;
   dst=ai.run(src,w,h);
   if(!Engine.validTexture(src,dst)||dst.getWidth()!=w||dst.getHeight()!=h)return null;
   ByteArrayOutputStream out=new ByteArrayOutputStream();
   Bitmap.CompressFormat format=type.equals("png")?Bitmap.CompressFormat.PNG:type.equals("jpeg")?Bitmap.CompressFormat.JPEG:Build.VERSION.SDK_INT>=30?Bitmap.CompressFormat.WEBP_LOSSLESS:Bitmap.CompressFormat.WEBP;
   if(!dst.compress(format,95,out))return null;
   return out.toByteArray();
  }finally{if(dst!=null&&dst!=src)dst.recycle();src.recycle();}
 }
 static int rewrite(InputStream raw,OutputStream rawOut,Engine.Options opts,Upscale ai,Engine.Result result,Engine.Progress progress)throws Exception{
  if(ai==null)throw new IOException("HTML iyileştirme için çalışan ONNX modeli gerekli.");
  int changed=0,seen=0;long offset=0;
  PushbackInputStream in=new PushbackInputStream(new BufferedInputStream(raw,65536),64);
  BufferedOutputStream out=new BufferedOutputStream(rawOut,65536);
  byte[] context=new byte[128];int contextPos=0,contextSize=0;
  int c;
  while((c=in.read())!=-1){
   if((++offset&65535)==0)JobControl.check();
   if(c!='d'&&c!='D'){out.write(c);context[contextPos++%128]=(byte)c;contextSize=Math.min(128,contextSize+1);continue;}
   byte[] head=new byte[40];head[0]=(byte)c;int n=1;
   // Match a short known prefix, stopping early for normal source code.
   String expected="data:image/";
   while(n<expected.length()){
    int b=in.read();if(b<0)break;head[n++]=(byte)b;
    if(Character.toLowerCase((char)b)!=expected.charAt(n-1))break;
   }
   String prefix=new String(head,0,n,StandardCharsets.US_ASCII).toLowerCase(Locale.ROOT);
   if(prefix.equals(expected)){
    while(n<head.length){int b=in.read();if(b<0)break;head[n++]=(byte)b;if(b==','||b=='"'||b=='\''||b==' '||b=='\n'||b=='\r')break;}
    prefix=new String(head,0,n,StandardCharsets.US_ASCII).toLowerCase(Locale.ROOT);
   }
   String type=prefix.equals("data:image/png;base64,")?"png":prefix.equals("data:image/jpeg;base64,")?"jpeg":prefix.equals("data:image/webp;base64,")?"webp":null;
   if(type==null){if(n>1)in.unread(head,1,n-1);out.write(c);context[contextPos++%128]=(byte)c;contextSize=Math.min(128,contextSize+1);continue;}
   seen++;JobControl.check();
   StringBuilder nearby=new StringBuilder();
   for(int k=0;k<contextSize;k++)nearby.append((char)(context[(contextPos-contextSize+k)&127]&255));
   boolean protect=Engine.protectedTexture(nearby.toString());
   ByteArrayOutputStream encoded=new ByteArrayOutputStream(8192);
   boolean oversized=false;int b;
   while((b=in.read())!=-1&&b64(b)){
    if((++offset&65535)==0)JobControl.check();
    if(!oversized&&encoded.size()>=MAX_ENCODED){out.write(head,0,n);encoded.writeTo(out);encoded.reset();oversized=true;}
    if(oversized)out.write(b);else encoded.write(b);
   }
   if(b!=-1)in.unread(b);
   if(oversized){result.skipped++;contextSize=0;continue;}
   byte[] replacement=null;
   if(!protect&&end(b)&&encoded.size()>=64){
    try{
     progress.update("HTML • gömülü görsel "+seen,0,0);
     byte[] original=Base64.decode(encoded.toByteArray(),Base64.NO_WRAP);
     byte[] improved=enhance(original,type,opts,ai);
     if(improved!=null&&!Arrays.equals(original,improved))replacement=Base64.encode(improved,Base64.NO_WRAP);
    }catch(Exception|OutOfMemoryError ex){JobControl.check();result.note("HTML görsel "+seen+" korundu: "+ex.getMessage());}
   }
   out.write(head,0,n);
   if(replacement!=null){out.write(replacement);changed++;}else{encoded.writeTo(out);result.skipped++;}
   contextSize=0;
  }
  out.flush();JobControl.check();
  result.note("HTML: "+seen+" gömülü PNG/JPEG/WebP bulundu; "+changed+" görsel AI ile işlendi. Boyutlar korundu; oyun testi yapılmadı.");
  return changed;
 }
 static int file(File source,File dest,Engine.Options opts,Upscale ai,Engine.Result result,Engine.Progress progress)throws Exception{
  boolean ok=false;
  try{
   int count;
   try(InputStream in=new FileInputStream(source);OutputStream out=new FileOutputStream(dest)){count=rewrite(in,out,opts,ai,result,progress);}
   ok=count>0;return count;
  }finally{if(!ok)dest.delete();}
 }
}
