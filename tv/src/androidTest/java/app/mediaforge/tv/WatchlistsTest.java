package app.mediaforge.tv;

import androidx.test.core.app.ActivityScenario;
import java.util.UUID;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class WatchlistsTest {
    @Test public void collectionsPersistAndStayPrivate(){
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                String old=Profiles.active,profile=UUID.randomUUID().toString();
                try{
                    Profiles.active=profile;
                    Watchlists lists=new Watchlists(h);
                    JSONObject item=new JSONObject().put("id","tt1234567").put("title","Example").put("type","series");
                    lists.name(" Weekend ",null,item);
                    lists.name("Family","Weekend",null);
                    lists.name("Other",null,item);
                    try{lists.name("family",null,null);fail();}catch(Api.Failure expected){}
                    assertEquals(2,new Watchlists(h).names().size());
                    assertEquals("series",new Watchlists(h).lists.getJSONObject("Family").getJSONObject("tt1234567").getString("type"));
                    assertFalse(h.getSharedPreferences("secure",0).getString(lists.key,"").contains("Family"));
                    lists.open("Family");
                    assertTrue(((android.widget.TextView)h.getCurrentFocus()).getText().toString().contains("Example"));
                    Profiles.active=profile+"-other";
                    assertTrue(new Watchlists(h).names().isEmpty());
                    Vault.save(h,lists.key,null);
                }catch(Exception e){throw new AssertionError(e);}
                finally{Profiles.active=old;}
            });
        }
    }
}
