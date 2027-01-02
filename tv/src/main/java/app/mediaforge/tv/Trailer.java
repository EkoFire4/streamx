package app.mediaforge.tv;

import android.graphics.Color;
import android.graphics.drawable.*;
import android.view.*;
import android.webkit.*;
import android.widget.FrameLayout;
import org.json.*;

/** One preview per foreground catalogue. Only validated video IDs enter the player. */
final class Trailer {
    private final Home home;
    private final FrameLayout frame;
    private WebView player;
    private FrameLayout nativeLayer;
    private androidx.media3.exoplayer.ExoPlayer nativePlayer;
    private TextureView texture;
    private Runnable deadline;
    void background(FrameLayout layer){nativeLayer=layer;}
    static String direct(JSONObject meta){
        JSONArray streams=meta.optJSONArray("trailerStreams");
        if(streams!=null)for(int i=0;i<streams.length();i++){
            JSONObject item=streams.optJSONObject(i);
            if(item==null||item.has("behaviorHints")&&item.optJSONObject("behaviorHints")!=null&&item.optJSONObject("behaviorHints").has("proxyHeaders"))continue;
            String url=item.optString("url");
            if(Addons.https(url)&&android.net.Uri.parse(url).getPath().toLowerCase(java.util.Locale.ROOT).matches(".*[.](mp4|webm|m4v)"))return url;
        }
        return null;
    }
    void nativePreview(androidx.media3.common.MediaItem item){
        try{
            texture=new TextureView(home);texture.setAlpha(0f);
            nativeLayer.addView(texture,new FrameLayout.LayoutParams(-1,-1));
            androidx.media3.exoplayer.ExoPlayer engine=new androidx.media3.exoplayer.ExoPlayer.Builder(home).setMediaSourceFactory(SecureMedia.factory(home)).build();
            nativePlayer=engine;
            engine.setVideoTextureView(texture);
            engine.setVolume(home.getSharedPreferences("prefs",0).getBoolean("trailerSound",false)?1f:0f);
            deadline=()->{if(engine==nativePlayer)stop();};
            home.ui.postDelayed(deadline,15000);
            engine.addListener(new androidx.media3.common.Player.Listener(){
                public void onVideoSizeChanged(androidx.media3.common.VideoSize size){
                    if(engine!=nativePlayer||size.height<=0||size.width<=0)return;
                    float aspect=size.width*size.pixelWidthHeightRatio/size.height;
                    float ratio=aspect*nativeLayer.getHeight()/Math.max(1,nativeLayer.getWidth());
                    texture.setScaleX(Math.max(1f,ratio));texture.setScaleY(Math.max(1f,1f/ratio));
                }
                public void onRenderedFirstFrame(){
                    if(engine!=nativePlayer)return;
                    home.ui.removeCallbacks(deadline);
                    texture.animate().alpha(1f).setDuration(420).start();
                }
                public void onPlayerError(androidx.media3.common.PlaybackException error){if(engine==nativePlayer)stop();}
                public void onPlaybackStateChanged(int state){
                    if(engine==nativePlayer&&state==androidx.media3.common.Player.STATE_ENDED)stop();
                }
            });
            engine.setMediaItem(item);engine.prepare();engine.play();
        }catch(RuntimeException unavailable){stop();}
    }
    private Runnable pending;
    private static final String BASE="https://app.mediaforge.tv/";
    interface Layout { void update(PreviewFit fit); }
    private final Layout layout;
    Trailer(Home h,FrameLayout f,Layout l){home=h;frame=f;layout=l;}

    static String video(JSONObject meta){
        for(String key:new String[]{"trailers","trailerStreams"}){
            JSONArray rows=meta.optJSONArray(key);
            if(rows==null)continue;
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.optJSONObject(i);
                if(row==null||!"Trailer".equalsIgnoreCase(row.optString("type","Trailer")))continue;
                String id=row.optString("ytId",row.optString("source",""));
                if(id.matches("[A-Za-z0-9_-]{11}"))return id;
            }
        }
        return null;
    }
    void stop(){
        if(pending!=null)home.ui.removeCallbacks(pending);
        pending=null;
        if(deadline!=null)home.ui.removeCallbacks(deadline);
        if(nativePlayer!=null){
            androidx.media3.exoplayer.ExoPlayer oldEngine=nativePlayer;nativePlayer=null;oldEngine.release();
        }
        if(texture!=null){nativeLayer.removeView(texture);texture=null;}
        WebView old=player;
        player=null;
        if(old!=null){
            layout.update(null);
            frame.removeView(old);
            old.destroy();
        }
    }
    // Match the black Home backing at the player boundary. Leave the centre
    // clear and taper vertically before the usual caption and logo positions.
    static Drawable homeEdges(){
        GradientDrawable left=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{Color.BLACK,0xad000000,0x43000000,0x0d000000,0,0,0,0,0,0,0,0,0});
        int[] vertical=new int[13];
        vertical[0]=vertical[12]=Color.BLACK;
        vertical[1]=vertical[11]=0x44000000;
        return new LayerDrawable(new Drawable[]{left,
            new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,vertical)});
    }
    void schedule(JSONObject meta,View target){
        stop();
        String id=video(meta);
        String direct=nativeLayer==null?null:direct(meta);
        if((id==null&&direct==null)||!home.getSharedPreferences("prefs",0).getBoolean("trailers",true))return;
        pending=()->{
            if(!target.hasFocus()||!target.isShown()||!home.hasWindowFocus())return;
            if(direct!=null){nativePreview(androidx.media3.common.MediaItem.fromUri(direct));return;}
            PreviewFit fit=new PreviewFit(frame.getWidth(),frame.getHeight(),home.getResources().getDisplayMetrics().density,nativeLayer!=null);
            if(fit.width==0)return;
            try{
                WebView web=new WebView(home);
                player=web;
                web.setFocusable(false);
                web.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
                web.setBackgroundColor(Color.TRANSPARENT);
                WebSettings settings=web.getSettings();
                settings.setAllowFileAccess(false);
                settings.setAllowContentAccess(false);
                settings.setJavaScriptEnabled(true);
                settings.setMediaPlaybackRequiresUserGesture(false);
                settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
                web.setWebViewClient(new WebViewClient(){
                    @Override public boolean shouldOverrideUrlLoading(WebView v,String url){return true;}
                    @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail d){
                        if(player==v)stop();
                        return true;
                    }
                });
                FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(fit.width,fit.height,Gravity.RIGHT|Gravity.CENTER_VERTICAL);
                params.rightMargin=fit.inset;
                if(nativeLayer!=null){
                    web.setForeground(homeEdges());
                    web.setVerticalScrollBarEnabled(false);
                    web.setHorizontalScrollBarEnabled(false);
                }
                layout.update(fit);
                frame.addView(web,params);
                web.setAlpha(0f);
                if(nativeLayer==null)web.animate().alpha(1f).setDuration(350).start();
                boolean sound=home.getSharedPreferences("prefs",0).getBoolean("trailerSound",false);
                web.loadDataWithBaseURL(BASE,html(id,sound),"text/html","UTF-8",null);
                monitor(web,30);
            }catch(RuntimeException unavailable){stop();}
        };
        home.ui.postDelayed(pending,Timing.TRAILER.millis(home));
    }
    private void monitor(WebView web,int remaining){
        pending=()->{
            if(web!=player)return;
            web.evaluateJavascript("window.previewState",state->{
                if(web!=player)return;
                if("-1".equals(state)||remaining<=0)stop();
                else {
                    boolean playing="1".equals(state);
                    if(playing&&nativeLayer!=null&&web.getAlpha()==0f)
                        web.animate().alpha(1f).setDuration(350).start();
                    monitor(web,playing?30:remaining-1);
                }
            });
        };
        home.ui.postDelayed(pending,500);
    }
    private static String html(String id,boolean sound){
        return "<!doctype html><meta name='viewport' content='width=device-width, initial-scale=1'>"+
            "<style>html,body,#video{margin:0;width:100%;height:100%;overflow:hidden}</style>"+
            "<div id='video'></div><script>window.previewState=0;function onYouTubeIframeAPIReady(){"+
            "window.previewPlayer=new YT.Player('video',{videoId:'"+id+"',playerVars:{playsinline:1,controls:0,origin:location.origin},"+
            "events:{onReady:function(e){"+(sound?"":"e.target.mute();")+"e.target.playVideo()},"+
            "onError:function(){previewState=-1},onAutoplayBlocked:function(){previewState=-1},"+
            "onStateChange:function(e){previewState=e.data===0?-1:e.data===1?1:0}}})}</script>"+
            "<script src='https://www.youtube.com/iframe_api'></script>";
    }
}
