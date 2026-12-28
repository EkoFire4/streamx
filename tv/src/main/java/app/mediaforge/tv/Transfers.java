package app.mediaforge.tv;

import android.app.*;
import android.content.*;
import android.os.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class Transfers extends Service {
    static volatile String running="";
    static volatile String message="";
    static volatile long progress,total;
    static final AtomicBoolean stop=new AtomicBoolean();
    private static volatile HttpURLConnection connection;
    static File[] locations(Context c){
        ArrayList<File> dirs=new ArrayList<>();
        dirs.add(c.getFilesDir());
        for(File f:c.getExternalFilesDirs(null)){
            if(f!=null && Environment.isExternalStorageRemovable(f) && Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState(f)))dirs.add(f);
        }
        return dirs.toArray(new File[0]);
    }
    static File file(Context c,JSONObject job,boolean complete)throws Exception{
        String id=job.getString("job");
        if(!id.matches("[a-f0-9-]{36}"))throw new IOException();
        for(File dir:locations(c))if(dir.getAbsolutePath().equals(job.getString("dir")))
            return new File(dir,id+(complete?".video":".part"));
        throw new Api.Failure("Reconnect the storage device.");
    }
    static JSONObject load(Context c,String id)throws Exception{
        return new JSONObject(Vault.read(c,"job-"+id));
    }
    static void remove(Context c,String id)throws Exception{
        if(id.equals(running))throw new IOException();
        JSONObject job=load(c,id);
        for(boolean done:new boolean[]{true,false}){
            File f=file(c,job,done);
            if(f.exists()&&!f.delete())throw new IOException();
        }
        DownloadQueue.drop(c,id);
        Vault.save(c,"job-"+id,null);
        Library.update(c,Library.WATCH,"offline-"+id,null);
    }
    static void launch(Context c){
        Intent intent=new Intent(c,Transfers.class);
        if(Build.VERSION.SDK_INT>=26)c.startForegroundService(intent);else c.startService(intent);
    }
    static void pause(){
        stop.set(true);
        HttpURLConnection h=connection;
        if(h!=null)new Thread(h::disconnect).start();
    }
    private Notification notice(String text){
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,"download"):new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle("MediaForge").setContentText(text).setOngoing(true).build();
    }
    public IBinder onBind(Intent i){return null;}
    public int onStartCommand(Intent intent,int flags,int startId){
        if(!running.isEmpty())return START_NOT_STICKY;
        if(Build.VERSION.SDK_INT>=26)getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("download","Downloads",NotificationManager.IMPORTANCE_LOW));
        startForeground(1,notice("Preparing download"));
        stop.set(false);
        pump();
        return START_NOT_STICKY;
    }
    static volatile int changes;
    private void pump(){
        running="";
        changes++;
        try{
            List<String> ids=DownloadQueue.ids(this);
            if(!stop.get()&&!ids.isEmpty()){
                String id=ids.get(0);
                running=id;progress=0;total=0;message="Preparing download";
                new Thread(()->process(id),"offline-queue").start();
                return;
            }
        }catch(Exception e){message="Could not read queue. Reopen Downloads.";}
        stopForeground(true);
        stopSelf();
    }
    private void process(String id){
        PowerManager.WakeLock lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"MediaForge:save");
        JSONObject job=null;
        String error=null;
        try{
            lock.acquire(6*60*60*1000L);
            job=load(this,id);
            File done=file(this,job,true);
            if(!done.isFile()||done.length()!=job.optLong("size",-1)){
                for(int attempt=0;!stop.get();attempt++){
                    try{
                        DownloadQueue.resolve(this,job);
                        if(!stop.get())transfer(job);
                        break;
                    }catch(Api.Failure e){throw e;}
                    catch(IOException e){
                        if(attempt>=3)throw e;
                        message="Interrupted. Retry "+(attempt+1)+" of 3";
                        for(int n=0;n<(20<<attempt)&&!stop.get();n++)Thread.sleep(100);
                    }
                }
            }
        }catch(Api.Failure e){error=e.getMessage();}
        catch(Exception e){error="Download interrupted. Check storage and connection, then retry.";}
        finally{
            if(lock.isHeld())lock.release();
            try{
                if(stop.get())message="Queue paused";
                else{
                    message=error==null?"Saved for offline viewing":error;
                    if(job!=null){
                        job.put("error",error==null?JSONObject.NULL:error);
                        Vault.save(this,"job-"+id,job.toString());
                    }
                    if(error!=null&&(error.startsWith("Provider busy")||error.startsWith("Not enough")||
                        error.startsWith("Reconnect")||error.startsWith("Connect your")||error.contains("HTTP 401")||error.contains("HTTP 403"))){
                        stop.set(true);
                    }else DownloadQueue.drop(this,id);
                }
            }catch(Exception e){stop.set(true);message="Queue paused. Could not save status.";}
            new Handler(Looper.getMainLooper()).post(()->{if(id.equals(running))pump();});
        }
    }
    public void onTimeout(int startId,int type){pause();stopSelf();}
    public void onDestroy(){if(!running.isEmpty())pause();super.onDestroy();}
    private void transfer(JSONObject job)throws Exception{
        long size=job.getLong("size");total=size;
        File part=file(this,job,false),done=file(this,job,true);
        if(size<=0||done.exists()||part.length()>size)throw new Api.Failure("Invalid file size. Remove this download and try again.");
        long start=part.length();progress=start;
        if(part.getParentFile().getUsableSpace()-33554432L<size-start)throw new Api.Failure("Not enough free space. Free some space and resume.");
        if(start<size){
            String ticket=job.getString("url");
            if(!Rules.ticket(ticket))throw new IOException();
            HttpURLConnection h=Api.open(ticket+"?download=1");
            connection=h;
            try{
                if(start>0)h.setRequestProperty("Range","bytes="+start+"-");
                int code=h.getResponseCode();
                if(code==404){
                    // Never splice bytes across tickets for potentially different releases.
                    if(start>0)throw new Api.Failure("Link expired. Remove the partial file and select the source again.");
                    throw new Api.Failure("Link expired. Select the source again.");
                }
                if(code==429)throw new Api.Failure("Provider busy. Resume later.");
                if(code==408)throw new IOException();
                if(code>=400&&code<500)throw new Api.Failure("Download unavailable (HTTP "+code+"). Check account and source.");
                Rules.validate(code,start,size,h.getHeaderField("Content-Range"),h.getHeaderField("Content-Length"));
                String disposition=h.getHeaderField("Content-Disposition");
                if(disposition==null||!disposition.startsWith("attachment;"))throw new IOException();
                message="Downloading";
                try(InputStream in=h.getInputStream();FileOutputStream out=new FileOutputStream(part,true)){
                    byte[] buf=new byte[131072];int n;int percent=-1;
                    while(!stop.get()&&(n=in.read(buf))!=-1){
                        if(n>size-progress)throw new IOException();
                        out.write(buf,0,n);progress+=n;
                        int p=(int)(100.0*progress/size);
                        if(p!=percent){percent=p;getSystemService(NotificationManager.class).notify(1,notice("Downloading  "+p+"%"));}
                    }
                    out.getFD().sync();
                }
            }finally{connection=null;h.disconnect();}
        }
        if(!stop.get()&&(part.length()!=size||!part.renameTo(done)))throw new IOException();
    }
}
