package app.mediaforge.tv;

import android.content.Context;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

/** Reuse calendar lookups without sending watch history to a provider. */
final class NewEpisodes {
    static final String ROW="new-episodes";
    static String key(){return Profiles.shelf(Profiles.active,"release-dates");}
    static JSONObject read(Context c)throws Exception{
        String raw=Vault.read(c,key());
        return raw==null?new JSONObject():new JSONObject(raw);
    }
    static void update(Context c,Set<String> saved,List<String> ids,int from,
                       List<List<EpisodeCalendar.Episode>> results)throws Exception{
        JSONObject cache=read(c);
        for(Iterator<String> it=cache.keys();it.hasNext();)if(!saved.contains(it.next()))it.remove();
        for(int i=0;i<results.size();i++){
            List<EpisodeCalendar.Episode> batch=results.get(i);
            if(batch==null)continue;
            JSONArray dates=new JSONArray();
            for(EpisodeCalendar.Episode e:batch)
                dates.put(new JSONObject().put("season",e.season).put("episode",e.number).put("released",e.day));
            cache.put(ids.get(from+i),dates);
        }
        Vault.save(c,key(),cache.toString());
    }
    static JSONArray rows(Context c)throws Exception{
        JSONObject cache=read(c);
        if(cache.length()==0)return new JSONArray();
        Map<String,String> shows=new LinkedHashMap<>();
        EpisodeCalendar.collect(shows,Library.rows(c,Library.LIST));
        EpisodeCalendar.collect(shows,Library.rows(c,Library.FAV));
        Set<String> excluded=new HashSet<>();
        for(String shelf:new String[]{Library.DONE,Library.WATCH}){
            JSONArray rows=Library.rows(c,shelf);
            for(int i=0;i<rows.length();i++)excluded.add(rows.getJSONObject(i).getString("key"));
        }
        Calendar now=Calendar.getInstance();
        SimpleDateFormat iso=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
        now.add(Calendar.DATE,1);
        String end=iso.format(now.getTime());
        now.add(Calendar.DATE,-14);
        return select(cache,shows,excluded,iso.format(now.getTime()),end);
    }
    static JSONArray select(JSONObject cache,Map<String,String> shows,Set<String> excluded,
                            String start,String end)throws Exception{
        List<EpisodeCalendar.Episode> picks=new ArrayList<>();
        for(String id:shows.keySet()){
            JSONArray dates=cache.optJSONArray(id);
            if(dates==null)continue;
            EpisodeCalendar.Episode best=null;
            for(EpisodeCalendar.Episode e:EpisodeCalendar.upcoming(id,dates,start,end)){
                if(excluded.contains(e.key()))continue;
                if(best==null||e.day.compareTo(best.day)>0||e.day.equals(best.day)&&
                    (e.season<best.season||e.season==best.season&&e.number<best.number))best=e;
            }
            if(best!=null)picks.add(best);
        }
        Collections.sort(picks,(a,b)->b.day.compareTo(a.day));
        JSONArray result=new JSONArray();
        for(EpisodeCalendar.Episode e:picks)result.put(new JSONObject().put("key",e.id).put("type","series")
            .put("title",shows.get(e.id)).put("episodeId",e.key()).put("day",e.day)
            .put("badge","S"+e.season+" E"+e.number));
        return result;
    }
}
