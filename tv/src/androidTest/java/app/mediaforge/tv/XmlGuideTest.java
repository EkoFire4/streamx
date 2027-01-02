package app.mediaforge.tv;

import androidx.test.core.app.ActivityScenario;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import android.widget.*;

public class XmlGuideTest {
    @Test public void belgianGuideMatchesQualityTagsAndDuplicateVtmAliases()throws Exception{
        String[] names={"VRT 1","VRT Canvas HD","VTM HD","VTM 2","VTM 3","VTM 4"};
        StringBuilder xml=new StringBuilder("<tv><channel id='VTM2.be'><display-name>VTM2</display-name></channel>");
        List<LiveList.Channel> channels=new ArrayList<>();
        for(String name:names){
            xml.append("<channel id='"+name.replace(" ",".")+".be'><display-name>"+name+"</display-name></channel>");
            channels.add(new LiveList.Channel("BE | "+name.replace(" HD","")+" HD","BE | TV VLAANDEREN",""));
        }
        for(String name:names)xml.append("<programme channel='"+name.replace(" ",".")+".be' start='20270102140000 +0000' stop='20270102150000 +0000'><title>Show</title></programme>");
        byte[] bytes=xml.append("</tv>").toString().getBytes(StandardCharsets.UTF_8);
        long now=1798900200000L;
        XmlGuide result=WorldGuide.merge(WorldGuide.WORLD,channels,(a,b,c)->true,(url,ids,labels,code)->
            XmlGuide.parse(new ByteArrayInputStream(bytes),ids,labels,now,code));
        for(var channel:channels)assertNotNull(channel.name,result.at(result.resolve(channel),now,false));
    }
    @Test public void guideRedirectSecurity()throws Exception{
        assertEquals("https://guide.test/new",XmlGuide.redirect("https://guide.test/feed?private=yes","/new"));
        try{XmlGuide.redirect("https://guide.test/feed","http://host.test/token");fail();}
        catch(XmlGuide.Failure e){assertFalse(XmlGuide.reason(e).contains("token"));}
    }
    private XmlGuide parse(String xml,long now)throws Exception{
        return XmlGuide.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)),Collections.singleton("abc"),now);
    }
    @Test public void timezonesBoundariesAndMissingRows()throws Exception{
        String xml="<tv><programme channel='abc' start='20260101010000 +0000' stop='20260101020000 +0000'><title>Later</title></programme>"+
            "<programme channel='abc' start='20260101010000 +0100' stop='20260101020000 +0100'><title>News &amp; Sport</title></programme>"+
            "<programme channel='abc' start='invalid' stop='20260101020000'><title>Invalid</title></programme></tv>";
        long t=1767225600000L;
        XmlGuide g=parse(xml,t);
        assertEquals("News & Sport",g.at("abc",t,false).title);
        assertEquals(50,g.at("abc",t,false).progress(t+1800000));
        assertEquals("Later",g.at("abc",t,true).title);
        assertEquals("Later",g.at("abc",t+3600000,false).title);
        assertNull(g.at("abc",t+7200000,false));
        assertNull(g.at("missing",t,false));
    }
    @Test public void uniqueDisplayNamesOnlyWhenIdMissing()throws Exception{
        String definitions="<channel id='A'><display-name>News One</display-name></channel>";
        String schedule="<programme channel='A' start='20260101000000 +0000' stop='20260101010000 +0000'><title>Today</title></programme>";
        LiveList.Channel c=new LiveList.Channel("NEWS.ONE","UK","https://example.org/live");
        for(boolean ambiguous:new boolean[]{false,true}){
            String extra=ambiguous?definitions.replace("id='A'","id='B'"):"";
            String xml="<tv>"+definitions+extra+schedule+"</tv>";
            XmlGuide guide=XmlGuide.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)),
                Collections.singleton("A"),Collections.singleton("news one"),1767225600000L);
            c.guideId="";
            assertEquals(!ambiguous,guide.at(guide.resolve(c),1767225600000L,false)!=null);
            c.guideId="B";
            assertNull(guide.at(guide.resolve(c),1767225600000L,false));
            c.guideId="A";
            assertEquals("Today",guide.at(guide.resolve(c),1767225600000L,false).title);
        }
    }
    @Test public void standardRegionalPreamble()throws Exception{
        assertNotNull(parse("\ufeff<?xml version='1.0'?><!DOCTYPE tv SYSTEM \"xmltv.dtd\"><tv/>",0));
        try{parse("<!DOCTYPE tv SYSTEM \"https://example.org/other.dtd\"><tv/>",0);fail();}catch(IOException expected){}
    }
    @Test public void rejectDeclarations(){
        try{parse("<!DOCTYPE tv [<!ENTITY x 'test'>]><tv/>",0);fail("DOCTYPE accepted");}
        catch(Exception expected){}
    }
    @Test public void guideMatchesPlaylistAndOpensWithFocus()throws Exception{
        String m3u="#EXTM3U\n#EXTINF:-1 tvg-id=\"abc\",Example\nhttps://example.org/video.m3u8";
        var rows=LiveList.parse(m3u.getBytes(StandardCharsets.UTF_8),"https://example.org/list");
        assertEquals("abc",rows.get(0).guideId);
        long t=System.currentTimeMillis();
        var guide=new XmlGuide();
        TreeMap<Long,XmlGuide.Show> shows=new TreeMap<>();
        shows.put(t-60000,new XmlGuide.Show(t-60000,t+60000,"Current"));
        shows.put(t+60000,new XmlGuide.Show(t+60000,t+120000,"Following"));
        guide.listings.put("abc",shows);
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                LiveTv live=new LiveTv(h);live.browse(rows,0);live.guide=guide;
                ((LinearLayout)h.content.getChildAt(2)).getChildAt(0).performClick();
                assertTrue(h.stage.hasFocus());
                assertEquals("sky sports news hd",XmlGuide.ukName("UK | SKY SPORTS NEWS HD"));
                assertEquals("sky sports news hd",XmlGuide.ukName("SkySp News HD"));
                new GuideScreen(h,"example",live,rows,0).draw(0);
                LinearLayout tile=(LinearLayout)h.content.getChildAt(4);
                assertTrue(tile.hasFocus());
                LinearLayout row=(LinearLayout)tile.getChildAt(0);
                assertEquals("Current",((TextView)row.getChildAt(1)).getText().toString());
                assertTrue(((TextView)row.getChildAt(2)).getText().toString().endsWith("Following"));
                assertTrue(((ProgressBar)tile.getChildAt(1)).getProgress()>0);
                h.onBackPressed();
                assertSame(h.content.getChildAt(3),h.content.findFocus());
            });
        }
    }
    @Test public void sportsGroupsSimulcastsAndFiltersWindow(){
        long now=100000L;
        XmlGuide guide=new XmlGuide();
        List<LiveList.Channel> rows=new ArrayList<>();
        for(String id:new String[]{"one","two"}){
            var channel=new LiveList.Channel(id,"General","https://example.org/"+id);
            channel.guideId=id;rows.add(channel);
            TreeMap<Long,XmlGuide.Show> shows=new TreeMap<>();
            shows.put(0L,new XmlGuide.Show(0,now,"Football"));
            shows.put(now,new XmlGuide.Show(now,now+100,"North vs South"));
            shows.put(now+100,new XmlGuide.Show(now+100,now+200,"Weather"));
            shows.put(now+200,new XmlGuide.Show(now+200,now+300,"Tennis"));
            shows.put(now+21600000,new XmlGuide.Show(now+21600000,now+22000000,"Rugby"));
            guide.listings.put(id,shows);
        }
        var events=SportsHub.events(guide,rows,now);
        assertEquals(2,events.size());
        assertEquals(Arrays.asList(0,1),events.get(0).channels);
        assertEquals("Tennis",events.get(1).show.title);
        assertEquals(1,SportsHub.events(guide,rows.subList(0,1),now).get(0).channels.size());
    }
    @Test public void sportsCardFocusAndBack(){
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                var c=new LiveList.Channel("Arena","Sports","https://example.org/live");
                c.guideId="sport";
                var rows=Collections.singletonList(c);
                long t=System.currentTimeMillis();
                LiveTv live=new LiveTv(h);live.browse(rows,0);live.guide=new XmlGuide();
                TreeMap<Long,XmlGuide.Show> shows=new TreeMap<>();
                shows.put(t-1000,new XmlGuide.Show(t-1000,t+60000,"Final"));
                live.guide.listings.put("sport",shows);
                new GuideScreen(h,"example",live,rows,0).draw(0);
                ((LinearLayout)h.content.getChildAt(2)).getChildAt(0).performClick();
                TextView card=(TextView)h.content.getChildAt(3);
                assertTrue(card.hasFocus());
                assertTrue(card.getText().toString().contains("ON AIR"));
                assertTrue(card.getText().toString().contains("Final"));
                ((LinearLayout)h.content.getChildAt(2)).getChildAt(2).performClick();
                assertTrue(h.status.getText().toString().contains("No matches"));
                ((LinearLayout)h.content.getChildAt(2)).getChildAt(4).performClick();
                assertTrue(h.content.getChildAt(3).hasFocus());
                h.onBackPressed();
                assertTrue(h.content.getChildAt(4).hasFocus());
            });
        }
    }
    @Test public void sportsSearchKeepsOnlyMatchingChannels(){
        XmlGuide guide=new XmlGuide();
        List<LiveList.Channel> rows=new ArrayList<>();
        for(int i=0;i<2;i++){
            var c=new LiveList.Channel(i==0?"Arena":"City-HD","Sports","https://example.org/"+i);
            c.guideId="id"+i;
            rows.add(c);
            TreeMap<Long,XmlGuide.Show> shows=new TreeMap<>();
            shows.put(10L,new XmlGuide.Show(10,20+i,"North vs South"));
            shows.put(30L,new XmlGuide.Show(30,40,"Final"));
            guide.listings.put(c.guideId,shows);
        }
        var now=SportsHub.events(guide,rows,10,SportsHub.Window.NOW,"south NORTH");
        assertEquals(1,now.size());
        assertEquals(21,now.get(0).show.end);
        var one=SportsHub.events(guide,rows,10,SportsHub.Window.NOW,"city hd north");
        assertEquals(Collections.singletonList(1),one.get(0).channels);
        assertEquals("Final",SportsHub.events(guide,rows,10,SportsHub.Window.NEXT,"").get(0).show.title);
        assertTrue(SportsHub.events(guide,rows,21,SportsHub.Window.NOW,"").isEmpty());
    }
    @Test public void independentMatchCardAndGuideMatching()throws Exception{
        var data=new org.json.JSONObject("{events:[{date:'2027-01-01T20:00Z',status:{type:{state:'in',shortDetail:'60 min'}},competitions:[{competitors:[{homeAway:'away',score:'1',team:{displayName:'Everton'}},{homeAway:'home',score:'3',team:{displayName:'Leeds United',shortDisplayName:'Leeds'}}]}]}]}");
        data.put("leagues",new org.json.JSONArray("[{name:'Premier League',logos:[{href:'https://a.espncdn.com/test.png'}]}]"));
        var second=new org.json.JSONObject(data.getJSONArray("events").getJSONObject(0).toString());
        second.getJSONArray("competitions").getJSONObject(0).getJSONArray("competitors").getJSONObject(1)
            .getJSONObject("team").put("displayName","Arsenal").put("color","ef0107");
        data.getJSONArray("events").put(second);
        var matches=MatchCentre.parse(data);
        assertEquals("Premier League",matches.get(1).competition);
        assertEquals(0xffef0107,matches.get(1).home.color);
        assertFalse(matches.get(1).logo.isEmpty());
        var m=matches.get(0);
        assertEquals("3  –  1",m.score());
        assertEquals(1798833600000L,m.time);
        assertTrue(m.matches(new XmlGuide.Show(m.time,m.time+1,"Leeds v Everton")));
        assertFalse(m.matches(new XmlGuide.Show(m.time,m.time+1,"Leeds v Liverpool")));
        assertFalse(m.matches(new XmlGuide.Show(m.time+7200000,m.time+7200001,"Leeds v Everton")));
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                var centre=new MatchCentre(h,new LiveTv(h),Collections.emptyList());
                String follow="Team · Test "+java.util.UUID.randomUUID();
                centre.follow(follow);
                assertTrue(new MatchCentre(h,new LiveTv(h),Collections.emptyList()).following.contains(follow));
                centre.follow(follow);
                assertFalse(new MatchCentre(h,new LiveTv(h),Collections.emptyList()).following.contains(follow));
                centre.draw(matches,null);
                LinearLayout root=(LinearLayout)h.stage.getChildAt(0);
                LinearLayout card=(LinearLayout)root.getChildAt(2);
                HorizontalScrollView strip=(HorizontalScrollView)root.getChildAt(4);
                LinearLayout rail=(LinearLayout)strip.getChildAt(0);
                root.measure(android.view.View.MeasureSpec.makeMeasureSpec(h.dp(880),1073741824),
                    android.view.View.MeasureSpec.makeMeasureSpec(h.dp(540),1073741824));
                assertTrue(card.getMeasuredHeight()>strip.getMeasuredHeight()*2);
                root.layout(0,0,root.getMeasuredWidth(),root.getMeasuredHeight());
                assertTrue(card.hasFocus());
                assertEquals(2,rail.getChildCount());
                assertEquals(4,((LinearLayout)rail.getChildAt(0)).getChildCount());
                assertTrue(card.getContentDescription().toString().contains("Leeds"));
                card.dispatchKeyEvent(new android.view.KeyEvent(0,android.view.KeyEvent.KEYCODE_DPAD_RIGHT));
                assertTrue(card.getContentDescription().toString().contains("Arsenal"));
                card.dispatchKeyEvent(new android.view.KeyEvent(0,android.view.KeyEvent.KEYCODE_DPAD_DOWN));
                assertTrue(rail.getChildAt(1).hasFocus());
                rail.getChildAt(0).requestFocus();
                assertTrue(card.getContentDescription().toString().contains("Leeds"));
            });
        }
    }
}
