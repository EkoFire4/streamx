package app.mediaforge.tv;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.UUID;
import org.junit.Test;
import static org.junit.Assert.*;

public class LiveProvidersTest {
    @Test public void originalSlotSwitchingAndGuideIsolation()throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String profile=UUID.randomUUID().toString();
        LiveProviders p=new LiveProviders(c,profile);
        String a=Profiles.shelf(profile,"live-playlist"),b=p.slot(1);
        String first="https://example.org/one",second="https://example.org/two";
        try{
            Vault.save(c,a,first);
            for(String s:new String[]{"-health","-stars","-recent","-xmltv","-sort","-name"})Vault.save(c,a+s,"original");
            assertEquals(a,p.active());
            assertEquals(a,p.target(first));
            assertEquals(b,p.target(second));
            p.add(b,second);
            assertFalse(p.compatibility(b));
            p.compatibility(b,second,true);
            assertTrue(p.compatibility(b));
            assertFalse(p.compatibility(a));
            assertEquals(b,new LiveProviders(c,profile).active());
            for(String s:new String[]{"-health","-stars","-recent","-xmltv","-sort","-name"})assertNull(Vault.read(c,b+s));
            p.select(a);
            p.guide(b,second,"https://example.org/guide");
            assertEquals("original",Vault.read(c,a+"-xmltv"));
            assertEquals("https://example.org/guide",Vault.read(c,b+"-xmltv"));
            assertFalse(new LiveProviders(c,profile+"x").exists(Profiles.shelf(profile+"x","live-playlist")));
            FeedHistory history=new FeedHistory(null,0);
            String token=android.util.Base64.encodeToString(new byte[32],android.util.Base64.NO_WRAP);
            history.put(token,2,10);
            Vault.save(c,b+"-health",history.encode());
            assertEquals(2,new FeedHistory(Vault.read(c,b+"-health"),20).score(token));
            assertFalse(c.getSharedPreferences("secure",0).getString(b+"-health","").contains(token));
            p.remove(b);
            assertNull(Vault.read(c,b+"-health"));
            assertEquals("original",Vault.read(c,a+"-health"));
            assertNull(Vault.read(c,b+"-xmltv"));
            assertEquals(a,p.active());
            assertEquals("original",Vault.read(c,a+"-stars"));
            p.add(b,"https://example.org/new");
            assertFalse(p.compatibility(b));
            try{p.guide(b,second,"https://example.org/old-guide");fail();}catch(java.io.IOException expected){}
            assertNull(Vault.read(c,b+"-xmltv"));
            for(int i=2;i<LiveProviders.LIMIT;i++)p.add(p.slot(i),"https://example.org/p"+i);
            assertNull(p.target("https://example.org/extra"));
            assertEquals(a,p.target(first));
        }finally{
            for(int i=0;i<LiveProviders.LIMIT;i++)p.remove(p.slot(i));
            c.getSharedPreferences("live-selection",0).edit().remove(a).commit();
        }
    }
    @Test public void encryptedChannelRecovery()throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        LiveProviders p=new LiveProviders(c,UUID.randomUUID().toString());
        String slot=p.slot(0),url="https://example.org/private";
        try{
            p.add(slot,url);
            var row=new LiveList.Channel("News","World","https://example.org/private/stream");
            row.guideId="abc";
            ChannelCache.save(c,slot,url,java.util.Collections.singletonList(row));
            long now=System.currentTimeMillis();
            assertTrue(ChannelCache.available(c,slot));
            var saved=ChannelCache.read(c,slot,url,now);
            assertEquals("abc",saved.rows.get(0).guideId);
            assertEquals(row.url,saved.rows.get(0).url);
            assertNull(ChannelCache.read(c,slot,url+"x",now));
            assertNull(ChannelCache.read(c,p.slot(1),url,now));
            assertNull(ChannelCache.read(c,slot,url,now+ChannelCache.TTL));
            p.remove(slot);
            assertFalse(ChannelCache.available(c,slot));
            ChannelCache.save(c,slot,url,saved.rows);
            assertFalse(ChannelCache.available(c,slot));
        }finally{p.remove(slot);}
    }
    @Test public void guideCacheExpiresAndIsBoundToPlaylistAndFeed()throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String slot=UUID.randomUUID().toString();
        String base="https://example.org/list",url="https://example.org/guide";
        try{
            Vault.save(c,slot,base);
            XmlGuide guide=new XmlGuide();
            guide.aliases.put("sports","a");
            var shows=new java.util.TreeMap<Long,XmlGuide.Show>();
            shows.put(1L,new XmlGuide.Show(1,100,"Expired"));
            shows.put(100L,new XmlGuide.Show(100,200,"Match"));
            guide.listings.put("a",shows);
            GuideCache.save(c,slot,base,url,url,guide,50);
            XmlGuide loaded=GuideCache.read(c,slot,url,110);
            assertEquals("a",loaded.aliases.get("sports"));
            assertEquals(1,loaded.listings.get("a").size());
            assertEquals("Match",loaded.at("a",110,false).title);
            assertNull(GuideCache.read(c,slot,url,200));
            assertNull(GuideCache.read(c,slot,url+"2",110));
            assertNull(GuideCache.read(c,slot,url,50+GuideCache.TTL));
            Vault.save(c,slot,base+"2");
            assertNull(GuideCache.read(c,slot,url,110));
        }finally{GuideCache.clear(c,slot);Vault.save(c,slot,null);}
    }
}
