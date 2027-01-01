package app.mediaforge.tv;

import androidx.test.core.app.ActivityScenario;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class SourceReturnTest {
    @Test public void backKeepsExactRowUntilExplicitRefresh()throws Exception{
        JSONArray rows=new JSONArray();
        for(int i=0;i<20;i++)rows.put(new JSONObject().put("label","Same label"));
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                int[] searches={0};
                h.showSources("Test","Choose",rows,Collections.nCopies(20,"720p"),0,()->searches[0]++,"tt1234567");
                h.content.getChildAt(18).performClick();
                h.onBackPressed();
                assertSame(h.content.getChildAt(18),h.content.findFocus());
                assertEquals(0,searches[0]);
                h.content.getChildAt(22).performClick();
                assertEquals(1,searches[0]);
            });
        }
    }
    @Test public void sizeSortKeepsHintsSelectionAndOriginalOrder()throws Exception{
        JSONArray rows=new JSONArray();
        for(int size:new int[]{0,900,100,100})
            rows.put(new JSONObject().put("label","File "+rows.length()).put("size",size));
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                h.showSources("Test","Choose",rows,Arrays.asList("A","B","C","D"),0,()->fail(),"tt1234567");
                h.content.getChildAt(2).performClick();
                assertTrue(((android.widget.TextView)h.content.findFocus()).getText().toString().endsWith("C\nFile 2"));
                assertTrue(((android.widget.TextView)h.content.getChildAt(6)).getText().toString().endsWith("File 0"));
                h.content.getChildAt(4).performClick();
                h.onBackPressed();
                assertSame(h.content.getChildAt(4),h.content.findFocus());
                h.content.getChildAt(2).performClick();
                assertEquals("A\nFile 0",((android.widget.TextView)h.content.findFocus()).getText().toString());
            });
        }
    }
    @Test public void englishFilterCombinesWithSizeAndBack()throws Exception{
        JSONArray rows=new JSONArray()
            .put(new JSONObject().put("label","English subtitles").put("size",1))
            .put(new JSONObject().put("label","English audio").put("size",500))
            .put(new JSONObject().put("label","Small").put("file","Movie.ENG.AAC.mp4").put("size",100));
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                h.showSources("Test","Choose",rows,Arrays.asList("","",""),0,()->fail(),"tt1234567");
                h.content.getChildAt(2).performClick();
                h.content.getChildAt(3).performClick();
                assertEquals(7,h.content.getChildCount());
                assertTrue(((android.widget.TextView)h.content.findFocus()).getText().toString().endsWith("Small"));
                h.content.getChildAt(5).performClick();
                h.onBackPressed();
                assertSame(h.content.getChildAt(5),h.content.findFocus());
                h.content.getChildAt(3).performClick();
                assertTrue(((android.widget.TextView)h.content.findFocus()).getText().toString().endsWith("English subtitles"));
            });
        }
    }
    @Test public void compactSourceShowsProviderSizeAndQuality()throws Exception{
        JSONArray rows=new JSONArray().put(new JSONObject().put("provider","MediaForge")
            .put("size",1500000000).put("label","Title\n    extended details"));
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                h.showSources("Test","Choose",rows,Collections.singletonList("1080p"),0,()->fail(),"tt1234567");
                android.widget.TextView button=(android.widget.TextView)h.content.findFocus();
                assertEquals(4,button.getMaxLines());
                assertEquals("Source 1 of 1",h.status.getText().toString());
                h.content.getChildAt(3).requestFocus();
                assertEquals(2,button.getMaxLines());
                button.requestFocus();
                String text=button.getText().toString();
                assertEquals("Ekovia\nTitle extended details",text);
                assertEquals("1080p",((SourceBadge)button.getCompoundDrawables()[0]).text);
                assertEquals("1.50 GB",((SourceBadge)button.getCompoundDrawables()[2]).text);
                assertFalse(text.contains("Download"));
                button.performClick();
                assertTrue(h.status.getText().toString().contains("extended details"));
            });
        }
    }
    @Test public void cachedSourceHasOneSizeAndUpstream()throws Exception{
        JSONArray rows=new JSONArray().put(new JSONObject().put("provider","TorBox")
            .put("size",5260000000L).put("file","foo.mkv")
            .put("label","Ekovia · TorBox cached  •  5.26 GB · 2160p · Torrentio · foo.mkv"));
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                h.showSources("Test","Choose",rows,Collections.singletonList("4K · H.265 / HEVC"),0,()->fail(),"tt1234567");
                android.widget.TextView b=(android.widget.TextView)h.content.findFocus();
                assertEquals("4K",((SourceBadge)b.getCompoundDrawables()[0]).text);
                assertEquals("5.26 GB",((SourceBadge)b.getCompoundDrawables()[2]).text);
                assertFalse(b.getText().toString().contains("GB"));
                assertTrue(b.getText().toString().contains("Torrentio"));
                assertTrue(b.getText().toString().endsWith("foo.mkv"));
            });
        }
    }
}
