package app.mediaforge.tv;

import android.content.*;
import android.net.ConnectivityManager;
import java.io.File;
import java.util.Collections;
import org.json.JSONObject;

final class SmartDownloads {
    static String pref(String name){return Profiles.shelf(Profiles.active,"smart-"+name);}
    static boolean allowed(Context c){
        SharedPreferences prefs=c.getSharedPreferences("prefs",0);
        if(!prefs.getBoolean(pref("enabled"),false)||!c.getSharedPreferences("secure",0).contains("account"))return false;
        return networkAllowed(c,Profiles.active);
    }
    static boolean networkAllowed(Context c,String owner){
        SharedPreferences prefs=c.getSharedPreferences("prefs",0);
        ConnectivityManager network=c.getSystemService(ConnectivityManager.class);
        return network!=null&&network.getActiveNetwork()!=null&&
            (!prefs.getBoolean(Profiles.shelf(owner,"smart-unmetered"),true)||!network.isActiveNetworkMetered());
    }
    static void start(Player player,String media,String title){
        if(media==null||!media.contains(":")||!Rules.id(media)||!allowed(player))return;
        String owner=Profiles.active;
        new Thread(()->{
            try{
                NextEpisode next=NextEpisode.lookup(player.getApplicationContext(),media,title,false);
                if(next==null)return;
                player.runOnUiThread(()->{
                    if(player.isFinishing()||player.isDestroyed()||!player.hasWindowFocus()
                        ||!owner.equals(Profiles.active)||!allowed(player))return;
                    try{
                        File dir=storage(player);
                        if(dir.getUsableSpace()<=33554432L)throw new Api.Failure("Check free space");
                        boolean idle=DownloadQueue.ids(player).isEmpty();
                        if(queue(player,next,dir)&&idle&&Transfers.running.isEmpty())Transfers.launch(player);
                    }catch(Exception e){notice(player);}
                });
            }catch(Exception e){player.runOnUiThread(()->notice(player));}
        },"smart-download").start();
    }
    static void notice(Player p){
        if(!p.isFinishing()&&p.hasWindowFocus())android.widget.Toast.makeText(p,
            "Could not start Smart Download. Check Downloads and storage.",android.widget.Toast.LENGTH_SHORT).show();
    }
    static File storage(Context c)throws Exception{
        String saved=c.getSharedPreferences("prefs",0).getString("storage",c.getFilesDir().getAbsolutePath());
        for(File f:Transfers.locations(c))if(f.getAbsolutePath().equals(saved))return f;
        throw new Api.Failure("Reconnect storage or select Internal in Settings.");
    }
    static boolean queue(Context c,NextEpisode next,File dir)throws Exception{
        if(!next.id.contains(":")||Library.find(c,Library.DONE,next.id)!=null)return false;
        JSONObject item=new JSONObject().put("media",next.id).put("title",next.title).put("smartOwner",Profiles.active);
        return DownloadQueue.add(c,Collections.singletonList(item),dir)>0;
    }
    static boolean cleanup(Context c,String id)throws Exception{
        if(id==null||!c.getSharedPreferences("prefs",0).getBoolean(pref("cleanup"),false))return false;
        JSONObject job=Transfers.load(c,id);
        if(!id.equals(job.optString("job"))||!Profiles.active.equals(job.optString("smartOwner"))
            ||!job.optString("media").contains(":")||DownloadQueue.ids(c).contains(id)
            ||!Transfers.complete(Transfers.file(c,job,true),job.optLong("size")))return false;
        Library.update(c,Library.DONE,job.getString("media"),new JSONObject().put("title",job.getString("title"))
            .put("finished",System.currentTimeMillis()));
        Transfers.remove(c,id);
        Transfers.changes++;
        return true;
    }
}
