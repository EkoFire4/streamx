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
    @Test public void sameNameMovieAndSeriesOpenDifferentScreens()throws Exception{
        JSONArray movies=new JSONArray("[{name:'Fargo',id:'tt0116282',releaseInfo:'1996'}]");
        JSONArray series=new JSONArray("[{name:'Fargo',id:'tt2802850',releaseInfo:'2014–'}]");
        JSONArray rows=Discover.combined(movies,series);
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                Discover d=new Discover(h,false);
                assertEquals("both",d.type);
                d.query="Fargo";
                d.year=2014;
                assertEquals(1,d.filter(rows).length());
                d.year=0;
                try{
                    d.display(d.filter(rows),0,2,null);
                    android.view.ViewGroup strip=(android.view.ViewGroup)h.content.getChildAt(3);
                    assertTrue(strip.getChildAt(0).getContentDescription().toString().startsWith("Movie · Fargo"));
                    assertTrue(strip.getChildAt(1).getContentDescription().toString().startsWith("Series · Fargo"));
                    android.view.ViewGroup seriesCard=(android.view.ViewGroup)strip.getChildAt(1);
                    assertEquals("Series  ·  2014",((android.widget.TextView)seriesCard.getChildAt(1)).getText().toString());
                    assertEquals("Fargo",((android.widget.TextView)seriesCard.getChildAt(2)).getText().toString());
                    android.view.ViewGroup filters=(android.view.ViewGroup)h.content.getChildAt(2);
                    filters.getChildAt(2).performClick();
                    strip=(android.view.ViewGroup)h.content.getChildAt(3);
                    assertTrue(strip.getChildAt(0).getContentDescription().toString().startsWith("Series · Fargo"));
                    assertFalse(strip.getChildAt(1).isFocusable());
                    strip.getChildAt(0).performClick();
                    assertEquals("Loading episodes…",((android.widget.TextView)h.content.findFocus()).getText().toString());
                    h.onBackPressed();
                    assertTrue(h.content.findFocus().getContentDescription().toString().startsWith("Series · Fargo"));
                    filters=(android.view.ViewGroup)h.content.getChildAt(2);
                    assertTrue(filters.getChildAt(2).isSelected());
                    filters.getChildAt(0).performClick();
                    ((android.view.ViewGroup)h.content.getChildAt(3)).getChildAt(0).performClick();
                    assertTrue(((android.widget.TextView)h.content.findFocus()).getText().toString().contains("Quick Play"));
                    h.onBackPressed();
                }catch(Exception e){throw new AssertionError(e);}
            });
        }
    }
    @Test public void seriesTitleRequestEncodesWords(){
        Discover d=new Discover(null,false);
        d.type="series";d.query="Law & Order";
        assertEquals(Api.META+"/catalog/series/top/search=Law%20%26%20Order.json",d.url(0));
    }
}
