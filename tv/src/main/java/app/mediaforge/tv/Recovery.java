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
    static final class StallWindow {
        private final ArrayDeque<Long> events=new ArrayDeque<>();
        void reset(){events.clear();}
        boolean record(long now){
            while(!events.isEmpty()&&now-events.peekFirst()>60000L)events.removeFirst();
            events.addLast(now);
            return events.size()>=3;
        }
    }
    private final StallWindow window=new StallWindow();
    private final boolean repeated;
    private boolean pending,closed,frame,seeking;
    private void countStall(){
        if(!closed&&!pending&&player.getPlayWhenReady()&&player.getPlaybackState()==Player.STATE_BUFFERING
                &&window.record(android.os.SystemClock.uptimeMillis())&&!remaining.isEmpty())failed();
    }
    private final Runnable count=this::countStall;
    boolean manual;
    private final Runnable stalled=()->failed();
    Recovery(Player player,List<MediaItem> alternatives,Callback callback,long timeout){
        this(player,alternatives,callback,timeout,false);
    }
    Recovery(Player player,List<MediaItem> alternatives,Callback callback,long timeout,boolean repeated){
        this.repeated=repeated;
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
    private void resetStalls(){
        handler.removeCallbacks(count);
        window.reset();
    }
    @Override public void onPositionDiscontinuity(Player.PositionInfo oldPosition,Player.PositionInfo newPosition,int reason){
        if(reason==Player.DISCONTINUITY_REASON_SEEK||reason==Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT){
            resetStalls();
            seeking=player.getPlaybackState()==Player.STATE_BUFFERING;
            monitor();
        }
    }
    @Override public void onPlayWhenReadyChanged(boolean ready,int reason){
        if(!ready)resetStalls();
        monitor();
    }
    @Override public void onPlaybackStateChanged(int state){
        handler.removeCallbacks(count);
        if(state==Player.STATE_READY)seeking=false;
        if(repeated&&frame&&!seeking&&!pending&&!closed&&!remaining.isEmpty()
                &&state==Player.STATE_BUFFERING&&player.getPlayWhenReady())handler.postDelayed(count,3000);
        monitor();
    }
    @Override public void onRenderedFirstFrame(){frame=true;monitor();}
    @Override public void onPlayerError(PlaybackException error){failed();}
    int available(){return closed||pending?0:remaining.size();}
    void next(){
        if(available()>0){manual=true;switchSource(player.getPlayWhenReady());}
    }
    private void failed(){switchSource(player.getPlayWhenReady());}
    private void switchSource(boolean play){
        if(closed||pending)return;
        pending=true;
        resetStalls();
        seeking=false;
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
