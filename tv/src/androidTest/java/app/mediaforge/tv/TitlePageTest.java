package app.mediaforge.tv;

import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class TitlePageTest {
    private boolean contains(android.view.View view,String text){
        if(view instanceof TextView)return ((TextView)view).getText().toString().contains(text);
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)if(contains(group.getChildAt(i),text))return true;
        }
        return false;
    }
    @Test public void filteredBatchAcrossPages()throws Exception{
        TitlePage page=new TitlePage(null,"tt1234567","series","Example");
        JSONArray videos=new JSONArray();
        for(int i=1;i<=50;i++)videos.put(new JSONObject().put("season",1).put("episode",i));
        videos.put(new JSONObject().put("season",2).put("episode",50));
        page.index(videos);
        page.selected=1;
        page.filter=TitlePage.Filter.UNWATCHED;
        page.downloads.put("tt1234567:1:3","job");
        java.util.Set<String> started=java.util.Collections.singleton("tt1234567:1:1");
        java.util.Set<String> done=java.util.Collections.singleton("tt1234567:1:2");
        JSONArray batch=page.unsavedEpisodes(page.visibleEpisodes(started,done));
        java.util.List<JSONObject> queue=DownloadQueue.season(page.id,page.title,batch,1);
        assertEquals(47,queue.size());
        assertEquals("tt1234567:1:4",queue.get(0).getString("media"));
        assertEquals("tt1234567:1:50",queue.get(46).getString("media"));
        page.filter=TitlePage.Filter.STARTED;
        assertEquals(1,page.unsavedEpisodes(page.visibleEpisodes(started,done)).length());
        page.downloads.put("tt1234567:1:1","job2");
        assertEquals(0,page.unsavedEpisodes(page.visibleEpisodes(started,done)).length());
    }
    @Test public void filterBeforePaging()throws Exception{
        TitlePage page=new TitlePage(null,"tt1234567","series","Example");
        page.index(new JSONArray("[{season:1,episode:9},{season:1,episode:2},{season:1,episode:5},{season:2,episode:5}]"));
        page.selected=1;
        java.util.Set<String> started=java.util.Collections.singleton("tt1234567:1:5");
        java.util.Set<String> done=java.util.Collections.singleton("tt1234567:1:2");
        page.downloads.put("tt1234567:1:2","job");
        assertEquals(java.util.Arrays.asList(2,5,9),page.visibleEpisodes(started,done));
        page.filter=TitlePage.Filter.SAVED;
        assertEquals(java.util.Arrays.asList(2),page.visibleEpisodes(started,done));
        page.filter=TitlePage.Filter.UNWATCHED;
        assertEquals(java.util.Arrays.asList(9),page.visibleEpisodes(started,done));
        page.filter=TitlePage.Filter.STARTED;
        assertEquals(java.util.Arrays.asList(5),page.visibleEpisodes(started,done));
        page.selected=2;
        assertTrue(page.visibleEpisodes(started,done).isEmpty());
    }
    @Test public void savedCopiesMatchExactEpisode()throws Exception{
        TitlePage page=new TitlePage(null,"tt1234567","series","Example");
        String job=java.util.UUID.randomUUID().toString();
        JSONArray files=new JSONArray();
        for(String key:new String[]{"tt1234567:1:2","tt12345678:1:2","tt7654321:1:2"})
            files.put(new JSONObject().put("id","offline-"+job).put("media",key));
        files.put(new JSONObject().put("id","offline-invalid").put("media","tt1234567:1:3"));
        page.indexDownloads(files);
        assertEquals(1,page.downloads.size());
        assertEquals(job,page.downloads.get("tt1234567:1:2"));
        page.indexDownloads(new JSONArray());
        assertTrue(page.downloads.isEmpty());
    }
    @Test public void seriesProgressAndSeasonBoundary()throws Exception{
        TitlePage page=new TitlePage(null,"tt1234567","series","Example");
        page.index(new JSONArray("[{season:0,episode:1},{season:1,episode:1},{season:1,episode:2},"
            +"{season:2,episode:1,released:'2025-01-10T00:00:00Z'},{season:2,episode:2}]"));
        JSONArray empty=new JSONArray();
        JSONArray finished=new JSONArray("[{key:'tt1234567:1:2'},{key:'tt1234567:1:1'}]");
        assertNull(page.suggest(empty,empty,"2025-01-10"));
        assertNull(page.suggest(empty,finished,"2025-01-09"));
        TitlePage.Suggestion next=page.suggest(empty,finished,"2025-01-10");
        assertEquals(2,next.season);assertEquals(1,next.number);
        JSONArray watching=new JSONArray("[{key:'tt7654321:1:2',position:9000},{key:'tt1234567:0:1',position:6000},"
            +"{key:'tt1234567:1:1',position:72000}]");
        assertEquals(72000,page.suggest(watching,finished,"2025-01-10").position);
        assertNull(page.suggest(empty,new JSONArray("[{key:'tt1234567:2:2'}]"),"2025-01-10"));
    }
    @Test public void longSeasonLoadsOnePage()throws Exception{
        JSONArray rows=new JSONArray();
        for(int i=1;i<=31;i++)rows.put(new JSONObject().put("season",1).put("episode",i));
        JSONObject data=new JSONObject().put("videos",rows);
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                TitlePage page=new TitlePage(h,"tt1234567","series","Test");
                page.meta=data;page.index(rows);page.episodes(14);
                assertEquals("tt1234567:1:14",h.getCurrentFocus().getTag());
                assertNull(h.content.findViewWithTag("tt1234567:1:12"));
                assertNotNull(h.content.findViewWithTag("tt1234567:1:24"));
                h.content.getChildAt(h.content.getChildCount()-1).performClick();
                assertEquals("tt1234567:1:25",h.getCurrentFocus().getTag());
            });
        }
    }
    @Test public void spoilerProtectionHidesUnfinishedDetails()throws Exception{
        JSONArray videos=new JSONArray("[{season:1,episode:1,title:'Secret',description:'Twist'}]");
        JSONObject data=new JSONObject().put("videos",videos);
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                android.content.SharedPreferences prefs=h.getSharedPreferences("prefs",0);
                String key=TitlePage.spoilerKey();
                boolean old=prefs.getBoolean(key,false);
                try{
                    prefs.edit().putBoolean(key,true).apply();
                    TitlePage page=new TitlePage(h,"tt987654321","series","Test");
                    page.meta=data;
                    page.index(videos);
                    page.episodes(1);
                    android.view.View row=h.content.findViewWithTag("tt987654321:1:1");
                    assertTrue(contains(row,"Hold Select"));
                    assertTrue(row.isLongClickable());
                    assertFalse(contains(row,"Secret"));
                    assertFalse(contains(row,"Twist"));
                    prefs.edit().putBoolean(key,false).apply();
                    page.episodes(1);
                    assertTrue(contains(h.content,"Secret"));
                    assertTrue(contains(h.content,"Twist"));
                }finally{prefs.edit().putBoolean(key,old).apply();}
            });
        }
    }
    @Test public void episodeNavigationAndNames()throws Exception{
        JSONArray episodes=new JSONArray("[{season:2,number:2,name:'Return',overview:'Back again'},"
            +"{season:0,episode:1,title:'Extra'},{season:2,episode:1,title:'Pilot'},{season:2}]");
        assertEquals("Return",Api.episodeName(episodes.getJSONObject(0)));
        assertTrue(NextEpisode.select("tt1234567:2:1","Series",episodes).title.endsWith("Return"));
        assertEquals("tt1234567:2:2",DownloadQueue.season("tt1234567","Series",episodes,2).get(1).getString("media"));
        JSONObject data=new JSONObject().put("videos",episodes).put("cast",new JSONArray("['A','B','C']"));
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                TitlePage page=new TitlePage(h,"tt1234567","series","Test");
                page.meta=data;
                page.render(false);
                assertEquals("A, B",TitlePage.names(data,"cast",2));
                assertEquals(2,page.selected);
                assertEquals(2,page.seasons.size());
                assertEquals(2,page.seasons.get(2).size());
                h.getCurrentFocus().performClick();
                assertTrue(contains(h.content.findViewWithTag("tt1234567:2:1"),"Pilot"));
                android.view.View row=h.content.findViewWithTag("tt1234567:2:2");
                assertTrue(contains(row,"Back again"));
                row.performClick();
                h.onBackPressed();
                assertSame(h.content.findViewWithTag("tt1234567:2:2"),h.getCurrentFocus());
                h.onBackPressed();
                assertTrue(((TextView)h.getCurrentFocus()).getText().toString().contains("Episodes"));
            });
        }
    }
    @Test public void sparseMovieStillHasSources(){
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                TitlePage page=new TitlePage(h,"tt2285752","movie","Test");
                page.meta=new JSONObject();
                page.render(false);
                assertTrue(((TextView)h.getCurrentFocus()).getText().toString().contains("Quick Play"));
                h.content.getChildAt(3).performClick();
                assertTrue(h.status.getText().toString().contains("provider"));
            });
        }
    }
    @Test public void findEpisodesAcrossSeasons()throws Exception{
        JSONArray rows=new JSONArray("[{season:0,episode:3,name:'Extra'},{season:1,episode:3,title:'Pilot'},"
            +"{season:2,episode:3,title:'The Return'}]");
        TitlePage page=new TitlePage(null,"tt1234567","series","Test");
        page.index(rows);
        java.util.Set<String> watched=java.util.Collections.singleton("tt1234567:1:3");
        assertEquals(3,page.matches("E03",false,watched).size());
        assertEquals(0,page.matches("S00E03",false,watched).get(0).season);
        assertEquals(2,page.matches("RETURN",false,watched).get(0).season);
        assertTrue(page.matches("Return",true,watched).isEmpty());
        assertEquals("S2 E3",page.matches("2x03",true,watched).get(0).label);
        assertEquals(1,page.matches("pilot",true,watched).size());
        assertTrue(page.matches("S02E30",false,watched).isEmpty());
    }
    @Test public void findEpisodeRestoresQuery()throws Exception{
        JSONArray rows=new JSONArray();
        for(int i=1;i<=31;i++)rows.put(new JSONObject().put("season",2).put("episode",i));
        JSONObject data=new JSONObject().put("videos",rows);
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                TitlePage page=new TitlePage(h,"tt1234567","series","Test");
                page.meta=data;page.index(rows);page.episodeSearch("S02E29");
                h.content.getChildAt(3).performClick();
                assertEquals("tt1234567:2:29",h.getCurrentFocus().getTag());
                h.onBackPressed();
                assertEquals("S02E29",((TextView)h.getCurrentFocus()).getText().toString());
            });
        }
    }
}
