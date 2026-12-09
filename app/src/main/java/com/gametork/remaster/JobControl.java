package com.gametork.remaster;
import ai.onnxruntime.OrtSession;
import android.os.SystemClock;
import java.util.concurrent.*;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;

final class JobControl {
 static final ThreadLocal<JobControl> CURRENT=new ThreadLocal<>();
 static final ScheduledExecutorService TIMER=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"Tork-AI-watchdog");t.setDaemon(true);return t;});
 final long started=SystemClock.elapsedRealtime();
 volatile long updated=started;
 volatile String stage="Hazırlanıyor", reason;
 volatile int done=0,total=0;
 volatile Thread worker;
 private OrtSession.RunOptions active;
 void attach(){CURRENT.set(this);worker=Thread.currentThread();check();}
 void detach(){worker=null;CURRENT.remove();Thread.interrupted();}
 static JobControl current(){return CURRENT.get();}
 static void check(){JobControl j=current();if(j!=null&&j.reason!=null)throw new CancellationException(j.reason);}
 void progress(String msg,int d,int t){check();stage=msg;done=Math.max(0,d);total=Math.max(0,t);updated=SystemClock.elapsedRealtime();}
 static void stage(String msg,int d,int t){JobControl j=current();if(j!=null)j.progress(msg,d,t);}
 synchronized void stop(String why){
  if(reason==null)reason=why;
  if(active!=null)try{active.setTerminate(true);}catch(Exception ignored){}
  Thread t=worker;if(t!=null&&t!=Thread.currentThread())t.interrupt();
 }
 synchronized void beginRun(OrtSession.RunOptions options){
  check();active=options;
 }
 synchronized void endRun(OrtSession.RunOptions options){if(active==options)active=null;}
 synchronized void timeoutRun(OrtSession.RunOptions options){
  if(active==options)stop("Yapay zekâ karosu 90 saniyeyi aştı. İşlem durduruldu; AI kapalı veya daha hafif modelle tekrar deneyin.");
 }
 static <T> T await(Task<T> task,long seconds,String label)throws Exception{
  check();
  try{T v=Tasks.await(task,seconds,TimeUnit.SECONDS);check();return v;}
  catch(TimeoutException ex){JobControl j=current();if(j!=null){j.stop(label+" zaman aşımına uğradı. İşlem durduruldu.");check();}throw ex;}
  catch(InterruptedException ex){check();throw ex;}
 }
 static void deleteTree(java.io.File f){if(f==null)return;java.io.File[] children=f.listFiles();if(children!=null)for(java.io.File x:children)deleteTree(x);f.delete();}
}