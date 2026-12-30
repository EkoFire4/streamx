package app.mediaforge.tv;

import androidx.test.core.app.ActivityScenario;
import java.util.UUID;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class WatchlistsTest {
    @Test public void coverLeadsBoundedShelf()throws Exception{
        JSONObject list=new JSONObject().put("_pinned",true);
        for(int i=0;i<20;i++){
            String id="tt"+(1200000+i);
            list.put(id,new JSONObject().put("id",id).put("type","movie").put("title","Movie "+(100+i)));
        }
        list.put("_cover","tt1200019");
        org.json.JSONArray shelf=Watchlists.shelf(list);
        assertEquals(16,shelf.length());
        assertEquals("tt1200019",shelf.getJSONObject(0).getString("key"));
        assertEquals(20,Watchlists.titles(list).size());
        list.remove("tt1200019");
        assertEquals("tt1200000",Watchlists.shelf(list).getJSONObject(0).getString("key"));
        assertEquals("",Watchlists.artwork("https://example.org",false));
    }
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
                    lists.pin("Family",true);
                    lists.name("Renamed","Family",null);
                    assertTrue(Watchlists.pinned(new Watchlists(h).lists.getJSONObject("Renamed")));
                    lists.pin("Other",true);
                    for(String n:new String[]{"A","B","C"})lists.name(n,null,null);
                    lists.pin("A",true);lists.pin("B",true);
                    try{lists.pin("C",true);fail();}catch(Api.Failure expected){}
                    lists.pin("A",false);lists.pin("C",true);
                    lists.open("Renamed");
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
