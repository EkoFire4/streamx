package app.mediaforge.tv;

import android.content.Context;
import org.json.*;

/** Local encrypted shelves. Never retain stream tickets or add-on URLs. */
final class Library {
    static final String LIST="my-list", WATCH="watch-history";
    static synchronized JSONArray rows(Context c,String shelf)throws Exception{
        String raw=Vault.read(c,shelf);
        return raw==null?new JSONArray():new JSONArray(raw);
    }
    static JSONObject find(Context c,String shelf,String key)throws Exception{
        JSONArray a=rows(c,shelf);
        for(int i=0;i<a.length();i++)if(key.equals(a.getJSONObject(i).getString("key")))return a.getJSONObject(i);
        return null;
    }
    static synchronized void update(Context c,String shelf,String key,JSONObject item)throws Exception{
        JSONArray old=rows(c,shelf),next=new JSONArray();
        if(item!=null)next.put(item.put("key",key));
        for(int i=0;i<old.length();i++){
            JSONObject row=old.getJSONObject(i);
            if(!key.equals(row.getString("key"))&&(!WATCH.equals(shelf)||next.length()<60))next.put(row);
        }
        Vault.save(c,shelf,next.length()==0?null:next.toString());
    }
    static void progress(Context c,String key,String title,long ms,long duration,boolean ended)throws Exception{
        if(key==null)return;
        if(ended||ms<5000||(duration>0&&ms>=duration*.97)){
            if(find(c,WATCH,key)!=null)update(c,WATCH,key,null);
        }else update(c,WATCH,key,new JSONObject().put("title",title).put("position",ms).put("duration",duration));
    }
    static String clock(long ms){
        return String.format(java.util.Locale.ROOT,"%d:%02d",ms/60000,ms/1000%60);
    }
}
