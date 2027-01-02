package app.mediaforge.tv;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import java.io.*;

public class WorldGuideTest {
    LiveList.Channel channel(String name,String group){
        return new LiveList.Channel(name,group,"https://example.org/private");
    }
    @Test public void regionTags(){
        for(String label:new String[]{"SPORT","FOOT","LIVE 1","LIVE 2","LIVE 3","LIVE 4"})
            assertEquals(WorldGuide.clean("CANAL+"+label,"FR"),WorldGuide.clean("UCL | CANAL+ "+label+" HD [FR]","FR"));
        assertEquals(72,WorldGuide.feeds.size());
        assertEquals("ziggo sport 1",WorldGuide.clean("UCL | ZIGGO SPORT 1 HD [NL]","NL"));
        assertEquals("NL",WorldGuide.region(channel("UCL | ZIGGO SPORT 1 HD [NL]","UCL | CHAMPIONS LEAGUE")));
        assertEquals("DE",WorldGuide.region(channel("UCL | DAZN 1 HD [DE]","UCL")));
        assertEquals("UK",WorldGuide.region(channel("UK | SKY SPORTS NEWS HD","Sports")));
        assertEquals("NL",WorldGuide.region(channel("News","NL | Nederland")));
        assertEquals("US",WorldGuide.region(channel("News","USA")));
        assertEquals("DE",WorldGuide.region(channel("News","Germany")));
        var row=channel("News","World");row.guideId="News.ca2";
        assertEquals("CA",WorldGuide.region(row));
        assertEquals("sky sports news hd",WorldGuide.clean("UK | SKY SPORTS NEWS HD","UK"));
        assertEquals("sky sports news hd",WorldGuide.clean("SkySp News HD","UK"));
    }
    private XmlGuide source(String url,Set<String> ids,Set<String> names,String code){
        assertFalse(url.contains("private"));
        XmlGuide result=new XmlGuide();
        result.aliases.put("news","same");
        TreeMap<Long,XmlGuide.Show> shows=new TreeMap<>();
        shows.put(0L,new XmlGuide.Show(0,100,code));
        result.listings.put("same",shows);
        return result;
    }
    @Test public void scopedMergeAndAmbiguousName()throws Exception{
        var a=channel("News","UK");var b=channel("News","NL");var c=channel("News","International");
        var result=WorldGuide.merge(WorldGuide.WORLD,Arrays.asList(a,b,c),(s,n,t)->true,this::source);
        assertEquals("UK",result.at(result.resolve(a),50,false).title);
        assertEquals("NL",result.at(result.resolve(b),50,false).title);
        assertNull(result.at(result.resolve(c),50,false));
    }
    @Test public void manualChoiceAndPartialFailure()throws Exception{
        var row=channel("News","International");
        var result=WorldGuide.merge(WorldGuide.PICK+"FR,DE",Collections.singletonList(row),(s,n,t)->true,
            (url,ids,names,code)->{
                if(code.equals("FR"))throw new IOException();
                return source(url,ids,names,code);
            });
        assertEquals(1,result.missed);
        assertEquals("DE",result.at(result.resolve(row),50,false).title);
    }
}
