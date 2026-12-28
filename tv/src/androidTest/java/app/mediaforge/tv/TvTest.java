package app.mediaforge.tv;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import android.content.Context;
import org.junit.Test;
import static org.junit.Assert.*;
public class TvTest {
    @Test public void navigation(){
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(a->{
                assertNotNull(a.getCurrentFocus());
                a.settings();assertTrue(a.content.getChildAt(2).hasFocus());
                a.search();a.downloads();assertNotNull(a.content);
            });
        }
    }
    @Test public void manifestsAndSecrets() throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        Vault.save(c,"test","private-fixture");
        assertFalse(c.getSharedPreferences("secure",0).getString("test","").contains("private-fixture"));
        assertEquals("private-fixture",Vault.read(c,"test"));
        Vault.save(c,"test",null);
        assertEquals("https://example.org/a/test/",Addons.base("stremio://example.org/a/test/manifest.json"));
        assertFalse(Addons.https("http://example.org"));
    }
}
