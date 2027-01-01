package app.mediaforge.tv;

import android.app.AlertDialog;
import android.content.Context;
import java.util.*;
import org.json.*;

final class HomePicks {
    static final String PREFIX="picks:";
    static String key(){return Profiles.shelf(Profiles.active,"home-genres");}
    static Set<String> genres(Context c)throws Exception{
        String raw=Vault.read(c,key());
        Set<String> selected=new LinkedHashSet<>();
        if(raw!=null){
            JSONArray saved=new JSONArray(raw);
            for(int i=0;i<saved.length();i++)selected.add(saved.getString(i));
        }
        return selected;
    }
    static void edit(Home h){
        try{
            String key=key();
            Set<String> selected=genres(h);
            String[] labels=Arrays.copyOfRange(Discover.GENRES,1,Discover.GENRES.length);
            boolean[] checks=new boolean[labels.length];
            for(int i=0;i<labels.length;i++)checks[i]=selected.contains(labels[i]);
            new AlertDialog.Builder(h).setTitle("For You  ·  Favourite genres")
                .setMultiChoiceItems(labels,checks,(dialog,i,on)->{
                    if(on)selected.add(labels[i]);else selected.remove(labels[i]);
                }).setNegativeButton("Cancel",null)
                .setNeutralButton("Turn off",(dialog,i)->save(h,key,Collections.emptySet()))
                .setPositiveButton("Save",(dialog,i)->save(h,key,selected)).show();
        }catch(Exception e){h.problem(e);}
    }
    private static void save(Home h,String key,Set<String> selected){
        try{
            Vault.save(h,key,selected.isEmpty()?null:new JSONArray(selected).toString());
            h.status.setText(selected.isEmpty()?"For You rows off":"Saved. Return to Home for matching titles.");
        }catch(Exception e){h.problem(e);}
    }
    static JSONArray rank(JSONArray items,Set<String> genres,Set<String> excluded){
        TreeMap<Integer,JSONArray> byMatches=new TreeMap<>(Collections.reverseOrder());
        Set<String> seen=new HashSet<>(excluded);
        for(int i=0;i<items.length();i++){
            JSONObject item=items.optJSONObject(i);
            if(item==null)continue;
            String id=item.optString("imdb_id",item.optString("id"));
            if(!id.matches("tt[0-9]{7,12}")||seen.contains(id))continue;
            Set<String> matches=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            matches.addAll(ForYou.tags(item));
            int score=0;
            for(String genre:genres)if(matches.contains(genre))score++;
            if(score==0)continue;
            seen.add(id);
            if(!byMatches.containsKey(score))byMatches.put(score,new JSONArray());
            byMatches.get(score).put(item);
        }
        JSONArray result=new JSONArray();
        for(JSONArray group:byMatches.values())
            for(int i=0;i<group.length()&&result.length()<16;i++)result.put(group.optJSONObject(i));
        return result;
    }
}
