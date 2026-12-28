package app.mediaforge.tv;

import android.app.Activity;
import android.os.Bundle;
import android.view.*;
import android.widget.Toast;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import android.net.Uri;
import org.json.JSONObject;

public final class Player extends Activity {
    private ExoPlayer engine;
    private PlayerView view;
    private long position;
    private String key,title;
    private boolean rendered,ended;
    private void checkpoint(){
        if(!rendered||engine==null)return;
        try{Library.progress(this,key,title,engine.getCurrentPosition(),engine.getDuration(),ended);}
        catch(Exception e){Toast.makeText(this,"Could not save progress",Toast.LENGTH_SHORT).show();}
    }
    private final Runnable tick=new Runnable(){
        public void run(){
            if(engine==null)return;
            if(engine.isPlaying())checkpoint();
            view.postDelayed(this,15000);
        }
    };
    public void onCreate(Bundle b){
        super.onCreate(b);
        String job=getIntent().getStringExtra("job");
        key=job==null?getIntent().getStringExtra("media"):"offline-"+job;
        title=getIntent().getStringExtra("title");
        try{
            if(job!=null)title=Transfers.load(this,job).optString("title","Offline");
            JSONObject row=key==null?null:Library.find(this,Library.WATCH,key);
            if(row!=null)position=row.optLong("position");
        }catch(Exception ignored){}
        if(b!=null)position=b.getLong("position");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        view=new PlayerView(this);
        setContentView(view);
        int unit=Math.round(24*getResources().getDisplayMetrics().density);
        android.widget.ImageView logo=new android.widget.ImageView(this);
        logo.setImageResource(R.drawable.mark);
        android.widget.FrameLayout.LayoutParams badge=new android.widget.FrameLayout.LayoutParams(
            unit*2,unit*3/2,Gravity.TOP|Gravity.START);
        badge.setMargins(unit,unit,unit,unit);
        view.addView(logo,badge);
        logo.setVisibility(View.INVISIBLE);
        view.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener)visibility->
            logo.setVisibility(visibility));
        view.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);
        android.widget.ProgressBar spinner=view.findViewById(androidx.media3.ui.R.id.exo_buffering);
        if(spinner!=null)spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Home.GOLD));
        View timeline=view.findViewById(androidx.media3.ui.R.id.exo_progress);
        if(timeline instanceof androidx.media3.ui.DefaultTimeBar){
            androidx.media3.ui.DefaultTimeBar bar=(androidx.media3.ui.DefaultTimeBar)timeline;
            bar.setPlayedColor(Home.GOLD);
            bar.setScrubberColor(Home.GOLD);
        }
    }
    protected void onStart(){
        super.onStart();
        try{
            String id=getIntent().getStringExtra("job");
            Uri uri;
            if(id!=null)uri=Uri.fromFile(Transfers.file(this,Transfers.load(this,id),true));
            else{
                String url=getIntent().getStringExtra("url");
                if(!Addons.https(url))throw new IllegalArgumentException();
                uri=Uri.parse(url);
            }
            engine=new ExoPlayer.Builder(this).build();
            view.setPlayer(engine);view.requestFocus();
            engine.addListener(new androidx.media3.common.Player.Listener(){
                public void onRenderedFirstFrame(){rendered=true;}
                public void onPlaybackStateChanged(int state){
                    ended=state==androidx.media3.common.Player.STATE_ENDED;
                    if(ended)checkpoint();
                }
                public void onPlayerError(PlaybackException error){
                    Toast.makeText(Player.this,"Playback failed. Try another format or refresh sources.",Toast.LENGTH_LONG).show();
                    finish();
                }
            });
            rendered=false;view.postDelayed(tick,15000);
            engine.setMediaItem(MediaItem.fromUri(uri));engine.seekTo(position);engine.prepare();engine.play();
        }catch(Exception e){finish();}
    }
    protected void onSaveInstanceState(Bundle b){b.putLong("position",engine==null?position:engine.getCurrentPosition());super.onSaveInstanceState(b);}
    protected void onStop(){
        view.removeCallbacks(tick);checkpoint();
        if(engine!=null){position=engine.getCurrentPosition();view.setPlayer(null);engine.release();engine=null;}
        super.onStop();
    }
}
