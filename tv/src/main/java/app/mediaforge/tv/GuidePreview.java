package app.mediaforge.tv;

import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;

/** One muted preview. Delay opening until the remote has settled. */
final class GuidePreview extends FrameLayout {
    private final Home h;
    private final boolean enabled,compatibility;
    private final TextView label;
    private final PlayerView surface;
    private ExoPlayer player;
    private LiveList.Channel channel;
    private final Runnable launch=this::start;
    GuidePreview(Home home,boolean allowHttp){
        super(home);h=home;compatibility=allowHttp;
        enabled=h.getSharedPreferences("prefs",0).getBoolean("guidePreview",false);
        setBackground(h.bg(0xff162840));setClipToOutline(true);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        surface=new PlayerView(h);surface.setUseController(false);surface.setVisibility(GONE);
        addView(surface,-1,-1);
        label=h.text("",16,Home.WHITE);label.setGravity(Gravity.CENTER);
        addView(label,-1,-1);
    }
    void select(LiveList.Channel next){
        if(channel==next)return;
        stop();channel=next;label.setText(next.name);
        if(enabled)h.ui.postDelayed(launch,900);
    }
    private void start(){
        if(h.guidePreview!=this||channel==null||!isAttachedToWindow())return;
        boolean hls=LiveTv.preferHls(channel.url);
        player=new ExoPlayer.Builder(h).setMediaSourceFactory(new DefaultMediaSourceFactory(
            LiveTv.playbackSource(compatibility))).build();
        player.setVolume(0);
        surface.setPlayer(player);surface.setVisibility(VISIBLE);
        player.addListener(new androidx.media3.common.Player.Listener(){
            public void onRenderedFirstFrame(){label.setVisibility(GONE);}
            public void onPlayerError(PlaybackException error){stop();}
        });
        player.setMediaItem(new MediaItem.Builder().setUri(LiveEndpoint.variant(channel.url,hls))
            .setMimeType(hls?MimeTypes.APPLICATION_M3U8:MimeTypes.VIDEO_MP2T).build());
        player.prepare();player.play();
    }
    void stop(){
        h.ui.removeCallbacks(launch);
        surface.setPlayer(null);surface.setVisibility(GONE);label.setVisibility(VISIBLE);
        if(player!=null){player.release();player=null;}
        channel=null;
    }
}
