package app.mediaforge.tv;

import android.os.Handler;
import android.os.Looper;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import java.util.ArrayDeque;
import java.util.List;

/** Single-item playback only. Candidates never become a playlist. */
final class Recovery implements Player.Listener {
    interface Callback {
        void switching(MediaItem next,long position);
        void exhausted();
    }
    private final Player player;
    private final ArrayDeque<MediaItem> remaining;
    private final Callback callback;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final long timeout;
    private boolean pending,closed,frame;
    boolean manual;
    private final Runnable stalled=()->failed();
    Recovery(Player player,List<MediaItem> alternatives,Callback callback,long timeout){
        this.player=player;
        remaining=new ArrayDeque<>(alternatives);
        this.callback=callback;
        this.timeout=timeout;
        player.addListener(this);
    }
    void close(){
        closed=true;
        handler.removeCallbacksAndMessages(null);
        player.removeListener(this);
    }
    private void monitor(){
        handler.removeCallbacks(stalled);
        int state=player.getPlaybackState();
        if(!pending&&!closed&&player.getPlayWhenReady()&&
            (state==Player.STATE_BUFFERING||(!frame&&state==Player.STATE_READY)))
            handler.postDelayed(stalled,timeout);
    }
    @Override public void onPlayWhenReadyChanged(boolean ready,int reason){monitor();}
    @Override public void onPlaybackStateChanged(int state){monitor();}
    @Override public void onRenderedFirstFrame(){frame=true;monitor();}
    @Override public void onPlayerError(PlaybackException error){failed();}
    int available(){return closed||pending?0:remaining.size();}
    void next(){
        if(available()>0){manual=true;switchSource(player.getPlayWhenReady());}
    }
    private void failed(){switchSource(true);}
    private void switchSource(boolean play){
        if(closed||pending)return;
        pending=true;
        handler.removeCallbacks(stalled);
        long position=Math.max(0,player.getCurrentPosition());
        handler.post(()->{
            if(closed)return;
            MediaItem next=remaining.poll();
            if(next==null){close();callback.exhausted();return;}
            callback.switching(next,position);
            manual=false;
            frame=false;
            player.setMediaItem(next,position);
            player.prepare();
            player.setPlayWhenReady(play);
            pending=false;
            monitor();
        });
    }
}
