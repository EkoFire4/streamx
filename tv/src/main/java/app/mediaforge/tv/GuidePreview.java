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
    private final LiveTv live;
    private boolean hls,retried;
    private final Runnable timeout=()->failed(null);
    private LiveList.Channel channel;
    private final Runnable launch=this::start;
    GuidePreview(Home home,LiveTv live){
        super(home);h=home;this.live=live;compatibility=live.allowHttp();
        enabled=h.getSharedPreferences("prefs",0).getBoolean("guidePreview",true);
        setBackground(h.bg(0xff162840));setClipToOutline(true);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        surface=new PlayerView(h);surface.setUseController(false);surface.setVisibility(GONE);
        addView(surface,-1,-1);
        label=h.text("",16,Home.WHITE);label.setGravity(Gravity.CENTER);
        addView(label,-1,-1);
    }
    void select(LiveList.Channel next){
        if(channel==next)return;
        stop();channel=next;retried=false;
        Boolean known=live.renderedFormats.get(next);
        hls=known!=null?known:LiveTv.preferHls(next.url);
        label.setText(enabled?"Tuning…":"Preview off");
        if(enabled)h.ui.postDelayed(launch,900);
    }
    private void start(){
        if(h.guidePreview!=this||channel==null||!isAttachedToWindow())return;

        player=new ExoPlayer.Builder(h).setMediaSourceFactory(new DefaultMediaSourceFactory(
            live.previewSource(compatibility))).build();
        ExoPlayer current=player;
        h.ui.postDelayed(timeout,22000);
        player.setVolume(0);
        surface.setPlayer(player);surface.setVisibility(VISIBLE);
        player.addListener(new androidx.media3.common.Player.Listener(){
            public void onRenderedFirstFrame(){
                if(player!=current)return;
                h.ui.removeCallbacks(timeout);live.renderedFormats.put(channel,hls);label.setVisibility(GONE);
            }
            public void onPlayerError(PlaybackException error){if(player==current)h.ui.post(()->{if(player==current)failed(error);});}
        });
        player.setMediaItem(new MediaItem.Builder().setUri(LiveEndpoint.variant(channel.url,hls))
            .setMimeType(hls?MimeTypes.APPLICATION_M3U8:MimeTypes.VIDEO_MP2T).build());
        player.prepare();player.play();
    }
    private void failed(PlaybackException error){
        LiveList.Channel selected=channel;
        stop();
        boolean format=error==null||error.errorCode==PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED||
            error.errorCode==PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED||
            error.errorCode==PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED||
            error.errorCode==PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED;
        if(selected!=null&&!retried&&(format||!LiveEndpoint.variant(selected.url,hls).equals(LiveEndpoint.variant(selected.url,!hls)))){
            channel=selected;retried=true;hls=!hls;
            label.setText("Trying another format…");h.ui.post(launch);
        }else label.setText((error==null?"Preview timed out":LiveTv.reason(error))+"\nOK to watch");
    }
    void stop(){
        h.ui.removeCallbacks(timeout);
        h.ui.removeCallbacks(launch);
        surface.setPlayer(null);surface.setVisibility(GONE);label.setVisibility(VISIBLE);
        if(player!=null){player.release();player=null;}
        channel=null;
    }
}
