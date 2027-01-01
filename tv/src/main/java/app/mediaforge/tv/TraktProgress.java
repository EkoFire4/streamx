package app.mediaforge.tv;

import android.app.AlertDialog;
import android.widget.TextView;
import org.json.*;
import java.util.*;

/** Explicit, single-title handoff. Never send a playback URL or offline job ID. */
final class TraktProgress {
    final Home h;
    final Trakt api;
    TraktProgress(Home home,Trakt trakt){h=home;api=trakt;}
    static boolean valid(double percent){return percent>0&&percent<97;}
    static long position(double percent,long duration){
        return valid(percent)&&duration>0?Math.round(duration*(percent/100d)):0;
    }
    static double percent(JSONObject row){
        long duration=row.optLong("duration");
        return row.optDouble("traktPercent",duration>0?100d*row.optLong("position")/duration:0);
    }
    static void send(Trakt api,String id,double progress)throws Exception{
        if(!Rules.id(id)||!valid(progress))throw new Api.Failure("Invalid resume point.");
        String[] parts=id.split(":");
        JSONObject payload=new JSONObject().put("progress",progress);
        if(parts.length==1){
            payload.put("movie",new JSONObject().put("ids",new JSONObject().put("imdb",id)));
        }else{
            int season=Integer.parseInt(parts[1]),number=Integer.parseInt(parts[2]);
            JSONObject ep=new JSONObject(api.call("shows/"+parts[0]+"/seasons/"+season+"/episodes/"+number,null));
            long trakt=ep.getJSONObject("ids").getLong("trakt");
            if(trakt<=0||ep.optInt("season",-1)!=season||ep.optInt("number",-1)!=number)
                throw new Api.Failure("Trakt could not match this episode.");
            payload.put("episode",new JSONObject().put("ids",new JSONObject().put("trakt",trakt)));
        }
        JSONObject response=new JSONObject(api.call("scrobble/pause",payload));
        if(!"pause".equals(response.optString("action")))throw new Api.Failure("Trakt did not confirm the pause.");
    }
    static JSONArray parse(String json)throws Exception{
        JSONArray rows=new JSONArray(json),out=new JSONArray();
        Set<String> seen=new HashSet<>();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row==null)continue;
            double progress=row.optDouble("progress");
            if(!valid(progress))continue;
            boolean episode=row.optJSONObject("episode")!=null;
            JSONObject title=row.optJSONObject(episode?"show":"movie");
            if(title==null||title.optJSONObject("ids")==null)continue;
            String id=title.optJSONObject("ids").optString("imdb");
            if(!id.matches("tt[0-9]{7,12}"))continue;
            String name=title.optString("title",id);
            long duration=title.optInt("runtime")*60000L;
            if(episode){
                JSONObject ep=row.getJSONObject("episode");
                int s=ep.optInt("season",-1),n=ep.optInt("number",-1);
                id+=":"+s+":"+n;
                name+="   S"+s+" E"+n;
                if(ep.optInt("runtime")>0)duration=ep.optInt("runtime")*60000L;
            }
            if(!Rules.id(id)||duration<=0||!seen.add(id))continue;
            out.put(new JSONObject().put("key",id).put("title",name).put("duration",duration)
                .put("position",position(progress,duration)).put("traktPercent",progress));
        }
        return out;
    }
    void show(boolean upload){
        h.screen(upload?"Send resume point":"Get resume point","Choose one title. Only streaming titles with known duration are supported.");
        if(upload){
            try{list(Library.rows(h,Library.WATCH),true);}catch(Exception e){h.problem(e);}
        }else h.work(()->parse(api.call("sync/playback?extended=full&limit=50",null)),rows->list(rows,false));
    }
    void list(JSONArray rows,boolean upload)throws Exception{
        int shown=0;
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            String id=row.optString("key");
            double progress=percent(row);
            if(!Rules.id(id)||!valid(progress))continue;
            String label=String.format(Locale.ROOT,"%.1f%%   ·   %s",progress,row.optString("title"));
            TextView button=h.button(h.content,label,()->confirm(row,label,upload));
            if(shown++==0)button.requestFocus();
        }
        if(shown==0)h.button(h.content,"No eligible resume points   ·   Back",h::onBackPressed).requestFocus();
    }
    void confirm(JSONObject row,String label,boolean upload){
        String id=row.optString("key");
        String owner=Profiles.active;
        String message="Send this title ID and percentage to Trakt? This may replace its online resume point.";
        if(!upload)try{
            JSONObject existing=Library.find(h,Library.WATCH,id);
            message=existing==null?"Add to Continue Watching on this TV?":
                "Replace the local position at "+Library.clock(existing.optLong("position"))+"?";
        }catch(Exception e){h.problem(e);return;}
        new AlertDialog.Builder(h).setTitle(label).setMessage(message).setNegativeButton("Cancel",null)
            .setPositiveButton(upload?"Send":"Save",(d,i)->{
                if(!owner.equals(Profiles.active)||!api.slot.equals(Profiles.shelf(owner,"trakt-v1")))return;
                if(upload)h.work(()->{send(api,id,percent(row));return true;},ok->h.status.setText("Trakt confirmed the pause."));
                else try{
                    Library.update(h,Library.WATCH,id,row);
                    h.status.setText("Saved to Continue Watching.");
                }catch(Exception e){h.problem(e);}
            }).show();
    }
}
