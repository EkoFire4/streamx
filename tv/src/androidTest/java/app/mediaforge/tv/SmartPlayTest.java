package app.mediaforge.tv;

import androidx.test.platform.app.InstrumentationRegistry;
import androidx.media3.common.MediaItem;
import androidx.media3.exoplayer.ExoPlayer;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.io.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class SmartPlayTest {
    JSONObject source(String path,String label,long bytes)throws Exception{
        return new JSONObject().put("url","https://example.org/"+path).put("label",label).put("size",bytes);
    }
    @Test public void bandwidthRankingKeepsFallbacksAndPreferences()throws Exception{
        SourcePolicy normal=new SourcePolicy("2160p","2 GB",true);
        JSONArray input=new JSONArray().put(source("4k","2160p",1500000000))
            .put(source("dub","720p English audio",900000000)).put(source("720","720p",600000000))
            .put(source("big","720p English audio",3000000000L));
        JSONArray ranked=normal.forBandwidth(6000000).rank(input);
        assertEquals(3,ranked.length());
        assertEquals("720p English audio",ranked.getJSONObject(0).getString("label"));
        assertEquals("2160p",normal.rank(input).getJSONObject(0).getString("label"));
        assertEquals(480,normal.forBandwidth(3999999).preferred);
        assertEquals(1080,normal.forBandwidth(10000000).preferred);
        assertSame(normal,normal.forBandwidth(30000000));
        assertSame(normal,normal.forBandwidth(PlaybackBandwidth.fresh(1000000,900001)));
        assertEquals(1000000,PlaybackBandwidth.fresh(1000000,900000));
        SourcePolicy ordered=new SourcePolicy("Provider order","Unlimited");
        assertSame(ordered,ordered.forBandwidth(1000000));
        SourcePolicy low=new SourcePolicy("480p","Unlimited");
        assertSame(low,low.forBandwidth(9000000));
    }
    @Test public void englishAudioRankingRetainsFallbacks()throws Exception{
        JSONArray input=new JSONArray().put(source("subs","1080p English subtitles",100))
            .put(source("dub","1080p English audio",200))
            .put(source("big","1080p ENG AAC",3000000000L))
            .put(source("lower","720p Audio: English",50));
        JSONArray ranked=new SourcePolicy("1080p","1 GB",true).rank(input);
        assertEquals(3,ranked.length());
        assertEquals("1080p English audio",ranked.getJSONObject(0).getString("label"));
        assertEquals("1080p English subtitles",ranked.getJSONObject(1).getString("label"));
        assertEquals("1080p English subtitles",new SourcePolicy("1080p","1 GB",false).rank(input).getJSONObject(0).getString("label"));
    }
    @Test public void filtersAndRanking()throws Exception{
        JSONArray input=new JSONArray()
            .put(source("large","4K",2000000001L))
            .put(source("medium","720p",300000000))
            .put(source("unknown","1080p",0))
            .put(source("hevc","Film.1080p.x265",400000000))
            .put(source("avc","1080p H264",2000000000))
            .put(source("avc","1080p H264",2000000000));
        JSONArray ranked=new SourcePolicy("1080p","2 GB").rank(input);
        assertEquals(3,ranked.length());
        assertEquals("1080p H264",ranked.getJSONObject(0).getString("label"));
        assertEquals("720p",new SourcePolicy("720p","1 GB").rank(input).getJSONObject(0).getString("label"));
        assertEquals("4K",new SourcePolicy("2160p","Unlimited").rank(input).getJSONObject(0).getString("label"));
        assertEquals(5,new SourcePolicy("Provider order","Unlimited").rank(input).length());
        assertEquals(0,new SourcePolicy("1080p","1 GB").rank(new JSONArray().put(source("x","1080p",-1))).length());
    }
    @Test public void repeatedBufferingUsesSlidingMinute(){
        Recovery.StallWindow window=new Recovery.StallWindow();
        assertFalse(window.record(0));
        assertFalse(window.record(45000));
        assertFalse(window.record(61000));
        assertTrue(window.record(105000));
        window.reset();
        assertFalse(window.record(106000));
    }
    @Test public void repeatedBufferingSwitchesAtSamePosition()throws Exception{
        android.app.Instrumentation inst=InstrumentationRegistry.getInstrumentation();
        AtomicReference<ExoPlayer> engine=new AtomicReference<>();
        AtomicReference<Recovery> listener=new AtomicReference<>();
        CountDownLatch switched=new CountDownLatch(1);
        AtomicLong offset=new AtomicLong(-1);
        AtomicInteger state=new AtomicInteger(androidx.media3.common.Player.STATE_READY);
        try{
            inst.runOnMainSync(()->{
                ExoPlayer player=new ExoPlayer.Builder(inst.getTargetContext()).build();
                engine.set(player);
                androidx.media3.common.ForwardingPlayer controlled=new androidx.media3.common.ForwardingPlayer(player){
                    @Override public int getPlaybackState(){return state.get();}
                    @Override public boolean getPlayWhenReady(){return true;}
                    @Override public long getCurrentPosition(){return 12345L;}
                    @Override public void prepare(){}
                    @Override public void setPlayWhenReady(boolean ready){}
                    @Override public void setMediaItem(MediaItem item,long position){offset.set(position);switched.countDown();}
                };
                listener.set(new Recovery(controlled,Collections.singletonList(MediaItem.fromUri("https://example.org/backup")),
                    new Recovery.Callback(){
                        public void switching(MediaItem next,long position){}
                        public void exhausted(){fail("Backup available");}
                    },20000,true));
                listener.get().onRenderedFirstFrame();
            });
            for(int i=0;i<3;i++){
                inst.runOnMainSync(()->{
                    state.set(androidx.media3.common.Player.STATE_READY);
                    listener.get().onPlaybackStateChanged(state.get());
                    state.set(androidx.media3.common.Player.STATE_BUFFERING);
                    listener.get().onPlaybackStateChanged(state.get());
                });
                if(i<2)assertFalse(switched.await(3400,TimeUnit.MILLISECONDS));
            }
            assertTrue(switched.await(6,TimeUnit.SECONDS));
            assertEquals(12345L,offset.get());
        }finally{inst.runOnMainSync(()->{listener.get().close();engine.get().release();});}
    }
    @Test public void failedSourceRecovers()throws Exception{recover(false,false);}
    @Test public void stalledSourceRecovers()throws Exception{recover(true,false);}
    @Test public void manualSwitchWhilePaused()throws Exception{recover(false,true);}
    private void recover(boolean stall,boolean manual)throws Exception{
        android.app.Instrumentation inst=InstrumentationRegistry.getInstrumentation();
        android.content.Context c=inst.getTargetContext();
        File good=File.createTempFile("video",".mp4",c.getCacheDir());
        try(InputStream in=inst.getContext().getAssets().open("tracks.mp4");FileOutputStream out=new FileOutputStream(good)){
            byte[] buf=new byte[8192];int n;
            while((n=in.read(buf))!=-1)out.write(buf,0,n);
        }
        CountDownLatch ready=new CountDownLatch(1);
        AtomicInteger switches=new AtomicInteger();
        AtomicLong offset=new AtomicLong();
        AtomicReference<ExoPlayer> engine=new AtomicReference<>();
        AtomicReference<Recovery> listener=new AtomicReference<>();
        try{
            inst.runOnMainSync(()->{
                ExoPlayer p=new ExoPlayer.Builder(c).build();engine.set(p);
                MediaItem item=MediaItem.fromUri(android.net.Uri.fromFile(good));
                listener.set(new Recovery(p,Collections.singletonList(item),new Recovery.Callback(){
                    public void switching(MediaItem next,long ms){switches.incrementAndGet();offset.set(ms);}
                    public void exhausted(){ready.countDown();}
                },stall?900:15000));
                p.addListener(new androidx.media3.common.Player.Listener(){
                    public void onPlaybackStateChanged(int state){
                        if(state==androidx.media3.common.Player.STATE_READY&&switches.get()==1)ready.countDown();
                    }
                });
                // The stall case deliberately has no video surface, so no frame can render.
                p.setMediaItem(stall||manual?item:MediaItem.fromUri(android.net.Uri.fromFile(new File(good+".missing"))),2100);
                p.prepare();
                if(manual){
                    assertEquals(1,listener.get().available());
                    listener.get().next();
                    listener.get().next();
                }else p.play();
            });
            assertTrue(ready.await(20,TimeUnit.SECONDS));
            inst.runOnMainSync(()->{
                ExoPlayer p=engine.get();
                assertEquals(1,switches.get());
                assertEquals(0,listener.get().available());
                assertEquals(!manual,p.getPlayWhenReady());
                assertTrue("preserved playback offset",offset.get()>=2000);
                assertTrue(p.getCurrentPosition()>=2000);
                assertEquals(androidx.media3.common.Player.STATE_READY,p.getPlaybackState());
                assertNull(p.getPlayerError());
            });
        }finally{
            inst.runOnMainSync(()->{listener.get().close();engine.get().release();});
            good.delete();
        }
    }
}
