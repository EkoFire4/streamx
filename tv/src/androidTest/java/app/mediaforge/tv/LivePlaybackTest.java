package app.mediaforge.tv;

import androidx.media3.common.Player;
import androidx.media3.datasource.FileDataSource;
import androidx.media3.ui.PlayerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.util.concurrent.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class LivePlaybackTest {
    @Test public void rightTogglesAndPersistsFavourite(){
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                String key=Profiles.shelf(Profiles.active,"live-playlist-stars");
                try{
                    String previous=Vault.read(h,key);
                    try{
                        Vault.save(h,key,null);
                        var rows=java.util.Collections.singletonList(new LiveList.Channel("News","UK","https://example.org/news"));
                        for(boolean expected:new boolean[]{true,false}){
                            new LiveTv(h).browse(rows,0);
                            h.content.getChildAt(3).dispatchKeyEvent(new android.view.KeyEvent(0,android.view.KeyEvent.KEYCODE_DPAD_RIGHT));
                            new LiveTv(h).browse(rows,0);
                            String label=((android.widget.TextView)h.content.getChildAt(3)).getText().toString();
                            assertEquals(expected,label.startsWith("★"));
                        }
                    }finally{Vault.save(h,key,previous);}
                }catch(Exception e){throw new AssertionError(e);}
            });
        }
    }
    @Test public void decodeGeneratedHls()throws Exception{decode(false);}
    @Test public void returnToGuideAfterSwitch()throws Exception{decode(true);}
    private void decode(boolean guide)throws Exception{
        var inst=InstrumentationRegistry.getInstrumentation();
        var assets=inst.getContext().getAssets();
        File dir=new File(inst.getTargetContext().getCacheDir(),"live-test");
        assertTrue(dir.isDirectory()||dir.mkdirs());
        for(String file:assets.list("live")){
            try(InputStream in=assets.open("live/"+file);OutputStream out=new FileOutputStream(new File(dir,file))){
                byte[] bytes=new byte[4096];
                for(int n;(n=in.read(bytes))!=-1;)out.write(bytes,0,n);
            }
        }
        CountDownLatch frame=new CountDownLatch(1);

        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            try{
                screen.onActivity(h->{
                    String url=new File(dir,"sample.m3u8").toURI().toString();
                    LiveTv live=new LiveTv(h,new FileDataSource.Factory());
                    live.browse(java.util.Arrays.asList(new LiveList.Channel("One","Test",url),
                        new LiveList.Channel("Two","Test",url)),0);
                    if(guide){
                        live.guide=new XmlGuide();
                        ((android.widget.LinearLayout)h.content.getChildAt(2)).getChildAt(0).performClick();
                    }
                    h.content.getChildAt(guide?4:3).performClick();
                    android.view.ViewGroup root=h.liveDialog.findViewById(android.R.id.content);
                    PlayerView view=(PlayerView)root.getChildAt(0);
                    view.getPlayer().addListener(new Player.Listener(){
                        @Override public void onRenderedFirstFrame(){frame.countDown();}
                    });
                });
                assertTrue("No rendered HLS frame",frame.await(25,TimeUnit.SECONDS));
                inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_UP);
                inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
                inst.waitForIdleSync();
                screen.onActivity(h->assertSame(h.content.getChildAt(guide?5:4),h.content.findFocus()));
            }finally{screen.onActivity(h->{if(h.liveDialog!=null)h.liveDialog.dismiss();});}
        }
    }
}
