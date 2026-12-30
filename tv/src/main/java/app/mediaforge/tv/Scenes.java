package app.mediaforge.tv;

import android.content.Context;
import org.json.*;
import java.util.TreeSet;

/** A profile's media IDs and positions are inside the encrypted value. */
final class Scenes {
    static String key(){return Profiles.shelf(Profiles.active,"scene-bookmarks");}
    private static JSONObject all(Context c)throws Exception{
        String raw=Vault.read(c,key());
        return raw==null?new JSONObject():new JSONObject(raw);
    }
    private static TreeSet<Long> positions(JSONObject all,String media)throws Exception{
        TreeSet<Long> times=new TreeSet<>();
        JSONArray rows=all.optJSONArray(media);
        if(rows!=null)for(int i=0;i<rows.length();i++)times.add(rows.getLong(i));
        return times;
    }
    static long[] read(Context c,String media)throws Exception{
        TreeSet<Long> times=positions(all(c),media);
        long[] result=new long[times.size()];
        int i=0;
        for(long time:times)result[i++]=time;
        return result;
    }
    static synchronized boolean change(Context c,String media,long ms,boolean add)throws Exception{
        if(media==null||!Rules.id(media)||ms<0)throw new IllegalArgumentException();
        JSONObject data=all(c);
        TreeSet<Long> times=positions(data,media);
        long at=ms/1000*1000;
        if(!(add?times.add(at):times.remove(at)))return false;
        if(times.size()>50)throw new Api.Failure("50 scenes saved. Remove a bookmark first.");
        if(times.isEmpty())data.remove(media);
        else data.put(media,new JSONArray(times));
        Vault.save(c,key(),data.length()==0?null:data.toString());
        return true;
    }
}
