package app.mediaforge.tv;

import android.app.*;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.common.Player;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.ResolvingDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;
import java.io.*;
import java.net.HttpURLConnection;
import java.util.*;

final class LiveTv {
    private final Home h;
    private final String key=Profiles.shelf(Profiles.active,"live-playlist");
    private static final int PAGE=40;
    private final DataSource.Factory source;
    LiveTv(Home home){
        this(home,new ResolvingDataSource.Factory(new DefaultHttpDataSource.Factory(),spec->{
            // Check child manifests, segments and keys as well as the initial channel.
            if(!LiveList.secure(spec.uri.toString()))throw new IOException("HTTPS required");
            return spec;
        }));
    }
    LiveTv(Home home,DataSource.Factory factory){h=home;source=factory;}
    void show(){
        try{
            String saved=Vault.read(h,key);
            if(saved==null)setup();
            else load(saved,false);
        }catch(Exception e){setup();h.status.setText("Unable to open the saved playlist.");}
    }
    private void setup(){
        h.screen("Live TV","Enter an authorised HTTPS M3U playlist or HLS link. Saved encrypted on this TV for this profile.");
        EditText input=h.input("Private playlist URL",true);
        h.button(h.content,"Import channels",()->{
            String url=input.getText().toString().trim();
            if(!LiveList.secure(url)){h.status.setText("Use an HTTPS address without embedded user information.");return;}
            input.setText("");
            load(url,true);
        });
        if(h.getSharedPreferences("secure",0).contains(key)){
            h.button(h.content,"Reload saved playlist",this::show);
            h.button(h.content,"Remove playlist",()->new AlertDialog.Builder(h)
                .setMessage("Remove the saved playlist from this profile?")
                .setNegativeButton("Cancel",null).setPositiveButton("Remove",(dialog,id)->{
                    try{Vault.save(h,key,null);h.history.clear();setup();}
                    catch(Exception e){h.problem(e);}
                }).show());
        }
        input.requestFocus();
    }
    private static List<LiveList.Channel> fetch(String url)throws Exception{
        HttpURLConnection c=Api.open(url);
        try{
            int code=c.getResponseCode();
            if(code!=200)throw new Api.Failure("Playlist request failed (HTTP "+code+"). Use the final HTTPS link.");
            try(InputStream in=c.getInputStream()){
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                byte[] buffer=new byte[16384];
                for(int n;(n=in.read(buffer))!=-1;){
                    if(out.size()+n>LiveList.MAX_BYTES)throw new Api.Failure("Playlist exceeds 8 MiB.");
                    out.write(buffer,0,n);
                }
                return LiveList.parse(out.toByteArray(),url);
            }
        }finally{c.disconnect();}
    }
    private void load(String url,boolean save){
        h.history.clear();
        h.screen("Live TV","Loading channels…");
        h.button(h.content,"Cancel",this::setup).requestFocus();
        int revision=h.revision;
        h.pool.execute(()->{
            try{
                List<LiveList.Channel> channels=fetch(url);
                h.runOnUiThread(()->{
                    if(h.revision!=revision)return;
                    try{
                        if(save)Vault.save(h,key,url);
                        browse(channels,0);
                    }catch(Exception e){setup();h.status.setText("Could not save this playlist.");}
                });
            }catch(Exception e){
                h.runOnUiThread(()->{
                    if(h.revision!=revision)return;
                    setup();
                    h.status.setText(e instanceof Api.Failure?e.getMessage():
                        "Could not load channels. Check the connection and use an M3U with named HTTPS channels.");
                });
            }
        });
    }
    void browse(List<LiveList.Channel> channels,int selected){
        int start=selected/PAGE*PAGE,end=Math.min(start+PAGE,channels.size());
        h.screen("Live TV",(start+1)+"–"+end+" of "+channels.size()+" channels   ·   OK to watch");
        h.compactAction(h.button(h.content,"Manage playlist",()->h.go(()->browse(channels,selected),this::setup)));
        if(start>0)h.button(h.content,"Previous channels",()->browse(channels,start-1));
        for(int i=start;i<end;i++){
            LiveList.Channel item=channels.get(i);
            int index=i;
            TextView v=h.button(h.content,(i+1)+"    "+item.name+(item.group.isEmpty()?"":"    ·    "+item.group),
                ()->new Session(channels,index).open());
            v.setSingleLine(true);v.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if(i==selected)v.requestFocus();
        }
        if(end<channels.size())h.button(h.content,"More channels",()->browse(channels,end));
    }
    static MediaItem stream(String url){
        return new MediaItem.Builder().setUri(url).setMimeType(MimeTypes.APPLICATION_M3U8).build();
    }
    private final class Session implements Player.Listener {
        final List<LiveList.Channel> channels;
        final Dialog dialog=new Dialog(h,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        final PlayerView view=new PlayerView(h);
        final TextView banner=h.text("",16,Color.WHITE);
        final ExoPlayer player=new ExoPlayer.Builder(h).setMediaSourceFactory(
            new DefaultMediaSourceFactory(source)).build();
        int index;
        final Runnable hide=()->banner.setVisibility(View.GONE);
        Session(List<LiveList.Channel> list,int start){channels=list;index=start;}
        void open(){
            h.liveDialog=dialog;
            view.setUseController(false);view.setPlayer(player);
            view.setKeepScreenOn(true);
            banner.setBackgroundColor(0xde111927);
            banner.setPadding(h.dp(28),h.dp(14),h.dp(28),h.dp(14));
            view.addView(banner,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
            dialog.setContentView(view);
            dialog.setOnDismissListener(d->{
                banner.removeCallbacks(hide);
                player.removeListener(this);view.setPlayer(null);player.release();
                if(h.liveDialog==dialog)h.liveDialog=null;
            });
            dialog.setOnKeyListener((d,k,event)->{
                if(event.getAction()!=KeyEvent.ACTION_DOWN)return false;
                if(event.getRepeatCount()>0)return true;
                switch(k){
                    case KeyEvent.KEYCODE_DPAD_UP:case KeyEvent.KEYCODE_CHANNEL_UP:tune(1);return true;
                    case KeyEvent.KEYCODE_DPAD_DOWN:case KeyEvent.KEYCODE_CHANNEL_DOWN:tune(-1);return true;
                    case KeyEvent.KEYCODE_DPAD_CENTER:case KeyEvent.KEYCODE_ENTER:
                        if(player.getPlayerError()!=null||player.getPlaybackState()==Player.STATE_ENDED)tune(0);
                        else info();
                        return true;
                    case KeyEvent.KEYCODE_BACK:dialog.dismiss();browse(channels,index);return true;
                    default:return false;
                }
            });
            player.setAudioAttributes(AudioAttributes.DEFAULT,true);
            player.addListener(this);
            dialog.show();tune(0);
        }
        void tune(int delta){
            index=(index+delta+channels.size())%channels.size();
            player.setMediaItem(stream(channels.get(index).url));
            player.prepare();player.play();info();
        }
        void info(){
            int state=player.getPlaybackState();
            boolean ready=state==Player.STATE_READY;
            banner.removeCallbacks(hide);
            banner.setVisibility(View.VISIBLE);
            String hint=player.getPlayerError()!=null?"Unavailable · OK to retry":
                state==Player.STATE_ENDED?"Ended · OK to reload":ready?"Up / Down to switch · Back to channels":"Connecting…";
            banner.setText((index+1)+"    "+channels.get(index).name+"     •     "+hint);
            if(ready)banner.postDelayed(hide,3500);
        }
        public void onPlaybackStateChanged(int state){info();}
        public void onPlayerError(PlaybackException error){info();}
    }
}
