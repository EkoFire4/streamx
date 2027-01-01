package app.mediaforge.tv;

import android.app.AlertDialog;
import android.content.Context;
import android.widget.TextView;
import java.util.*;
import org.json.*;

/** Only row identities and visibility are saved, never provider addresses. */
final class HomeRows {
    static final String PERSONAL="personal-rows", CATALOG="catalogue-rows";
    static final List<String> LOCAL=Arrays.asList(Library.WATCH,Library.FAV,Library.LIST,"offline",NewEpisodes.ROW);
    static final List<String> LABELS=Arrays.asList("Continue Watching","Favourites","My List","Available offline","New Episodes");
    final List<String> order=new ArrayList<>();
    final Set<String> hidden=new HashSet<>();
    final String key;

    HomeRows(Context context,String kind,Collection<String> available)throws Exception{
        key=Profiles.shelf(Profiles.active,kind);
        String raw=Vault.read(context,key);
        JSONArray saved=raw==null?new JSONArray():new JSONArray(raw);
        Set<String> remaining=new LinkedHashSet<>(available);
        for(int i=0;i<saved.length();i++){
            JSONObject item=saved.getJSONObject(i);
            String id=item.getString("id");
            if(!remaining.remove(id))continue;
            order.add(id);
            if(item.optBoolean("hidden"))hidden.add(id);
        }
        order.addAll(remaining);
    }
    void save(Context c)throws Exception{
        JSONArray result=new JSONArray();
        for(String id:order)result.put(new JSONObject().put("id",id).put("hidden",hidden.contains(id)));
        Vault.save(c,key,result.toString());
    }
    static Map<String,JSONObject> catalogues(JSONArray list){
        Map<String,JSONObject> rows=new LinkedHashMap<>();
        for(int rank=0;rank<list.length();rank++){
            JSONObject item=list.optJSONObject(rank);
            if(item==null||item.optString("id").isEmpty())continue;
            String type=item.optString("type");
            if(type.equals("movie")||type.equals("series"))rows.put(type+":"+item.optString("id"),item);
        }
        // Interleave the first two of each type, retaining all remaining choices.
        Map<String,JSONObject> result=new LinkedHashMap<>();
        for(int n=0;n<2;n++)for(String type:new String[]{"movie","series"}){
            for(String id:rows.keySet())if(id.startsWith(type+":")&&!result.containsKey(id)){
                result.put(id,rows.get(id));break;
            }
        }
        result.putAll(rows);
        return result;
    }
    static List<JSONObject> featured(Context c,JSONArray list)throws Exception{
        Map<String,JSONObject> rows=catalogues(list);
        HomeRows layout=new HomeRows(c,CATALOG,rows.keySet());
        List<JSONObject> result=new ArrayList<>();
        for(String id:layout.order){
            if(!layout.hidden.contains(id))result.add(rows.get(id));
            if(result.size()==4)break;
        }
        return result;
    }
    static JSONArray manifest(Home h)throws Exception{
        String custom=Vault.read(h,"catalog");
        if(custom==null&&h.builtin==null)h.builtin=Addons.defaults();
        return Api.get((custom==null?h.builtin:custom)+"manifest.json").getJSONArray("catalogs");
    }
    static void edit(Home h,boolean local){
        h.screen(local?"Personal rows":"Catalogue rows","Loading rows…");
        if(local){
            try{
                Map<String,String> names=new LinkedHashMap<>();
                for(int i=0;i<LOCAL.size();i++)names.put(LOCAL.get(i),LABELS.get(i));
                new HomeRows(h,PERSONAL,LOCAL).draw(h,names,true,0);
            }catch(Exception e){h.problem(e);}
        }else h.work(()->manifest(h),list->{
            Map<String,String> names=new LinkedHashMap<>();
            for(Map.Entry<String,JSONObject> entry:catalogues(list).entrySet()){
                JSONObject item=entry.getValue();
                names.put(entry.getKey(),item.optString("name","Popular")+"  ·  "+item.optString("type"));
            }
            new HomeRows(h,CATALOG,names.keySet()).draw(h,names,false,0);
        });
    }
    private void draw(Home h,Map<String,String> names,boolean local,int focus){
        h.screen(local?"Personal rows":"Catalogue rows",local?"Empty rows stay hidden until you add titles.":
            "The first four visible catalogues appear below your personal rows.");
        int rank=0;
        for(String id:order){
            int index=h.content.getChildCount()-2;
            String badge=hidden.contains(id)?"Hidden":!local&&rank>=4?"Reserve":String.valueOf(++rank);
            TextView button=h.button(h.content,badge+"    "+names.get(id),()->{
                List<String> actions=new ArrayList<>();
                actions.add(hidden.contains(id)?"Show":"Hide");
                if(index>0){actions.add("Move up");actions.add("Move to top");}
                if(index+1<order.size())actions.add("Move down");
                new AlertDialog.Builder(h).setTitle(names.get(id)).setItems(actions.toArray(new String[0]),(d,i)->{
                    int target=index;
                    switch(actions.get(i)){
                        case "Show":hidden.remove(id);break;
                        case "Hide":hidden.add(id);break;
                        case "Move up":target--;break;
                        case "Move down":target++;break;
                        case "Move to top":target=0;break;
                    }
                    order.remove(index);order.add(target,id);
                    try{save(h);draw(h,names,local,target);}catch(Exception e){h.problem(e);}
                }).show();
            });
            if(index==focus)button.requestFocus();
        }
        TextView reset=h.button(h.content,"Restore default rows",()->{
            try{Vault.save(h,key,null);new HomeRows(h,local?PERSONAL:CATALOG,names.keySet()).draw(h,names,local,0);}
            catch(Exception e){h.problem(e);}
        });
        if(order.isEmpty())reset.requestFocus();
    }
}
