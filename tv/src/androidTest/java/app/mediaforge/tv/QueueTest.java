package app.mediaforge.tv;

import android.content.Context;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.util.*;

public class QueueTest {
    @Test public void providerWaitsAndRateReset()throws Exception{
        Transfers.stop.set(false);
        List<Integer> waits=new ArrayList<>();
        Transfers.retry(()->{
            if(waits.isEmpty())throw Api.Failure.http(429,"11",0);
            if(waits.size()==1)throw Api.Failure.http(503,"Thu, 01 Jan 1970 00:00:09 GMT",1000);
        },waits::add);
        assertEquals(Arrays.asList(11000,8000),waits);
        assertFalse(Api.Failure.http(429,"invalid",0).retry);
        assertTrue(Api.Failure.http(503,"121",0).pauseQueue);
        assertFalse(Api.Failure.http(503,"121",0).retry);
        assertFalse(Api.Failure.http(403,"10",0).retry);
        DownloadMeter meter=new DownloadMeter();
        assertEquals(0,meter.sample(0,9000));
        assertEquals(4000,meter.sample(1000,13000));
        assertEquals(0,meter.sample(2000,1000));
        assertEquals(0,meter.sample(9000,9000));
    }
    @Test public void queueForecast() {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        DownloadMeter.Queue queue=new DownloadMeter.Queue();
        queue.add(5000,3000);
        String expected=android.text.format.Formatter.formatShortFileSize(c,2500);
        assertEquals("Queue   ·   "+expected+" remaining",queue.estimate(c,1000,500,false));
        queue.add(0,0);
        assertTrue(queue.estimate(c,1000,500,true).endsWith("1 size unknown"));
        assertTrue(queue.estimate(c,0,0,false).endsWith("2 sizes unknown"));
        assertEquals("",DownloadMeter.eta(100,0));
        assertEquals("   ·   ~1s left",DownloadMeter.eta(9,10));
        assertEquals("   ·   ~2m left",DownloadMeter.eta(601,10));
        assertEquals("   ·   ~1h 1m left",DownloadMeter.eta(3601,1));
    }
    @Test public void arrangeAndHold()throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue(DownloadQueue.ids(c).isEmpty());
        assertTrue(Transfers.running.isEmpty());
        List<JSONObject> entries=DownloadQueue.season("tt9876512","Series",new JSONArray("[{season:2,episode:1},{season:2,episode:2},{season:2,episode:3}]"),2);
        DownloadQueue.add(c,entries,c.getFilesDir());
        List<String> ids=DownloadQueue.ids(c);
        try{
            Transfers.running=ids.get(0);
            DownloadQueue.arrange(c,ids.get(2),false);
            assertEquals(Arrays.asList(ids.get(0),ids.get(2),ids.get(1)),DownloadQueue.ids(c));
            try{DownloadQueue.arrange(c,ids.get(0),true);fail("Held active item");}catch(Api.Failure expected){}
            File part=Transfers.file(c,Transfers.load(c,ids.get(2)),false);
            try(FileOutputStream out=new FileOutputStream(part)){out.write(5);}
            DownloadQueue.arrange(c,ids.get(2),true);
            assertEquals(1,part.length());
            assertEquals(ids.subList(0,2),DownloadQueue.ids(c));
            Transfers.running="";
            DownloadQueue.arrange(c,ids.get(1),false);
            assertEquals(ids.get(1),DownloadQueue.ids(c).get(0));
        }finally{Transfers.running="";for(String id:ids)Transfers.remove(c,id);}
    }
    @Test public void retryPolicy()throws Exception{
        Transfers.stop.set(false);
        List<Integer> waits=new ArrayList<>();
        Transfers.retry(()->{if(waits.size()<3)throw Api.Failure.http(503);},waits::add);
        assertEquals(Arrays.asList(2000,4000,8000),waits);
        try{
            Transfers.retry(()->{throw Api.Failure.http(429);},ms->fail("Do not retry during rate limits"));
            fail("Expected pause");
        }catch(Api.Failure e){assertTrue(e.pauseQueue);}
        assertFalse(Api.Failure.http(404).retry);
        assertTrue(Api.Failure.http(401).pauseQueue);
        waits.clear();
        try{
            Transfers.retry(()->{throw new IOException();},waits::add);
            fail("Expected bounded failure");
        }catch(IOException expected){assertEquals(3,waits.size());}
    }
    @Test public void orderDedupResumeAndCancel()throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        JSONArray rows=new JSONArray("[{season:2,episode:5},{season:1,episode:3},{season:1,episode:2},{season:1,episode:2}]");
        List<JSONObject> items=DownloadQueue.season("tt1234578","Test",rows,1);
        assertEquals(2,items.size());
        assertEquals("tt1234578:1:2",items.get(0).getString("media"));
        assertTrue(DownloadQueue.ids(c).isEmpty());
        assertEquals(2,DownloadQueue.add(c,items,c.getFilesDir()));
        List<String> ids=DownloadQueue.ids(c);
        try{
            assertEquals(0,DownloadQueue.add(c,items,c.getFilesDir()));
            assertEquals("tt1234578:1:2",Transfers.load(c,ids.get(0)).getString("media"));
            DownloadQueue.drop(c,ids.get(0));
            DownloadQueue.resume(c,ids.get(0));
            DownloadQueue.resume(c,ids.get(0));
            assertEquals(Arrays.asList(ids.get(1),ids.get(0)),DownloadQueue.ids(c));
        }finally{for(String id:ids)Transfers.remove(c,id);}
        assertTrue(DownloadQueue.ids(c).isEmpty());
    }
    @Test public void queueDrainsAndPreservesPartialFiles()throws Exception{
        var inst=InstrumentationRegistry.getInstrumentation();
        Context c=inst.getTargetContext();
        assertTrue(DownloadQueue.ids(c).isEmpty());
        List<JSONObject> items=DownloadQueue.season("tt1234579","Sample",new JSONArray("[{season:1,episode:1},{season:1,episode:2},{season:1,episode:3}]"),1);
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        try(InputStream in=inst.getContext().getAssets().open("probe.mp4")){
            byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)data.write(b,0,n);
        }
        for(JSONObject item:items)item.put("url","unused").put("size",data.size());
        DownloadQueue.add(c,items,c.getFilesDir());
        List<String> ids=DownloadQueue.ids(c);
        try(ActivityScenario<Home> scenario=ActivityScenario.launch(Home.class)){
            for(String id:ids){
                File part=Transfers.file(c,Transfers.load(c,id),false);
                try(FileOutputStream out=new FileOutputStream(part)){
                    data.writeTo(out);
                    if(id.equals(ids.get(1)))out.write(0);
                }
            }
            scenario.onActivity(a->{a.downloads();Transfers.launch(a);});
            for(int i=0;i<150&&(!DownloadQueue.ids(c).isEmpty()||!Transfers.running.isEmpty());i++)Thread.sleep(100);
            assertEquals("",Transfers.running);
            assertTrue(DownloadQueue.ids(c).isEmpty());
            for(String id:ids){
                JSONObject job=Transfers.load(c,id);
                File file=Transfers.file(c,job,true);
                if(id.equals(ids.get(1))){
                    assertFalse(file.exists());
                    assertTrue(job.getString("error").contains("Invalid file size"));
                    assertEquals(data.size()+1,Transfers.file(c,job,false).length());
                }else{
                    byte[] result=new byte[data.size()];
                    try(DataInputStream in=new DataInputStream(new FileInputStream(file))){in.readFully(result);}
                    assertArrayEquals(data.toByteArray(),result);
                }
            }
        }finally{for(String id:ids)Transfers.remove(c,id);}
    }
}
