package app.mediaforge.tv;

import android.content.Context;
import android.content.pm.*;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ProfilesTest {
    @Test public void isolatedLibrariesAndPinGate()throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String before=Vault.read(c,Profiles.RECORD),original=Vault.read(c,Library.LIST);
        String guest="test-guest";
        try{
            Profiles.active="owner";
            Library.update(c,Library.LIST,"tt1234567",new JSONObject().put("title","Private"));
            JSONArray profiles=Profiles.all(c);
            profiles.getJSONObject(0).put("pin","453212");
            profiles.put(new JSONObject().put("id",guest).put("name","Guest"));
            Vault.save(c,Profiles.RECORD,profiles.toString());
            assertFalse(Profiles.verify(c,"owner","1111"));
            assertTrue(Profiles.verify(c,"owner","453212"));
            assertFalse(c.getSharedPreferences("secure",0).getString(Profiles.RECORD,"").contains("453212"));
            try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
                screen.onActivity(a->{
                    assertFalse(Profiles.unlocked);
                    assertFalse(a.sidebar.isShown());
                    a.content.getChildAt(2).performClick();
                    assertFalse(Profiles.unlocked);
                    a.onBackPressed();
                    a.content.getChildAt(3).performClick();
                    assertEquals(guest,Profiles.active);
                });
                assertNull(Library.find(c,Library.LIST,"tt1234567"));
                Library.progress(c,"tt1234567","Guest",12000,100000,false);
                assertNotNull(Library.find(c,Library.WATCH,"tt1234567"));
            }
            Profiles.active="owner";
            assertNotNull(Library.find(c,Library.LIST,"tt1234567"));
            for(int i=0;i<5;i++)assertFalse(Profiles.verify(c,"owner","0000"));
            try{Profiles.verify(c,"owner","453212");fail("Expected PIN timeout");}
            catch(Api.Failure expected){}
        }finally{
            Profiles.active="owner";Profiles.unlocked=false;
            Vault.save(c,Profiles.RECORD,before);Vault.save(c,Library.LIST,original);
            Vault.save(c,Profiles.shelf(guest,Library.WATCH),null);
        }
    }
    @Test public void upgradePolicy()throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        PackageInfo local=Updates.installed(c);
        PackageInfo candidate=c.getPackageManager().getPackageArchiveInfo(c.getPackageCodePath(),PackageManager.GET_SIGNATURES);
        assertNotNull(candidate);
        assertFalse(Updates.trusted(local,candidate,local.versionCode));
        int version=local.versionCode+1;
        candidate.versionCode=version;
        assertTrue(Updates.trusted(local,candidate,version));
        assertFalse(Updates.trusted(local,candidate,version+1));
        candidate.packageName="other.app";
        assertFalse(Updates.trusted(local,candidate,version));
        candidate.packageName=local.packageName;
        candidate.signatures=new Signature[]{new Signature(new byte[]{1,2})};
        assertFalse(Updates.trusted(local,candidate,version));
    }
}
