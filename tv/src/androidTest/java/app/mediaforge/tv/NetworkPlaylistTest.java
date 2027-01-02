package app.mediaforge.tv;

import androidx.media3.common.Player;
import androidx.media3.common.PlaybackException;
import androidx.media3.ui.PlayerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import android.view.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import static org.junit.Assert.*;

public class NetworkPlaylistTest {
    static final String URL="https://raw.githubusercontent.com/EkoFire4/streamx/test/ekovia-m3u-network/tv/src/androidTest/assets/live/channels.m3u";
    @Test public void httpsPlaylistToHlsFrame()throws Exception{watch(0);}
    @Test public void httpsPlaylistToTsFrame()throws Exception{watch(1);}
    private void watch(int position)throws Exception{
        var rows=LiveTv.fetch(URL);
        assertEquals(2,rows.size());
        assertTrue(rows.get(position).url.endsWith(position==0?"/sample.m3u8":"/sample0.ts"));
        CountDownLatch frame=new CountDownLatch(1);
        AtomicReference<String> failure=new AtomicReference<>();
        var c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String key=Profiles.shelf(Profiles.active,"live-playlist-recent");
        String prior=Vault.read(c,key);
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                LiveTv live=new LiveTv(h);
                live.browse(rows,position);
                h.content.getChildAt(3+position).performClick();
                ViewGroup root=h.liveDialog.findViewById(android.R.id.content);
                PlayerView view=(PlayerView)root.getChildAt(0);
                view.getPlayer().addListener(new Player.Listener(){
                    @Override public void onPlayerError(PlaybackException e){
                        failure.set(LiveTv.diagnostic(e,position==0));
                    }
                    @Override public void onRenderedFirstFrame(){frame.countDown();}
                });
            });
            boolean ok=frame.await(45,TimeUnit.SECONDS);
            screen.onActivity(h->{if(h.liveDialog!=null)h.liveDialog.dismiss();});
            assertTrue("No rendered frame. "+failure.get(),ok);
        }finally{Vault.save(c,key,prior);}
    }
}
