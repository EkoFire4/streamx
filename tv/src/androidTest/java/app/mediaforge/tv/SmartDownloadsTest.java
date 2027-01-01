package app.mediaforge.tv;

import android.content.*;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.util.*;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class SmartDownloadsTest {
    @Test public void storageReserveRespectsRemainingBytes()throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences prefs=c.getSharedPreferences("prefs",0);
        String old=prefs.getString(StorageReserve.KEY,null);
        try{
            for(String choice:new String[]{"unknown","1 GiB","5 GiB"}){
                prefs.edit().putString(StorageReserve.KEY,choice).apply();
                long floor=(choice.equals("unknown")?32L:choice.equals("1 GiB")?1024L:5120L)<<20;
                StorageReserve.check(c,floor+123,123);
                StorageReserve.check(c,0,0);
                try{
                    StorageReserve.check(c,floor+122,123);
                    fail("Reserve breached");
                }catch(Api.Failure e){assertTrue(e.pauseQueue);}
            }
        }finally{prefs.edit().putString(StorageReserve.KEY,old).apply();}
    }
    @Test public void oneAheadAndProtectedCleanup()throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences prefs=c.getSharedPreferences("prefs",0);
        String cleanup=SmartDownloads.pref("cleanup");
        boolean old=prefs.getBoolean(cleanup,false);
        NextEpisode next=new NextEpisode("tt9876123:7:13","Fixture",null);
        String id=null;
        try{
            assertTrue(SmartDownloads.queue(c,next,c.getFilesDir()));
            List<String> queue=DownloadQueue.ids(c);
            id=queue.get(queue.size()-1);
            assertFalse(SmartDownloads.queue(c,next,c.getFilesDir()));
            DownloadQueue.drop(c,id);
            JSONObject job=Transfers.load(c,id).put("size",2);
            Vault.save(c,"job-"+id,job.toString());
            File file=Transfers.file(c,job,true);
            try(FileOutputStream out=new FileOutputStream(file)){out.write(new byte[]{1,2});}
            prefs.edit().putBoolean(cleanup,false).commit();
            assertFalse(SmartDownloads.cleanup(c,id));
            prefs.edit().putBoolean(cleanup,true).commit();
            String original=job.toString();
            job.remove("smartOwner");
            Vault.save(c,"job-"+id,job.toString());
            assertFalse(SmartDownloads.cleanup(c,id));
            Vault.save(c,"job-"+id,job.put("smartOwner","other").toString());
            assertFalse(SmartDownloads.cleanup(c,id));
            Vault.save(c,"job-"+id,original);
            assertTrue(SmartDownloads.cleanup(c,id));
            assertFalse(file.exists());
            assertFalse(SmartDownloads.queue(c,next,c.getFilesDir()));
        }finally{
            prefs.edit().putBoolean(cleanup,old).commit();
            if(id!=null&&Vault.read(c,"job-"+id)!=null)Transfers.remove(c,id);
            Library.update(c,Library.DONE,next.id,null);
        }
    }
}
