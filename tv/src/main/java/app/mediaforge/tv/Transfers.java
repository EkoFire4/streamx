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
        throw new Api.Failure("Reconnect the storage device.",true,false);
    }
    static JSONObject load(Context c,String id)throws Exception{
        return new JSONObject(Vault.read(c,"job-"+id));
    }
    static boolean complete(File file,long size){
        return size>0&&file.isFile()&&file.canRead()&&file.length()==size;
    }
    // Return display fields only. Jobs may contain private source URLs.
    static JSONArray offlineShelf(Context context){
        List<JSONObject> entries=new ArrayList<>();
        for(String key:context.getSharedPreferences("secure",0).getAll().keySet()){
            if(!key.startsWith("job-"))continue;
            try{
                String id=key.substring(4);
                JSONObject job=load(context,id);
                if(!id.equals(job.getString("job")))continue;
                File video=file(context,job,true);
                long size=job.optLong("size");
                if(!complete(video,size))continue;
                String media=job.optString("media","");
                entries.add(new JSONObject().put("id","offline-"+id).put("name",job.getString("title"))
                    .put("media",Rules.id(media)?media:"").put("size",size).put("modified",video.lastModified()));
            }catch(Exception ignored){/* Unavailable storage or unreadable record. */}
        }
        Collections.sort(entries,(a,b)->Long.compare(b.optLong("modified"),a.optLong("modified")));
        return new JSONArray(entries);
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
        Library.removeOffline(c,id);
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
        return b.setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle(getString(R.string.app_name)).setContentText(text).setOngoing(true).build();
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
    private static volatile String retryLabel="";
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
    interface Attempt { void run()throws Exception; }
    interface Delay { void waitFor(int ms)throws InterruptedException; }
    static void retry(Attempt task,Delay delay)throws Exception{
        for(int attempt=0;!stop.get();attempt++){
            try{task.run();return;}
            catch(IOException e){
                if(attempt>=3||(e instanceof Api.Failure&&!((Api.Failure)e).retry))throw e;
                if(stop.get())return;
                int wait=Math.max(2000<<attempt,e instanceof Api.Failure?((Api.Failure)e).retryMs:0);
                retryLabel="Retry "+(attempt+1)+" of 3";
                message=retryLabel+" in "+((wait+999)/1000)+" s";
                delay.waitFor(wait);
            }
        }
    }
    private void process(String id){
        PowerManager.WakeLock lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"MediaForge:save");
        JSONObject job=null;
        String error=null;
        boolean blocked=false;
        try{
            lock.acquire(6*60*60*1000L);
            job=load(this,id);
            File done=file(this,job,true);
            if(!done.isFile()||done.length()!=job.optLong("size",-1)){
                JSONObject current=job;
                retry(()->{
                    if(current.has("smartOwner")&&!SmartDownloads.networkAllowed(this,current.getString("smartOwner")))
                        throw new Api.Failure("Smart Download needs an allowed network. Resume when connected.");
                    DownloadQueue.resolve(this,current);
                    if(!stop.get())transfer(current);
                },ms->{
                    String label=retryLabel;
                    for(int n=0;n<ms&&!stop.get();n+=100){
                        if(n%1000==0)message=label+" in "+((ms-n+999)/1000)+" s";
                        Thread.sleep(100);
                    }
                });
            }
        }catch(Api.Failure e){error=e.getMessage();blocked=e.pauseQueue;}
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
                    if(blocked){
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
        File drive=part.getParentFile();
        StorageReserve.check(this,drive.getUsableSpace(),size-start);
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
                if(code>=400)throw Api.Failure.http(code,h.getHeaderField("Retry-After"),System.currentTimeMillis());
                Rules.validate(code,start,size,h.getHeaderField("Content-Range"),h.getHeaderField("Content-Length"));
                String disposition=h.getHeaderField("Content-Disposition");
                if(disposition==null||!disposition.startsWith("attachment;"))throw new IOException();
                message="Downloading";
                try(InputStream in=h.getInputStream();FileOutputStream out=new FileOutputStream(part,true)){
                    byte[] buf=new byte[131072];int n;int percent=-1;
                    long checkedAt=start;
                    while(!stop.get()&&(n=in.read(buf))!=-1){
                        if(n>size-progress)throw new IOException();
                        if(progress-checkedAt>=8L*1024*1024){
                            StorageReserve.check(this,drive.getUsableSpace(),size-progress);
                            checkedAt=progress;
                        }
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
