package app.mediaforge.tv;

import android.content.Context;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class DiscoverTest {
    @Test public void speechAndGenreChoices(){
        assertNull(Discover.phrase(null));
        assertNull(Discover.phrase(java.util.Collections.singletonList("https://example.org/manifest.json")));
        assertEquals("Tom Hanks",Discover.phrase(java.util.Collections.singletonList(" Tom Hanks ")));
        assertEquals(0,Discover.genreIndex("Talk-Show","movie"));
        assertTrue(Discover.genreIndex("Talk-Show","series")>0);
        assertEquals("Drama",Discover.GENRES[Discover.genreIndex("drama","movie")]);
    }
    @Test public void yearGenreAndRating()throws Exception{
        Discover d=new Discover(null,true);
        JSONArray rows=new JSONArray("[{id:'tt1234567',releaseInfo:'2012–2016',genres:['Drama'],imdbRating:'7.4'},"
            +"{id:'tt1234568',year:2012,genre:['Drama'],imdbRating:'8.3'},"
            +"{id:'tt1234568',year:2012,genre:['Drama'],imdbRating:'8.3'},"
            +"{id:'tt1234569',year:2012,genres:['Action']},{id:'bad'}]");
        d.genre=8;d.year=2012;d.rating=3;d.sort=4;
        assertEquals(Api.META+"/catalog/movie/year/genre=2012&skip=50.json",d.url(50));
        assertEquals(2,d.filter(rows).length());
        assertEquals("tt1234568",d.filter(rows).getJSONObject(0).getString("id"));
        d.rating=4;
        assertEquals(1,d.filter(rows).length());
        d.year=2013;
        assertEquals(0,d.filter(rows).length());
        assertTrue(Discover.safe("Dungeons & Dragons"));
        assertFalse(Discover.safe("https://example.org/private/manifest.json"));
        assertFalse(Discover.safe(new String(new char[64]).replace((char)0, (char)97)));
    }
    @Test public void privateRecentSearches()throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String before=Profiles.active;
        String test=java.util.UUID.randomUUID().toString();
        try{
            Profiles.active=test;
            for(int i=0;i<12;i++)Discover.remember(c,"movie","Private title "+i,false);
            Discover.remember(c,"movie","private TITLE 8",false);
            assertEquals(10,Discover.recent(c).length());
            assertEquals("private TITLE 8",Discover.recent(c).getJSONObject(0).getString("q"));
            assertFalse(c.getSharedPreferences("secure",0).getString(Discover.historyKey(),"").contains("Private title"));
            Discover.remember(c,"movie","Private title 8",true);
            assertEquals(9,Discover.recent(c).length());
            Profiles.active=test+"2";
            assertEquals(0,Discover.recent(c).length());
        }finally{
            Profiles.active=test;Vault.save(c,Discover.historyKey(),null);Profiles.active=before;
        }
    }
    @Test public void discoverRemote(){
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                Discover d=new Discover(h,true);d.show();
                assertSame(h.content.getChildAt(2),h.getCurrentFocus());
                d.genre=1;d.year=2012;
                h.content.getChildAt(8).performClick();
                assertEquals(0,d.genre);assertEquals(0,d.year);
                h.search();
                assertTrue(h.getCurrentFocus() instanceof android.widget.EditText);
            });
        }
    }
}
