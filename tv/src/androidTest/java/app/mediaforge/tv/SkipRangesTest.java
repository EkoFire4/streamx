package app.mediaforge.tv;

import android.content.*;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.media3.extractor.metadata.id3.*;
import java.io.*;
import java.util.*;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class SkipRangesTest {
    private int kind(String name){
        return SkipRanges.kind(new ChapterFrame("1",0,5000,-1,-1,
            new Id3Frame[]{new TextInformationFrame("TIT2",null,Collections.singletonList(name))}));
    }
    @Test public void exactLabelsAndBounds(){
        assertEquals(0,kind("Opening Credits"));
        assertEquals(1,kind("End credits"));
        assertEquals(-1,kind("Post credits scene"));
        assertEquals(-1,kind("Introduction to physics"));
        assertFalse(SkipRanges.valid(0,10000,10000));
        assertFalse(SkipRanges.valid(2000,12000,10000));
        assertFalse(SkipRanges.valid(5000,1000,10000));
        assertTrue(SkipRanges.valid(6000,10000,10000));
    }
    @Test public void savedIntroSeeksOnceDuringPlayback()throws Exception{
        var inst=InstrumentationRegistry.getInstrumentation();
        Context c=inst.getTargetContext();
        String id=UUID.randomUUID().toString(),media="tt9987123:2:5";
        JSONObject job=new JSONObject().put("dir",c.getFilesDir().getAbsolutePath()).put("job",id)
            .put("title","Skip test").put("media",media);
        File file=Transfers.file(c,job,true);
        try(InputStream in=inst.getContext().getAssets().open("tracks.mp4");FileOutputStream out=new FileOutputStream(file)){
            byte[] bytes=new byte[8192];int n;
            while((n=in.read(bytes))!=-1)out.write(bytes,0,n);
        }
        Vault.save(c,"job-"+id,job.put("size",file.length()).toString());
        String old=Vault.read(c,SkipRanges.key());
        try(ActivityScenario<Player> screen=ActivityScenario.launch(new Intent(c,Player.class).putExtra("job",id))){
            boolean[] ready={false};
            for(int i=0;i<150&&!ready[0];i++){
                screen.onActivity(a->ready[0]=a.menu.player.isPlaying()&&a.hasWindowFocus());
                if(!ready[0])Thread.sleep(100);
            }
            assertTrue(ready[0]);
            screen.onActivity(a->{
                try{
                    a.skips.mark(0,0);a.skips.mark(0,6000);
                    a.skips.reset();a.skips.enabled[0]=true;a.skips.ready();
                    assertEquals(6000,a.skips.end[0]);
                    a.view.removeCallbacks(a.skips);
                    a.skips.run();
                    assertTrue(a.skips.used[0]);
                    assertTrue(a.menu.player.getCurrentPosition()>=6000);
                    a.menu.player.seekTo(1000);
                }catch(Exception e){throw new AssertionError(e);}
            });
            Thread.sleep(1100);
            screen.onActivity(a->assertTrue(a.menu.player.getCurrentPosition()<6000));
        }finally{
            Vault.save(c,SkipRanges.key(),old);
            Transfers.remove(c,id);
        }
    }
}
