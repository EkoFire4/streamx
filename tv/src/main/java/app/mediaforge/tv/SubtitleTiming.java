package app.mediaforge.tv;

import android.content.Context;
import android.os.Looper;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlaybackException;
import androidx.media3.exoplayer.ForwardingRenderer;
import androidx.media3.exoplayer.Renderer;
import androidx.media3.exoplayer.text.TextOutput;
import java.util.ArrayList;

/** Adjust only the text renderer's clock. Positive offsets show cues later. */
final class SubtitleTiming extends DefaultRenderersFactory {
    private volatile int delayMs;
    SubtitleTiming(Context context){super(context);}
    int delay(){return delayMs;}
    void set(int ms){delayMs=Math.max(-5000,Math.min(5000,ms));}
    @Override protected void buildTextRenderers(Context context,TextOutput output,Looper looper,
            int mode,ArrayList<Renderer> renderers){
        int start=renderers.size();
        super.buildTextRenderers(context,output,looper,mode,renderers);
        for(int i=start;i<renderers.size();i++){
            renderers.set(i,new ForwardingRenderer(renderers.get(i)){
                @Override public void render(long positionUs,long realtimeUs)throws ExoPlaybackException{
                    super.render(positionUs-delayMs*1000L,realtimeUs);
                }
                @Override public void resetPosition(long positionUs)throws ExoPlaybackException{
                    super.resetPosition(positionUs-delayMs*1000L);
                }
            });
        }
    }
}
