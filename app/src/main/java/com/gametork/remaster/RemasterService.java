package com.gametork.remaster;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public final class RemasterService extends Service {
 static final String PREF="MainActivity", CHANNEL="remaster_progress_v1", FINISHED="remaster_results_v1", ACTION_STOP="com.gametork.remaster.CANCEL_JOB";
 static final int RUN_ID=401, RESULT_ID=402;
 static volatile Job active;
 static final class Job {
  final JobControl control=new JobControl();
  final List<File> files;final Engine.Options options;final boolean builtin,extract,enhance;final String mode,name,id=UUID.randomUUID().toString();
  volatile boolean started=false,finishing=false;
  Job(List<File> files,Engine.Options options,boolean builtin,String mode,boolean extract,boolean enhance){
   this.files=new ArrayList<>(files);this.options=options;this.builtin=builtin;this.mode=mode;this.extract=extract;this.enhance=enhance;
   ArrayList<String> names=new ArrayList<>();for(File f:files)names.add(f.getName());name=String.join(" + ",names);
  }
 }
 static synchronized Job launch(Context ctx,List<File> files,Engine.Options opts,boolean builtin,String mode,boolean extract,boolean enhance){
  if(active!=null)throw new IllegalStateException("Bir işlem zaten sürüyor.");
  Job j=new Job(files,opts,builtin,mode,extract,enhance);active=j;
  ctx.getSharedPreferences(PREF,0).edit().putBoolean("serviceRunning",true).putString("currentName",j.name).putString("report","İşlem sürüyor.").remove("latestDir").apply();
  try{ctx.startForegroundService(new Intent(ctx,RemasterService.class));return j;}
  catch(RuntimeException e){active=null;ctx.getSharedPreferences(PREF,0).edit().putBoolean("serviceRunning",false).putString("report","Arka plan hizmeti başlatılamadı: "+e.getMessage()).apply();throw e;}
 }
 final Handler ui=new Handler(Looper.getMainLooper());
 final ExecutorService executor=Executors.newSingleThreadExecutor();
 NotificationManager notifications;PowerManager.WakeLock wake;Job job;
 @Override public void onCreate(){super.onCreate();notifications=getSystemService(NotificationManager.class);
  notifications.createNotificationChannel(new NotificationChannel(CHANNEL,"Devam eden oyun işlemleri",NotificationManager.IMPORTANCE_LOW));
  notifications.createNotificationChannel(new NotificationChannel(FINISHED,"Oyun işlem sonuçları",NotificationManager.IMPORTANCE_DEFAULT));
 }
 PendingIntent openApp(){return PendingIntent.getActivity(this,401,new Intent(this,MainActivity.class).setAction("com.gametork.remaster.OPEN_JOB").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 Notification ongoing(Job j){
  JobControl c=j.control;int t=c.total,d=c.done;long seconds=(SystemClock.elapsedRealtime()-c.started)/1000;
  String stage=c.reason!=null?"Durduruluyor…":c.stage;
  String line=(t>0&&c.reason==null?"Aşama %"+Math.min(99,(int)(100L*d/t))+" • "+Math.min(d,t)+"/"+t+" • ":"")+String.format(Locale.US,"%02d:%02d",seconds/60,seconds%60);
  Notification.Builder b=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle(j.files.size()==1?j.name:"Tork Game Remaster • "+j.files.size()+" dosya").setContentText(stage+" • "+line).setStyle(new Notification.BigTextStyle().bigText(stage+"\n"+line)).setProgress(100,t>0?Math.min(99,(int)(100L*d/t)):0,t<=0||c.reason!=null).setOnlyAlertOnce(true).setOngoing(true).setContentIntent(openApp()).setShowWhen(false);
  if(c.reason==null&&!j.finishing){Intent cancel=new Intent(this,RemasterService.class).setAction(ACTION_STOP).putExtra("job",j.id);PendingIntent pi=PendingIntent.getService(this,402,cancel,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);b.addAction(new Notification.Action.Builder(null,"İptal et",pi).build());}
  if(Build.VERSION.SDK_INT>=31)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
  return b.build();
 }
 final Runnable tick=new Runnable(){public void run(){Job j=job;if(j==null||active!=j)return;try{notifications.notify(RUN_ID,ongoing(j));}catch(RuntimeException ignored){}ui.postDelayed(this,1000);}};
 @Override public int onStartCommand(Intent intent,int flags,int startId){
  if(intent!=null&&ACTION_STOP.equals(intent.getAction())){Job j=active;if(j!=null&&j.id.equals(intent.getStringExtra("job"))&&!j.finishing)j.control.stop("İşlem bildirimden iptal edildi.");if(job==null)stopSelf(startId);return START_NOT_STICKY;}
  Job j=active;if(j==null){stopSelf(startId);return START_NOT_STICKY;}if(j.started)return START_NOT_STICKY;job=j;j.started=true;
  try{
   if(Build.VERSION.SDK_INT>=29)startForeground(RUN_ID,ongoing(j),ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);else startForeground(RUN_ID,ongoing(j));
   PowerManager pm=getSystemService(PowerManager.class);wake=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"TorkGameRemaster:processing");wake.setReferenceCounted(false);wake.acquire(6L*60*60*1000);
   notifications.cancel(RESULT_ID);ui.post(tick);executor.execute(()->runJob(j));
  }catch(Throwable ex){finish(j,"Hizmet başlatılamadı: "+ex.getMessage(),"",false);}
  return START_NOT_STICKY;
 }
 File builtinModel()throws IOException{
  File f=new File(getFilesDir(),"real_esrgan_x2.onnx");if(!f.exists()){
   File tmp=new File(f.getPath()+".partial");try(InputStream in=getAssets().open("real_esrgan_x2.onnx");OutputStream out=new FileOutputStream(tmp)){Engine.copy(in,out);}catch(Exception ex){tmp.delete();throw ex;}if(!tmp.renameTo(f))throw new IOException("Dahili model hazırlanamadı");
  }return f;
 }
 void runJob(Job j){
  JobControl c=j.control;File staging=new File(getFilesDir(),"processing/"+j.id),dest=new File(getFilesDir(),"outputs/"+j.id);String result;boolean success=false,published=false;
  try{
   c.attach();if(!staging.mkdirs())throw new IOException("Çalışma alanı açılamadı");
   Engine.Options opts=j.options;
   if(j.mode.equals("remaster")){
    if(opts.images&&opts.model==null&&j.builtin){c.progress("Dahili AI modeli hazırlanıyor",0,0);opts.model=builtinModel();}
    StringBuilder diagnostics=new StringBuilder();int checked=0;
    for(File f:j.files){c.progress("Dosyalar analiz ediliyor • "+f.getName(),checked++,j.files.size());try{diagnostics.append(f.getName()).append("\n").append(Diagnosis.scan(f).summary()).append("\n\n");}catch(Exception ex){JobControl.check();diagnostics.append(f.getName()).append(": ").append(ex.getMessage()).append("\n");}}
    Engine.Result r=Engine.process(j.files,staging,opts,c::progress);JobControl.check();
    success=!r.outputs.isEmpty();
    result=(success?(r.images==0&&r.strings==0?"Yalnız paket/SDK işlemi yapıldı; grafik ve dil değiştirilmedi.":"Dosyalar oluşturuldu; oyun testi yapılmadı."):"Çıktı oluşturulmadı.")+"\nDokular: "+r.images+"\nÇevrilen metinler: "+r.strings+"\nSDK onarımı: "+r.patches+"\nAtlanan: "+r.skipped+"\n"+String.join("\n",r.notes)+"\n\n"+diagnostics;
    // Publish only explicitly returned outputs; never expose a partial file.
    Set<String> keep=new HashSet<>();for(File f:r.outputs)keep.add(f.getName());File[] all=staging.listFiles();if(all!=null)for(File f:all)if(!keep.contains(f.getName()))JobControl.deleteTree(f);
   }else if(j.mode.equals("obb")){
    File model=j.enhance?(opts.model==null?builtinModel():opts.model):null;File out=new File(staging,"OBB-analiz-ve-dokular.zip");
    ObbInspector.Report r=ObbInspector.run(j.files,staging,out,model,opts.limit,j.extract,c::progress);JobControl.check();
    success=out.isFile();result=r.summary()+"\n"+r.detail.substring(0,Math.min(1800,r.detail.length()));
   }else if(j.mode.equals("web")){
    StringBuilder log=new StringBuilder();int i=0;for(File f:j.files){c.progress("HTML5 kaynakları • "+f.getName(),i++,j.files.size());try{WebExport.extract(f,staging);success=true;log.append(f.getName()).append(": Web kaynakları çıkarıldı; bu bir yerel motor dönüşümü değildir. Tarayıcı testi yapılmadı.\n");}catch(Exception ex){JobControl.check();log.append(f.getName()).append(": ").append(ex.getMessage()).append("\n");}}result=log.toString();
   }else if(j.mode.equals("motor")){
    c.progress("Oyun motoru tespit ediliyor",0,0);MotorJob.Info info=MotorJob.scan(j.files);result=info.report();File report=new File(staging,"motor-raporu.txt");try(OutputStream out=new FileOutputStream(report)){out.write(result.getBytes(java.nio.charset.StandardCharsets.UTF_8));}success=true;
   }else if(j.mode.startsWith("recover:")){
    c.progress("Kaynak iş paketi hazırlanıyor",0,0);String mode=j.mode.substring(8);MotorJob.create(j.files,staging,mode);success=true;result="İş paketi hazır. Yalnız yetkili kaynaklarla özel depoda ilgili GitHub iş akışını başlatın. Bu çıktı henüz kurtarılmış oyun veya HTML5 derlemesi değildir.";
   }else if(j.mode.startsWith("godot:")){
    c.progress("Godot iş paketi hazırlanıyor",0,0);String mode=j.mode.substring(6);MotorJob.godot(j.files,staging,mode);success=true;result="Godot iş paketi hazır. Yetkili kaynakları yalnız özel depoda kullanın. GitHub Godot iş akışını ayrıca başlatın; oyun henüz derlenmedi.";
   }else if(j.mode.startsWith("unity:")){
    c.progress("Unity iş paketi hazırlanıyor",0,0);UnityJob.create(j.files,staging,j.mode.substring(6));JobControl.check();success=true;result=j.mode.equals("unity:AutoWebGL")?"Unity HTML5 iş paketi hazır. Yetkili dosyalarla özel depoda Unity iş akışını AutoWebGL seçerek başlatın. Kaynak kurtarma, WebGL ve tarayıcı testi henüz çalıştırılmadı.":"Unity iş paketi hazır. GitHub işlemi ayrıca başlatılmalı; kurtarma veya WebGL derlemesi henüz yapılmadı.";
   }else throw new IOException("Bilinmeyen işlem");
   c.progress("Sonuç dosyaları hazırlanıyor",0,0);JobControl.check();
   synchronized(j){JobControl.check();j.finishing=true;}
   if(success){File parent=dest.getParentFile();if(!parent.exists()&&!parent.mkdirs())throw new IOException("Çıktı klasörü açılamadı");if(!staging.renameTo(dest))throw new IOException("Çıktı taşınamadı");published=true;}
  }catch(Throwable ex){success=false;result=c.reason!=null?c.reason:"İşlem başarısız: "+ex.getClass().getSimpleName()+" — "+ex.getMessage();}
  finally{JobControl.deleteTree(staging);c.detach();}
  final String report=result,dir=published?dest.getAbsolutePath():"";final boolean ok=success;ui.post(()->finish(j,report,dir,ok));
 }
 void finish(Job j,String report,String dir,boolean success){
  if(active!=j)return;
  getSharedPreferences(PREF,0).edit().putBoolean("serviceRunning",false).putString("report",report).putString("currentName",j.name).putString("latestDir",dir).commit();
  active=null;job=null;ui.removeCallbacks(tick);releaseWake();stopForeground(STOP_FOREGROUND_REMOVE);
  try{notifications.notify(RESULT_ID,new Notification.Builder(this,FINISHED).setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle(success?"Oyun işlemi tamamlandı":j.control.reason!=null?"Oyun işlemi durduruldu":"Oyun işlemi sonuçlanamadı").setContentText(j.name).setStyle(new Notification.BigTextStyle().bigText(j.name+"\n"+(report.length()>350?report.substring(0,350)+"…":report))).setAutoCancel(true).setContentIntent(openApp()).build());}catch(RuntimeException ignored){}
  stopSelf();
 }
 void releaseWake(){if(wake!=null&&wake.isHeld())wake.release();wake=null;}
 @Override public void onTimeout(int startId,int fgsType){Job j=job;if(j!=null){j.control.stop("Android 15 arka plan çalışma süresi sınırına ulaşıldı.");}releaseWake();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf(startId);}
 @Override public void onDestroy(){ui.removeCallbacks(tick);releaseWake();Job j=job;if(j!=null&&active==j&&!j.finishing)j.control.stop("Android arka plan hizmetini durdurdu.");executor.shutdown();super.onDestroy();}
 @Override public IBinder onBind(Intent i){return null;}
}