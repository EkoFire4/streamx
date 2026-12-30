package app.mediaforge.tv;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.UUID;
import org.junit.Test;
import static org.junit.Assert.*;

public class ScenesTest {
    @Test public void orderedPrivateAndSeparate()throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String before=Profiles.active,profile=UUID.randomUUID().toString(),episode="tt1234567:1:2";
        try{
            Profiles.active=profile;
            assertTrue(Scenes.change(c,episode,8199,true));
            assertFalse(Scenes.change(c,episode,8999,true));
            assertTrue(Scenes.change(c,episode,2300,true));
            assertArrayEquals(new long[]{2000,8000},Scenes.read(c,episode));
            assertEquals(0,Scenes.read(c,"tt1234567:1:3").length);
            assertFalse(c.getSharedPreferences("secure",0).getString(Scenes.key(),"").contains(episode));
            Profiles.active=profile+"-other";
            assertEquals(0,Scenes.read(c,episode).length);
            Profiles.active=profile;
            assertTrue(Scenes.change(c,episode,2000,false));
            assertArrayEquals(new long[]{8000},Scenes.read(c,episode));
            assertTrue(Scenes.change(c,episode,8000,false));
            assertNull(Vault.read(c,Scenes.key()));
        }finally{Profiles.active=before;Vault.save(c,Profiles.shelf(profile,"scene-bookmarks"),null);}
    }
}
