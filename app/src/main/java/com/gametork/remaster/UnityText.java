package com.gametork.remaster;
import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.util.*;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.nl.translate.Translator;

final class UnityText {
 static final Set<String> ITEMS=new HashSet<>(Arrays.asList("clothes","bloods","goods","boxs","bullets"));
 static class Edit {byte[] bytes;int count;Edit(byte[] b,int c){bytes=b;count=c;}}
 static class Cell{String raw,value;Cell(String r,String v){raw=r;value=v;}}
 static class Row{List<Cell> cells=new ArrayList<>();String end="";}
 // CSV tokenizer preserves untouched cells, quotes and row endings.
 static List<Row> parse(String s)throws IOException{
  ArrayList<Row> rows=new ArrayList<>();Row row=new Row();int i=0;
  while(i<s.length()){
   int start=i;StringBuilder value=new StringBuilder();
   if(s.charAt(i)=='"'){i++;boolean closed=false;while(i<s.length()){char c=s.charAt(i++);if(c=='"'){if(i<s.length()&&s.charAt(i)=='"'){value.append('"');i++;}else{closed=true;break;}}else value.append(c);}if(!closed)throw new IOException("CSV quote");}
   else while(i<s.length()&&s.charAt(i)!=','&&s.charAt(i)!='\r'&&s.charAt(i)!='\n')value.append(s.charAt(i++));
   row.cells.add(new Cell(s.substring(start,i),value.toString()));
   if(i==s.length()){rows.add(row);break;}
   char c=s.charAt(i++);if(c==','){if(i==s.length()){row.cells.add(new Cell("",""));rows.add(row);}continue;}
   if(c!='\r'&&c!='\n')throw new IOException("CSV delimiter");if(c=='\r'&&i<s.length()&&s.charAt(i)=='\n'){i++;row.end="\r\n";}else row.end=String.valueOf(c);
   rows.add(row);row=new Row();
  }return rows;
 }
 static Edit translate(byte[] source,int start,int size,Translator tr,Map<String,String> cache)throws Exception{
  if(tr==null)return new Edit(null,0);
  ByteBuffer b=ByteBuffer.wrap(source,start,size).slice().order(ByteOrder.LITTLE_ENDIAN);
  int nl=b.getInt();if(nl<1||nl>4096||nl>b.remaining())return new Edit(null,0);
  byte[] nb=new byte[nl];b.get(nb);String name=new String(nb,StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);b.position((b.position()+3)&~3);
  int lenPos=b.position(),len=b.getInt();if(len<=0||len>1048576||len>b.remaining())return new Edit(null,0);
  byte[] raw=new byte[len];b.get(raw);if(b.remaining()>3)return new Edit(null,0);while(b.hasRemaining())if(b.get()!=0)return new Edit(null,0);
  if(!ITEMS.contains(name)&&!name.matches("(?i).*(locali[sz]ation|language|strings|messages|dialogue|dialog|quest|achievement|tutorial|subtitle|menu|item|mission|text|story).*"))return new Edit(null,0);
  Edit translated=csv(raw,name,tr,cache);if(translated.bytes==null)return translated;
  byte[] payload=translated.bytes;
  byte[] result=new byte[(lenPos+4+payload.length+3)&~3];System.arraycopy(source,start,result,0,lenPos);ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN).putInt(lenPos,payload.length);System.arraycopy(payload,0,result,lenPos+4,payload.length);return new Edit(result,translated.count);
 }
 static Edit csv(byte[] raw,String name,Translator tr,Map<String,String> cache)throws Exception{
  String csv=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(raw)).toString();
  boolean bom=csv.startsWith("\ufeff");if(bom)csv=csv.substring(1);List<Row> rows=parse(csv);if(rows.size()<2)return new Edit(null,0);
  List<Cell> header=rows.get(0).cells;Set<Integer> cols=new HashSet<>();boolean localization=name.matches(".*(locali[sz]ation|language|strings|messages).*");
  for(int i=0;i<header.size();i++){String h=header.get(i).value.toLowerCase(Locale.ROOT);if(localization?Arrays.asList("english","en","en-us","en_us","text","value","translation").contains(h):Arrays.asList("name","description","title","text","dialogue","dialog","message","subtitle","objective","hint","displayname","display_name").contains(h))cols.add(i);}
  if(cols.isEmpty()||!Arrays.asList("id","key","identifier","stringid","string_id").contains(header.get(0).value.trim().toLowerCase(Locale.ROOT)))return new Edit(null,0);
  int count=0;StringBuilder out=new StringBuilder();if(bom)out.append('\ufeff');
  for(int r=0;r<rows.size();r++){JobControl.check();Row row=rows.get(r);for(int c=0;c<row.cells.size();c++){if(c>0)out.append(',');Cell cell=row.cells.get(c);String s=cell.value;
    boolean safe=r>0&&row.cells.size()==header.size()&&cols.contains(c)&&!s.trim().isEmpty()&&s.length()<=1000&&s.matches("(?s).*[A-Za-z].*")&&!s.contains("://");
    if(localization&&(row.cells.get(0).value.equalsIgnoreCase("Flag")||row.cells.get(0).value.equalsIgnoreCase("Language")))safe=false;
    if(safe){JobControl.stage("Türkçeleştiriliyor • "+name,r,rows.size());String v=Engine.translateHuman(s,tr,cache);
     if(v!=null&&!v.equals(s)&&!v.trim().isEmpty()){if(cell.raw.startsWith("\"")||v.indexOf(',')>=0||v.indexOf('"')>=0||v.indexOf('\n')>=0||v.indexOf('\r')>=0)out.append('"').append(v.replace("\"","\"\"")).append('"');else out.append(v);count++;continue;}}
    out.append(cell.raw);
  }out.append(row.end);}
  if(count==0)return new Edit(null,0);return new Edit(out.toString().getBytes(StandardCharsets.UTF_8),count);
 }
}