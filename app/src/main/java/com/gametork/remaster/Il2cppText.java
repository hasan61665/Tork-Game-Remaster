package com.gametork.remaster;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
final class Il2cppText {
 static class Result{byte[] bytes;int count;Result(byte[] b,int c){bytes=b;count=c;}}
 // Exact, manually reviewed user-facing strings only. Never translate identifiers.
 static final Map<String,String> TR=new LinkedHashMap<>();
 static{
 // Exact UI labels only; leave arbitrary literals and identifiers untouched.
 TR.put("Play","Oyna");TR.put("New Game","Yeni Oyun");TR.put("Continue","Devam Et");TR.put("Settings","Ayarlar");TR.put("Options","Seçenekler");TR.put("Main Menu","Ana Menü");TR.put("Pause","Duraklat");TR.put("Resume","Devam Et");TR.put("Exit Game","Oyundan Çık");TR.put("Quit Game","Oyundan Çık");TR.put("Game Over","Oyun Bitti");TR.put("Mission Complete","Görev Tamamlandı");TR.put("Mission Failed","Görev Başarısız");TR.put("Loading...","Yükleniyor...");TR.put("Are you sure?","Emin misin?");TR.put("Retry","Tekrar Dene");TR.put("Inventory","Envanter");TR.put("Achievements","Başarılar");
 TR.put("Health prolongs life","Sağlık yaşam süresini uzatır");
 TR.put("Constitution increases health","Dayanıklılık sağlığı artırır");
 TR.put("Go, find the horse in the scene!","Git ve bölgedeki atı bul!");
 TR.put("Big Blood Vial can be dropped from any people, and also sold in the store.","Büyük sağlık iksiri insanlardan düşebilir ve mağazada satılır.");
 TR.put("Blood Vial can be dropped from any people, and also sold in the store.","Sağlık iksiri insanlardan düşebilir ve mağazada satılır.");
 TR.put("Deer can be easily found in the Forest, whose skin can be used to expand your Big Blood Vial capacity.","Ormanda kolayca geyik bulabilirsin. Derileri büyük sağlık iksiri kapasiteni artırmak için kullanılabilir.");
 TR.put("Fox can be easily found outside the Town, whose skin can be used to expand your Blood Vial capacity.","Kasaba dışında kolayca tilki bulabilirsin. Derileri sağlık iksiri kapasiteni artırmak için kullanılabilir.");
 TR.put("Do not use blood vial","Sağlık iksiri kullanma");
 TR.put("No using blood vial","Sağlık iksiri kullanmak yasak");
 TR.put("Expand the capactiy to bring more Big Blood Vial.","Daha fazla büyük sağlık iksiri taşımak için kapasiteni artır.");
 TR.put("Expand the capactiy to bring more Blood Vial.","Daha fazla sağlık iksiri taşımak için kapasiteni artır.");
 }
 static Result translate(byte[] src)throws IOException{
  if(src.length<256||src.length>32*1024*1024)return new Result(null,0);
  ByteBuffer b=ByteBuffer.wrap(src).order(ByteOrder.LITTLE_ENDIAN);
  if(b.getInt(0)!=0xfab11baf||b.getInt(4)!=31)return new Result(null,0);
  int table=b.getInt(8),size=b.getInt(12),data=b.getInt(16),length=b.getInt(20);
  if(table<24||size<0||size%8!=0||table>src.length-size||data<0||length<0||data>src.length-length)throw new IOException("IL2CPP literal tablosu geçersiz");
  byte[] original=Arrays.copyOfRange(src,data,data+length);ByteArrayOutputStream strings=new ByteArrayOutputStream();strings.write(original);
  byte[] copy=src.clone();ByteBuffer patch=ByteBuffer.wrap(copy).order(ByteOrder.LITTLE_ENDIAN);int count=0;
  for(int i=0;i<size;i+=8){int n=b.getInt(table+i),off=b.getInt(table+i+4);if(n<0||off<0||off>length-n)throw new IOException("IL2CPP literal sınırı");String old=new String(original,off,n,StandardCharsets.UTF_8);String tr=TR.get(old);if(tr==null)continue;byte[] utf=tr.getBytes(StandardCharsets.UTF_8);patch.putInt(table+i,utf.length);patch.putInt(table+i+4,strings.size());strings.write(utf);count++;}
  if(count==0)return new Result(null,0);
  int end=(src.length+3)&~3;patch.putInt(16,end);patch.putInt(20,strings.size());
  ByteArrayOutputStream out=new ByteArrayOutputStream(end+strings.size());out.write(copy);while(out.size()<end)out.write(0);strings.writeTo(out);return new Result(out.toByteArray(),count);
 }
}