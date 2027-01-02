package app.mediaforge.tv;

import android.app.AlertDialog;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.security.MessageDigest;
import java.util.Arrays;

final class Updates {
    private static final String BASE="https://raw.githubusercontent.com/EkoFire4/streamx/";
    static boolean beta(Context c){return "beta".equals(c.getString(R.string.update_channel));}
    static String channel(Context c){return beta(c)?"Beta":"Stable";}
    static String feed(boolean beta){return BASE+(beta?"ekovia-beta/":"tv-apk/");}
    private static final int MAX=64*1024*1024;
    static PackageInfo installed(Context c)throws Exception{
        return c.getPackageManager().getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNATURES);
    }
    static boolean trusted(PackageInfo local,PackageInfo candidate,int expected){
        return candidate!=null&&local.packageName.equals(candidate.packageName)
            &&candidate.versionCode==expected&&expected>local.versionCode
            &&local.signatures!=null&&local.signatures.length>0&&Arrays.equals(local.signatures,candidate.signatures);
    }
    static void automatic(Home h){
        SharedPreferences p=h.getSharedPreferences("prefs",0);
        if(p.getBoolean("updates",true)&&Math.abs(System.currentTimeMillis()-p.getLong("checked"+channel(h),0))>=86400000L)
            check(h,false);
    }
    static void check(Home h,boolean manual){
        if(manual)h.status.setText("Checking for updates…");
        int page=h.revision;
        h.pool.execute(()->{
            try{
                JSONObject info=Api.get(feed(beta(h))+"release.json");
                int code=info.getInt("versionCode");
                String version=info.getString("version"),hash=info.getString("sha256");
                if(!version.matches("[0-9]+[.][0-9]+[.][0-9]+")||!hash.matches("[a-f0-9]{64}"))throw new IOException();
                boolean newer=code>installed(h).versionCode;
                h.ui.post(()->{
                    if(h.isDestroyed()||h.isFinishing()||!Profiles.unlocked||manual&&page!=h.revision)return;
                    if(!manual&&newer&&!h.hasWindowFocus())return;
                    h.getSharedPreferences("prefs",0).edit().putLong("checked"+channel(h),System.currentTimeMillis()).apply();
                    if(manual)h.status.setText(newer?"Update available":h.getString(R.string.app_name)+" TV is up to date.");
                    if(newer)new AlertDialog.Builder(h).setTitle(h.getString(R.string.app_name)+" "+channel(h)+" "+version)
                        .setMessage("Download and verify this update? Your TV will ask before installation.")
                        .setNegativeButton("Later",null).setPositiveButton("Download",(d,w)->download(h,code,hash)).show();
                });
            }catch(Exception e){
                if(manual)h.ui.post(()->{if(page==h.revision)h.status.setText("Update check failed. Try again later.");});
            }
        });
    }
    static void download(Home h,int code,String hash){
        if(!Transfers.running.isEmpty()){
            Toast.makeText(h,"Pause your download queue before updating.",Toast.LENGTH_LONG).show();return;
        }
        h.go(h::settings,()->{
            h.screen(h.getString(R.string.app_name)+" TV","Downloading and verifying the signed APK…");
            h.work(()->fetch(h,code,hash),file->{
                h.status.setText("Verified. Follow the TV installation prompt.");
                h.button(h.content,"Install verified update",()->install(h,file)).requestFocus();
                install(h,file);
            });
        });
    }
    static synchronized File fetch(Context c,int code,String hash)throws Exception{
        File dir=new File(c.getCacheDir(),"updates");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException();
        File temp=new File(dir,"pending.apk");
        HttpURLConnection conn=Api.open(feed(beta(c))+(beta(c)?"Ekovia.apk":"MediaForge.apk")+"?v="+code);
        try{
            if(conn.getResponseCode()!=200)throw new Api.Failure("Update unavailable. Try later.");
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            try(InputStream in=conn.getInputStream();FileOutputStream out=new FileOutputStream(temp)){
                byte[] buffer=new byte[65536];int n,total=0;
                while((n=in.read(buffer))!=-1){
                    if((total+=n)>MAX)throw new IOException();
                    digest.update(buffer,0,n);out.write(buffer,0,n);
                }
            }
            StringBuilder actual=new StringBuilder();
            for(byte b:digest.digest())actual.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
            if(!hash.equals(actual.toString())||!trusted(installed(c),
                c.getPackageManager().getPackageArchiveInfo(temp.getPath(),PackageManager.GET_SIGNATURES),code))
                throw new Api.Failure("Update verification failed. Nothing was installed.");
            File target=new File(dir,"Ekovia.apk");
            if(!temp.renameTo(target))throw new IOException();
            return target;
        }finally{conn.disconnect();temp.delete();}
    }
    static void install(Home h,File file){
        try{
            if(Build.VERSION.SDK_INT>=26&&!h.getPackageManager().canRequestPackageInstalls()){
                h.status.setText("Allow installations from "+h.getString(R.string.app_name)+", then return and select Install.");
                h.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+h.getPackageName())));
                return;
            }
            Uri uri=FileProvider.getUriForFile(h,h.getPackageName()+".updates",file);
            h.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        }catch(Exception unavailable){h.status.setText("TV installer unavailable. Use Downloader to update.");}
    }
}
