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

public final class Player extends Activity {
    private ExoPlayer engine;
    private PlayerView view;
    private long position;
    public void onCreate(Bundle b){
        super.onCreate(b);
        if(b!=null)position=b.getLong("position");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        view=new PlayerView(this);
        setContentView(view);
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
                public void onPlayerError(PlaybackException error){
                    Toast.makeText(Player.this,"Playback failed. Try another format or refresh sources.",Toast.LENGTH_LONG).show();
                    finish();
                }
            });
            engine.setMediaItem(MediaItem.fromUri(uri));engine.seekTo(position);engine.prepare();engine.play();
        }catch(Exception e){finish();}
    }
    protected void onSaveInstanceState(Bundle b){b.putLong("position",engine==null?position:engine.getCurrentPosition());super.onSaveInstanceState(b);}
    protected void onStop(){
        if(engine!=null){position=engine.getCurrentPosition();view.setPlayer(null);engine.release();engine=null;}
        super.onStop();
    }
}
