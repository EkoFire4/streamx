package app.mediaforge.tv;

import android.net.Uri;
import android.widget.TextView;
import java.util.*;
import org.json.*;

/** Only the chosen title and its first genre are looked up. Rank locally. */
final class ForYou {
    final Home h;
    final Set<String> seen=new HashSet<>();
    ForYou(Home h){this.h=h;}
    void show(){
        h.screen("For You","Choose a starting title. Cinemeta receives its IMDb ID and genre. Your library stays on this device.");
        seen.clear();
        try{
            int shown=0;
            for(String shelf:new String[]{Library.FAV,Library.LIST,Library.DONE}){
                JSONArray rows=Library.rows(h,shelf);
                for(int i=0;i<rows.length();i++){
                    JSONObject row=rows.getJSONObject(i);
                    String key=row.getString("key");
                    if(!Rules.id(key))continue;
                    String id=key.split(":")[0];
                    if(!seen.add(id))continue;
                    String type=key.contains(":")?"series":row.optString("type","movie");
                    if(!type.equals("series")&&!type.equals("movie"))continue;
                    String title=row.getString("title");
                    TextView entry=h.button(h.content,"Because you chose   ·   "+title,()->h.go(this::show,()->find(id,type,title)));
                    if(shown++==0)entry.requestFocus();
                }
            }
            if(shown==0){
                h.status.setText("Add a favourite, save a title or finish watching to get suggestions.");
                h.button(h.content,"Explore Discover",()->h.go(this::show,()->new Discover(h,true).show())).requestFocus();
            }
        }catch(Exception e){h.problem(e);}
    }
    void find(String id,String type,String title){
        h.screen("More like "+title,"Finding titles with similar genres…");
        h.button(h.content,"Choose another title",h::onBackPressed).requestFocus();
        Set<String> excluded;
        try{excluded=excluded(h,id);}catch(Exception e){h.problem(e);return;}
        h.work(()->{
            JSONObject meta=Api.get(Api.META+"/meta/"+type+"/"+id+".json").getJSONObject("meta");
            String genre=TitlePage.names(meta,"genres",1);
            if(genre.isEmpty())throw new Api.Failure("No genres available. Choose another title.");
            JSONArray rows=Api.get(Api.META+"/catalog/"+type+"/top/genre="+Uri.encode(genre)+".json").getJSONArray("metas");
            return rank(meta,rows,excluded);
        },rows->grid(title,type,rows,null));
    }
    void grid(String title,String type,JSONArray rows,String focus){
        h.screen("More like "+title,rows.length()==0?"No new matches for this profile.":"Shared genres, directors and cast");
        h.button(h.content,"Choose another title",h::onBackPressed).requestFocus();
        try{h.titles(rows,type,id->grid(title,type,rows,id),focus);}catch(Exception e){h.problem(e);}
    }
    static Set<String> tags(JSONObject row){
        Set<String> result=new HashSet<>();
        JSONArray tags=row.optJSONArray("genres");
        if(tags==null)tags=row.optJSONArray("genre");
        if(tags!=null)for(int i=0;i<tags.length();i++)result.add(tags.optString(i));
        return result;
    }
    static Set<String> excluded(Home h,String current)throws Exception{
        Set<String> ids=new HashSet<>();
        ids.add(current);
        for(String shelf:new String[]{Library.LIST,Library.WATCH,Library.FAV,Library.DONE}){
            JSONArray rows=Library.rows(h,shelf);
            for(int i=0;i<rows.length();i++)ids.add(rows.getJSONObject(i).getString("key").split(":")[0]);
        }
        return ids;
    }
    static Set<String> people(JSONObject item,String key){
        Set<String> names=new HashSet<>();
        JSONArray values=item.optJSONArray(key);
        if(values==null)values=new JSONArray().put(item.opt(key));
        for(int i=0;i<values.length();i++){
            if(!(values.opt(i) instanceof String))continue;
            String name=values.optString(i).trim().toLowerCase(Locale.ROOT);
            if(!name.isEmpty())names.add(name);
        }
        return names;
    }
    static JSONArray rank(JSONObject seed,JSONArray rows,Set<String> excluded){
        Set<String> interests=tags(seed),used=new HashSet<>(excluded);
        Set<String> cast=people(seed,"cast"),directors=people(seed,"director");
        TreeMap<Integer,List<JSONObject>> groups=new TreeMap<>(Collections.reverseOrder());
        for(int i=0;i<rows.length();i++){
            JSONObject item=rows.optJSONObject(i);if(item==null)continue;
            String id=item.optString("imdb_id",item.optString("id"));
            if(!id.matches("tt[0-9]{7,12}")||!used.add(id))continue;
            Set<String> match=tags(item);
            // Both callers query a single genre. Keep sparse catalogue entries last.
            boolean sparse=match.isEmpty();
            match.retainAll(interests);
            if(!sparse&&match.isEmpty())continue;
            int score=4*match.size();
            if(!Collections.disjoint(directors,people(item,"director")))score+=2;
            if(!Collections.disjoint(cast,people(item,"cast")))score++;
            if(!groups.containsKey(score))groups.put(score,new ArrayList<>());
            groups.get(score).add(item);
        }
        JSONArray result=new JSONArray();
        for(List<JSONObject> group:groups.values())for(JSONObject item:group)result.put(item);
        return result;
    }
}
