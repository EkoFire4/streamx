package app.mediaforge.tv;

import android.content.Context;
import org.json.*;
import java.io.*;
import java.util.*;

/** Only opaque job IDs are kept in the FIFO. Existing jobs without an entry remain paused. */
final class DownloadQueue {
    private static final String KEY="download-queue";
    static synchronized List<String> ids(Context c)throws Exception{
        String raw=Vault.read(c,KEY);
        List<String> result=new ArrayList<>();
        if(raw!=null){
            JSONArray rows=new JSONArray(raw);
            for(int i=0;i<rows.length();i++)result.add(rows.getString(i));
        }
        return result;
    }
    private static void save(Context c,List<String> ids)throws Exception{
        Vault.save(c,KEY,ids.isEmpty()?null:new JSONArray(ids).toString());
    }
    static synchronized void resume(Context c,String id)throws Exception{
        List<String> queue=ids(c);
        if(!queue.contains(id)){queue.add(id);save(c,queue);}
    }
    static synchronized void drop(Context c,String id)throws Exception{
        List<String> queue=ids(c);
        if(queue.remove(id))save(c,queue);
    }
    static synchronized void arrange(Context context,String id,boolean hold)throws Exception{
        List<String> queue=ids(context);
        String active=Transfers.running;
        if(id.equals(active)||!queue.remove(id))throw new Api.Failure("Queue changed. Reopen Downloads.");
        if(!hold)queue.add(!queue.isEmpty()&&queue.get(0).equals(active)?1:0,id);
        save(context,queue);
    }
    static List<JSONObject> season(String series,String title,JSONArray rows,int season)throws Exception{
        TreeMap<Integer,JSONObject> sorted=new TreeMap<>();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row==null||row.optInt("season",-1)!=season)continue;
            int number=Api.episodeNumber(row);
            String media=series+":"+season+":"+number;
            if(number<0||!Rules.id(media))continue;
            sorted.put(number,new JSONObject().put("media",media).put("title",title+" · S"+season+" E"+number+"  "+Api.episodeName(row)));
        }
        return new ArrayList<>(sorted.values());
    }
    static synchronized int add(Context c,List<JSONObject> items,File dir)throws Exception{
        Set<String> known=new HashSet<>();
        for(String key:c.getSharedPreferences("secure",0).getAll().keySet()){
            if(key.startsWith("job-"))known.add(Transfers.load(c,key.substring(4)).optString("media"));
        }
        List<String> queue=ids(c);
        int count=0;
        try{
            for(JSONObject candidate:items){
                String media=candidate.getString("media");
                if(!Rules.id(media)||!known.add(media))continue;
                String id=UUID.randomUUID().toString();
                JSONObject job=new JSONObject(candidate.toString()).put("job",id).put("dir",dir.getAbsolutePath());
                Vault.save(c,"job-"+id,job.toString());
                queue.add(id);count++;
            }
        }finally{if(count>0)save(c,queue);}
        return count;
    }
    static void resolve(Context c,JSONObject job)throws Exception{
        if(job.has("url"))return;
        String media=job.getString("media");
        SourcePolicy policy=new SourcePolicy(c.getSharedPreferences("prefs",0));
        JSONArray rows=policy.rank(Api.sources(c,media));
        for(int i=0;i<rows.length();i++){
            JSONObject s=rows.getJSONObject(i);
            if(s.optLong("size")<=0||!Rules.ticket(s.optString("url")))continue;
            for(String field:new String[]{"size","url","file","label"})job.put(field,s.get(field));
            Vault.save(c,"job-"+job.getString("job"),job.toString());
            return;
        }
        throw new Api.Failure("No downloadable source within your size limit. Retry later.");
    }
}
