package com.gametork.remaster;
import java.io.*;
import java.nio.*;
import java.util.zip.*;
final class SplitManifest{
 static final class Info { String pkg="",split=""; int version=0,major=0; long versionCode(){return ((long)major<<32)|Integer.toUnsignedLong(version);} }
 static Info read(File f)throws IOException{
  try(ZipFile z=new ZipFile(f)){ZipEntry e=z.getEntry("AndroidManifest.xml");if(e==null)throw new IOException("Manifest yok");byte[] a;try(InputStream in=z.getInputStream(e)){a=Engine.read(in,4*1024*1024);}
   ByteBuffer b=ByteBuffer.wrap(a).order(ByteOrder.LITTLE_ENDIAN);if(a.length<8||(b.getShort(0)&65535)!=3)throw new IOException("AXML geçersiz");
   String[] strings=null;int p=b.getShort(2)&65535;
   while(p<=a.length-8){int type=b.getShort(p)&65535,head=b.getShort(p+2)&65535,size=b.getInt(p+4);if(head<8||size<head||size>a.length-p)throw new IOException("AXML sınırı");
    if(type==1){int count=b.getInt(p+8),flags=b.getInt(p+16),start=b.getInt(p+20);if(count<0||count>100000||head+4L*count>size||start<0||start>size)throw new IOException("String pool");strings=new String[count];for(int i=0;i<count;i++){int o=b.getInt(p+head+4*i);if(o<0||o>=size-start)throw new IOException("String offset");int q=p+start+o;if((flags&256)!=0){q+=((a[q]&128)!=0?2:1);int len=a[q++]&255;if((len&128)!=0)len=((len&127)<<8)|(a[q++]&255);if(len>p+size-q)throw new IOException("String size");strings[i]=new String(a,q,len,java.nio.charset.StandardCharsets.UTF_8);}else{int len=b.getShort(q)&65535;q+=2;if((len&32768)!=0){len=((len&32767)<<16)|(b.getShort(q)&65535);q+=2;}if(len<0||2L*len>p+size-q)throw new IOException("String size");strings[i]=new String(a,q,len*2,java.nio.charset.StandardCharsets.UTF_16LE);}}}
    if(type==0x0102&&strings!=null&&head>=16&&size>=head+20){int ext=p+head,idx=b.getInt(ext+4);if(idx<0||idx>=strings.length||!strings[idx].equals("manifest"))throw new IOException("Manifest root");int start=b.getShort(ext+8)&65535,stride=b.getShort(ext+10)&65535,count=b.getShort(ext+12)&65535;if(stride<20||start<20||start+(long)stride*count>size-head)throw new IOException("Attribute bounds");Info info=new Info();for(int i=0;i<count;i++){int pos=ext+start+i*stride,n=b.getInt(pos+4),raw=b.getInt(pos+8),kind=b.get(pos+15)&255,value=b.getInt(pos+16);if(n<0||n>=strings.length)continue;String key=strings[n],val=raw>=0&&raw<strings.length?strings[raw]:kind==3&&value>=0&&value<strings.length?strings[value]:"";if(key.equals("package"))info.pkg=val;else if(key.equals("split"))info.split=val;else if(key.equals("versionCode"))info.version=kind==16||kind==17?value:Integer.decode(val);else if(key.equals("versionCodeMajor"))info.major=kind==16||kind==17?value:Integer.decode(val);}if(info.pkg.isEmpty())throw new IOException("Paket adı yok");return info;}
    p+=size;
   }throw new IOException("Manifest root missing");
  }catch(IndexOutOfBoundsException ex){throw new IOException("AXML bozuk",ex);}
 }
}