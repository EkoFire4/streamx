package app.mediaforge.tv;

import java.io.*;
import java.net.*;
import java.util.List;

final class PlaylistFetch {
    interface Open { HttpURLConnection open(String url)throws Exception; }
    interface Status { void update(String message); }
    private volatile HttpURLConnection active;
    private volatile boolean cancelled;
    private final Open open;
    private final int readMs;

    PlaylistFetch(){this(Api::open,60000);}
    PlaylistFetch(Open open,int readMs){this.open=open;this.readMs=readMs;}

    void cancel(){
        cancelled=true;
        HttpURLConnection c=active;
        if(c!=null)new Thread(c::disconnect,"playlist-stop").start();
    }
    private void check()throws InterruptedIOException{
        if(cancelled||Thread.currentThread().isInterrupted())throw new InterruptedIOException();
    }
    static final class Timeout extends SocketTimeoutException {
        private Timeout(String stage){super("Timed out twice while "+stage+". Check the provider or retry.");}
    }
    List<LiveList.Channel> run(String url,Status status)throws Exception{
        return run(url,status,false);
    }
    List<LiveList.Channel> run(String url,Status status,boolean compatibility)throws Exception{
        if(!LiveList.secure(url))throw new IllegalArgumentException();
        for(int attempt=0;attempt<2;attempt++){
            check();
            String prefix=attempt==0?"":"Retry 1 of 1 · ";
            String stage="connecting to the playlist server";
            HttpURLConnection c=open.open(url);
            active=c;
            try{
                check();
                c.setConnectTimeout(20000);
                c.setReadTimeout(attempt==0?readMs:readMs+readMs/2);
                c.setRequestProperty("Accept-Encoding","gzip, identity");
                status.update(prefix+"Connecting to playlist server…");
                c.connect();
                check();
                stage="waiting for the provider to prepare the playlist";
                status.update(prefix+"Waiting for the provider to prepare the playlist…");
                int code=c.getResponseCode();
                if(code!=200)throw new Api.Failure("Playlist request failed (HTTP "+code+"). Use the final HTTPS link.");
                stage="downloading channels";
                status.update(prefix+"Downloading channels…");
                try(InputStream in=c.getInputStream()){
                    List<LiveList.Channel> rows=LiveList.read(in,url,compatibility);
                    check();
                    return rows;
                }
            }catch(SocketTimeoutException e){
                check();
                if(attempt==1)throw new Timeout(stage);
            }finally{
                active=null;
                c.disconnect();
            }
            Thread.sleep(1500);
        }
        throw new AssertionError();
    }
}
