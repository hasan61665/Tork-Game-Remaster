package com.gametork.remaster;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;
import android.graphics.*;
final class ObbInspector {
 static final long MAX=8L*1024*1024*1024;
 static class Report {
  int packages,caches,dds,png,unknown,archives,failed,exported;long bytes;
  StringBuilder detail=new StringBuilder();
  void note(String n){if(detail.length()<200000)detail.append(n).append('\n');}
  String summary(){return "Taranan arşiv: "+archives+"\nUnreal paketleri: "+packages+"\nDoku önbellekleri: "+caches+"\nDDS: "+dds+"\nStandart görseller: "+png+"\nDiğer: "+unknown+"\nOkunamayan: "+failed+"\nDışa aktarılan PNG: "+exported+"\nKaynak paketlere geri yazma yapılmadı.";}
 }
 static byte[] header(InputStream in,int max)throws IOException{byte[] b=new byte[max];int p=0,n;while(p<max&&(n=in.read(b,p,max-p))>0)p+=n;return Arrays.copyOf(b,p);}
 static int i32(byte[] b,int p){return (b[p]&255)|((b[p+1]&255)<<8)|((b[p+2]&255)<<16)|((b[p+3]&255)<<24);}
 static String kind(String n,byte[] b){
  n=Engine.lower(n);if(b.length>=4){int magic=i32(b,0);if(magic==0x9e2a83c1||magic==0xc1832a9e)return "Unreal paket";if(magic==0x20534444)return "DDS";if(magic==0x04034b50||magic==0x06054b50||magic==0x08074b50)return "ZIP";}
  if(n.endsWith(".tfc"))return "TFC";if(n.endsWith(".xxx")||n.endsWith(".upk")||n.endsWith(".u")||n.endsWith(".umap")||n.endsWith(".pcc"))return "Unreal aday";
  if(Engine.image(n))return "Görsel";return "Diğer";
 }
 static boolean isZip(File f)throws IOException{try(InputStream in=new FileInputStream(f)){return kind(f.getName(),header(in,16)).equals("ZIP");}}
 static void inspect(File f,String path,File work,ZipOutputStream images,Upscale ai,int limit,Report r,Engine.Progress progress,int depth)throws Exception{
  if(depth>4){r.failed++;r.note("Katman sınırı: "+path);return;}
  if(!isZip(f)){try(InputStream in=new FileInputStream(f)){String k=kind(path,header(in,128));record(k,path,f.length(),r);if(k.equals("DDS")&&images!=null){try(InputStream d=new FileInputStream(f)){exportDds(d,path,images,ai,limit,r);}}}return;}
  r.archives++;
  try(ZipFile z=new ZipFile(f)){Enumeration<? extends ZipEntry> entries=z.entries();int done=0;while(entries.hasMoreElements()){
   ZipEntry e=entries.nextElement();progress.update(e.getName(),++done,z.size());if(e.isDirectory())continue;String n=path+"/"+e.getName();byte[] h;try(InputStream in=z.getInputStream(e)){h=header(in,128);}catch(IOException ex){r.failed++;r.note("Okunamadı: "+n);continue;}
   String k=kind(e.getName(),h);if(k.equals("ZIP")){
    if(depth>=4||e.getSize()<0||e.getSize()>MAX||work.getUsableSpace()<e.getSize()+64L*1024*1024){r.failed++;r.note("İç arşiv disk/katman sınırı: "+n);continue;}
    File tmp=File.createTempFile("obb-",".zip",work);try{try(InputStream in=z.getInputStream(e);OutputStream out=new BufferedOutputStream(new FileOutputStream(tmp))){Engine.copy(in,out);}inspect(tmp,n,work,images,ai,limit,r,progress,depth+1);}catch(Exception ex){r.failed++;r.note("İç arşiv hatası: "+n+" : "+ex.getMessage());}finally{tmp.delete();}
   }else{record(k,n,e.getSize(),r);if(k.equals("DDS")&&images!=null){try(InputStream in=z.getInputStream(e)){exportDds(in,n,images,ai,limit,r);}catch(Exception|OutOfMemoryError ex){r.failed++;r.note("DDS atlandı: "+n+" : "+ex.getMessage());}}}
  }}
 }
 static void record(String k,String path,long size,Report r){switch(k){case "Unreal paket":case "Unreal aday":r.packages++;break;case "TFC":r.caches++;break;case "DDS":r.dds++;break;case "Görsel":r.png++;break;default:r.unknown++;}r.note(k+" | "+size+" | "+path);}
 static void exportDds(InputStream in,String name,ZipOutputStream out,Upscale ai,int limit,Report r)throws Exception{
  byte[] h=header(in,128);if(h.length!=128||i32(h,0)!=0x20534444||i32(h,4)!=124||i32(h,76)!=32)throw new IOException("DDS başlığı");
  int w=i32(h,16),height=i32(h,12),four=i32(h,84);boolean bc3=four==0x35545844;
  if(four!=0x31545844&&!bc3)throw new IOException("Yalnız DXT1 ve DXT5");
  if((i32(h,112)&0x0020fe00)!=0||w<1||height<1||w>4096||height>4096||(long)w*height>4194304)throw new IOException("DDS boyut/katman sınırı");
  int[] pixels=new int[w*height];byte[] block=new byte[bc3?16:8];DataInputStream d=new DataInputStream(in);int[] colors=new int[4],alpha=new int[8];
  for(int y=0;y<height;y+=4)for(int x=0;x<w;x+=4){d.readFully(block);int off=bc3?8:0;int c0=(block[off]&255)|((block[off+1]&255)<<8),c1=(block[off+2]&255)|((block[off+3]&255)<<8);colors[0]=rgb(c0);colors[1]=rgb(c1);colors[2]=mix(colors[0],colors[1],bc3||c0>c1?2:1,bc3||c0>c1?3:2);colors[3]=bc3||c0>c1?mix(colors[0],colors[1],1,3):0;
   long ab=0;if(bc3){alpha[0]=block[0]&255;alpha[1]=block[1]&255;for(int j=2;j<8;j++)alpha[j]=alpha[0]>alpha[1]?((8-j)*alpha[0]+(j-1)*alpha[1])/7:j<6?((6-j)*alpha[0]+(j-1)*alpha[1])/5:j==6?0:255;for(int j=0;j<6;j++)ab|=(long)(block[2+j]&255)<<(8*j);}
   int bits=i32(block,off+4);for(int j=0;j<16;j++){int px=x+j%4,py=y+j/4;if(px<w&&py<height){int c=colors[(bits>>>(2*j))&3];if(bc3)c=(c&0xffffff)|(alpha[(int)((ab>>>(3*j))&7)]<<24);pixels[py*w+px]=c;}}
  }
  Bitmap src=Bitmap.createBitmap(pixels,w,height,Bitmap.Config.ARGB_8888),dst=null;try{
   int longest=Math.max(w,height),target=Math.min(limit,longest*2);if(ai!=null&&target>longest){int nw=Math.max(1,Math.round(w*(float)target/longest)),nh=Math.max(1,Math.round(height*(float)target/longest));if((long)nw*nh<=17000000)dst=ai.run(src,nw,nh);}
   String safe=name.replaceAll("[^a-zA-Z0-9._-]","_");if(safe.length()>150)safe=safe.substring(safe.length()-150);out.putNextEntry(new ZipEntry("textures/"+(++r.exported)+"-"+safe+".png"));try{if(!(dst==null?src:dst).compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("PNG yazılamadı");}finally{out.closeEntry();}
  }finally{if(dst!=null&&dst!=src)dst.recycle();src.recycle();}
 }
 static int rgb(int v){int r=(v>>11)&31,g=(v>>5)&63,b=v&31;return 0xff000000|((r*255/31)<<16)|((g*255/63)<<8)|(b*255/31);}
 static int mix(int a,int b,int weight,int denom){int r=(((a>>16)&255)*weight+((b>>16)&255)*(denom-weight))/denom,g=(((a>>8)&255)*weight+((b>>8)&255)*(denom-weight))/denom,bl=((a&255)*weight+(b&255)*(denom-weight))/denom;return 0xff000000|(r<<16)|(g<<8)|bl;}
 static Report run(List<File> files,File dir,File output,File model,int limit,boolean extract,Engine.Progress progress)throws Exception{
  Report r=new Report();boolean ok=false;try(Upscale ai=model==null?null:new Upscale(model);ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(output)))){for(File f:files){try{inspect(f,f.getName(),dir,extract?out:null,ai,limit,r,progress,0);}catch(Exception|OutOfMemoryError ex){r.failed++;r.note(f.getName()+" : "+ex.getMessage());}}
   out.putNextEntry(new ZipEntry("OBB-raporu.txt"));out.write((r.summary()+"\n\n"+r.detail).getBytes(StandardCharsets.UTF_8));out.closeEntry();ok=true;return r;
  }finally{if(!ok)output.delete();}
 }
}