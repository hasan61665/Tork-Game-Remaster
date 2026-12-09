package com.gametork.remaster;
import android.graphics.*;
import ai.onnxruntime.*;
import java.io.*;
import java.nio.FloatBuffer;
import java.util.*;
import java.util.concurrent.*;
final class Upscale implements AutoCloseable {
 final OrtSession session; final OrtEnvironment env=OrtEnvironment.getEnvironment(); final String input; final int tile;
 Upscale(File model)throws Exception{
  try(OrtSession.SessionOptions opts=new OrtSession.SessionOptions()){opts.setIntraOpNumThreads(Math.min(4,Math.max(2,Runtime.getRuntime().availableProcessors()/2)));session=env.createSession(model.getAbsolutePath(),opts);}
  input=session.getInputNames().iterator().next();long[] s=((TensorInfo)session.getInputInfo().get(input).getInfo()).getShape();
  if(s.length!=4||(s[1]!=3&&s[1]!=-1)||(s[2]>0&&s[3]>0&&s[2]!=s[3])||s[2]>256||s[3]>256){session.close();throw new IOException("RGB NCHW kare ONNX modeli gerekli");}
  tile=(int)(s[2]>0?s[2]:s[3]>0?s[3]:128);if(tile<32){session.close();throw new IOException("Model karo boyutu küçük");}
 }
 Bitmap run(Bitmap src,int w,int h)throws Exception{
  int margin=Math.min(16,tile/4),step=tile-2*margin,sw=src.getWidth(),sh=src.getHeight();
  Bitmap result=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(result);Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);int[] pixels=new int[tile*tile];
  int done=0,total=((sw+step-1)/step)*((sh+step-1)/step);
  try{for(int y=0;y<sh;y+=step)for(int x=0;x<sw;x+=step){
   JobControl.check();JobControl.stage("AI doku "+sw+"×"+sh+" • karo "+(done+1)+"/"+total,done,total);
   for(int j=0;j<tile;j++)for(int i=0;i<tile;i++)pixels[j*tile+i]=src.getPixel(Math.max(0,Math.min(sw-1,x+i-margin)),Math.max(0,Math.min(sh-1,y+j-margin)));
   FloatBuffer buf=FloatBuffer.allocate(3*tile*tile);for(int c=0;c<3;c++)for(int p:pixels)buf.put(((p>>(16-8*c))&255)/255f);buf.rewind();
   try(OnnxTensor in=OnnxTensor.createTensor(env,buf,new long[]{1,3,tile,tile});OrtSession.Result out=runBounded(in)){
    Object v=out.get(0).getValue();if(!(v instanceof float[][][][]))throw new IOException("Model çıkışı float NCHW olmalı");
    float[][][] a=((float[][][][])v)[0];if(a.length!=3)throw new IOException("Model RGB olmalı");int ow=a[0][0].length,oh=a[0].length;
    if(ow%tile!=0||oh!=ow||ow/tile<1||ow/tile>4)throw new IOException("Model ölçeği desteklenmiyor");
    int k=ow/tile,cw=Math.min(step,sw-x),ch=Math.min(step,sh-y);int[] pix=new int[cw*k*ch*k];
    for(int j=0;j<ch*k;j++)for(int i=0;i<cw*k;i++){int yy=j+margin*k,xx=i+margin*k,alpha=src.getPixel(x+i/k,y+j/k)>>>24;pix[j*cw*k+i]=(alpha<<24)|(clamp(a[0][yy][xx])<<16)|(clamp(a[1][yy][xx])<<8)|clamp(a[2][yy][xx]);}
    Bitmap b=Bitmap.createBitmap(pix,cw*k,ch*k,Bitmap.Config.ARGB_8888);canvas.drawBitmap(b,null,new Rect(Math.round((float)x*w/sw),Math.round((float)y*h/sh),Math.round((float)(x+cw)*w/sw),Math.round((float)(y+ch)*h/sh)),paint);b.recycle();
   }
   done++;JobControl.check();
  }return result;}catch(Exception|OutOfMemoryError e){result.recycle();throw e;}
 }
 OrtSession.Result runBounded(OnnxTensor in)throws Exception{
  JobControl j=JobControl.current();if(j==null)return session.run(Collections.singletonMap(input,in));
  try(OrtSession.RunOptions options=new OrtSession.RunOptions()){
   j.beginRun(options);
   ScheduledFuture<?> timer=JobControl.TIMER.schedule(()->j.timeoutRun(options),90,TimeUnit.SECONDS);
   try{return session.run(Collections.singletonMap(input,in),session.getOutputNames(),options);}
   finally{timer.cancel(false);j.endRun(options);}
  }
 }
 static int clamp(float v){return Math.max(0,Math.min(255,Math.round(v*255)));}
 public void close()throws OrtException{session.close();}
}