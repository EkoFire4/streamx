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
