package app.mediaforge.tv;

import android.content.*;
import android.view.KeyEvent;
import android.widget.ListView;
import androidx.media3.common.C;
import androidx.media3.common.Tracks;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.util.UUID;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlaybackTest {
    @Test public void orderedEpisodes()throws Exception{
        JSONArray rows=new JSONArray("[{season:2,episode:1},{season:1,episode:2},{season:1,episode:1}]");
        assertEquals("tt1234567:1:2",NextEpisode.select("tt1234567:1:1","Series",rows).id);
        assertEquals("tt1234567:2:1",NextEpisode.select("tt1234567:1:2","Series",rows).id);
        assertNull(NextEpisode.select("tt1234567:2:1","Series",rows));
        assertNull(NextEpisode.select("tt1234567","Movie",rows));
        assertNull(NextEpisode.select("tt1234567:1:1","Series",new JSONArray("[{season:1,episode:3}]")));
    }
    private void choose(Player a,int index){
        ListView list=a.menu.dialog.getListView();
        list.performItemClick(list.getChildAt(index),index,index);
    }
    private boolean selected(Player a,int type,String language){
        for(Tracks.Group g:a.menu.player.getCurrentTracks().getGroups())
            if(g.getType()==type)for(int i=0;i<g.length;i++)
                if(g.isTrackSelected(i)&&language.equals(g.getTrackFormat(i).language))return true;
        return false;
    }
    @Test public void remoteTracksAndCountdown()throws Exception{
        android.app.Instrumentation inst=InstrumentationRegistry.getInstrumentation();
        Context c=inst.getTargetContext();
        String id=UUID.randomUUID().toString();
        JSONObject job=new JSONObject().put("dir",c.getFilesDir().getAbsolutePath()).put("job",id)
            .put("title","Test").put("media","tt1234567:1:2");
        File file=Transfers.file(c,job,true);
        try(InputStream in=inst.getContext().getAssets().open("tracks.mp4");FileOutputStream out=new FileOutputStream(file)){
            byte[] bytes=new byte[8192];int n;
            while((n=in.read(bytes))!=-1)out.write(bytes,0,n);
        }
        Vault.save(c,"job-"+id,job.put("size",file.length()).toString());
        try(ActivityScenario<Player> screen=ActivityScenario.launch(new Intent(c,Player.class).putExtra("job",id))){
            NextEpisode next=NextEpisode.lookup(c,"tt1234567:1:1","Test",true);
            assertEquals(id,next.job);
            assertNull(NextEpisode.lookup(c,"tt1234567:1:2","Test",true));
            java.util.concurrent.CountDownLatch ready=new java.util.concurrent.CountDownLatch(1);
            screen.onActivity(a->{
                var p=a.menu.player;
                if(p.getPlaybackState()==androidx.media3.common.Player.STATE_READY)ready.countDown();
                p.addListener(new androidx.media3.common.Player.Listener(){
                    public void onPlaybackStateChanged(int state){if(state==androidx.media3.common.Player.STATE_READY)ready.countDown();}
                });
            });
            assertTrue(ready.await(15,java.util.concurrent.TimeUnit.SECONDS));
            screen.onActivity(a->a.menu.player.pause());
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_MENU);inst.waitForIdleSync();
            screen.onActivity(a->{assertTrue(a.menu.dialog.isShowing());choose(a,0);});
            inst.waitForIdleSync();
            screen.onActivity(a->{assertEquals(3,a.menu.dialog.getListView().getCount());choose(a,2);});
            inst.waitForIdleSync();
            screen.onActivity(a->a.menu.tracks(C.TRACK_TYPE_TEXT));
            inst.waitForIdleSync();
            screen.onActivity(a->choose(a,1));
            Thread.sleep(800);
            screen.onActivity(a->{
                assertTrue("French audio",selected(a,C.TRACK_TYPE_AUDIO,"fr"));
                assertTrue("English subtitles",selected(a,C.TRACK_TYPE_TEXT,"en"));
                a.menu.speed();
            });
            inst.waitForIdleSync();
            screen.onActivity(a->{choose(a,4);assertEquals(1.5f,a.menu.player.getPlaybackParameters().speed,0f);a.offer(next);});
            inst.waitForIdleSync();
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);inst.waitForIdleSync();
            screen.onActivity(a->{assertFalse(a.countdown.isShowing());assertFalse(a.isFinishing());});
        }finally{Transfers.remove(c,id);}
    }
}
