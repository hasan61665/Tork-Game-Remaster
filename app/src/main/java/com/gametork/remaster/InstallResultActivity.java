package com.gametork.remaster;
import android.app.*;
import android.content.*;
import android.content.pm.PackageInstaller;
import android.os.Bundle;
public class InstallResultActivity extends Activity{
 @Override public void onCreate(Bundle b){super.onCreate(b);handle(getIntent());}
 @Override protected void onNewIntent(Intent i){super.onNewIntent(i);handle(i);}
 void handle(Intent i){
  int status=i.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
  if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){Intent confirm=i.getParcelableExtra(Intent.EXTRA_INTENT);if(confirm!=null){try{startActivity(confirm);finish();return;}catch(Exception ignored){}}}
  String message=i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
  String s=status==PackageInstaller.STATUS_SUCCESS?"Oyun kuruldu. Açılış testi ayrıca gerekli.":"Kurulum başarısız ("+status+"): "+(message==null?"Android ek bilgi vermedi.":message);
  getSharedPreferences("install_results",0).edit().putString("last",s).apply();
  new AlertDialog.Builder(this).setTitle("Kurulum sonucu").setMessage(s).setPositiveButton("Tamam",(d,w)->finish()).setOnCancelListener(d->finish()).show();
 }
}