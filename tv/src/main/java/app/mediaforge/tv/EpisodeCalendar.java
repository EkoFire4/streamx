package app.mediaforge.tv;

import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

final class EpisodeCalendar {
    private final Home h;
    private final Map<String,String> shows=new LinkedHashMap<>();
    private final List<Episode> schedule=new ArrayList<>();
    private int checked,failed;
    EpisodeCalendar(Home h){this.h=h;}

    static void collect(Map<String,String> shows,JSONArray shelf){
        for(int i=0;i<shelf.length();i++){
            JSONObject row=shelf.optJSONObject(i);
            if(row==null||!"series".equals(row.optString("type")))continue;
            String id=row.optString("key");
            if(id.matches("tt[0-9]{7,12}"))shows.put(id,row.optString("title",id));
        }
    }
    static final class Episode {
        final String day,id;
        final int season,number;
        Episode(String day,String id,int season,int number){
            this.day=day;this.id=id;this.season=season;this.number=number;
        }
        String key(){return id+":"+season+":"+number;}
    }
    static List<Episode> upcoming(String id,JSONArray videos,String start,String end){
        List<Episode> result=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        SimpleDateFormat iso=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
        iso.setLenient(false);
        for(int i=0;i<videos.length();i++){
            JSONObject row=videos.optJSONObject(i);
            if(row==null)continue;
            String date=row.optString("released");
            if(date.length()<10)continue;
            String day=date.substring(0,10);
            if(day.compareTo(start)<0||day.compareTo(end)>=0)continue;
            try{if(!iso.format(iso.parse(day)).equals(day))continue;}
            catch(java.text.ParseException invalid){continue;}
            Episode e=new Episode(day,id,row.optInt("season",-1),Api.episodeNumber(row));
            if(e.season>0&&e.number>0&&seen.add(e.key()))result.add(e);
        }
        return result;
    }
    void show(){
        h.screen("Episode calendar","Next 30 days   ·   My List and Favourites");
        try{
            collect(shows,Library.rows(h,Library.LIST));
            collect(shows,Library.rows(h,Library.FAV));
        }catch(Exception e){h.problem(e);return;}
        if(shows.isEmpty()){
            h.status.setText("Save a series to My List or Favourites to see upcoming episodes.");
            h.button(h.content,"Browse series",()->h.root("series")).requestFocus();
            return;
        }
        h.content.addView(h.text("Cinemeta receives saved series IDs when you check dates. This also updates New Episodes on Home. Dates do not guarantee availability.",15,Home.MUTED));
        h.button(h.content,"Check dates   ·   "+shows.size()+" series",this::load).requestFocus();
    }
    private void load(){
        h.screen("Episode calendar","Checking release dates…");
        int version=h.revision;
        Calendar today=Calendar.getInstance();
        SimpleDateFormat iso=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
        String start=iso.format(today.getTime());
        today.add(Calendar.DATE,-13);
        String recent=iso.format(today.getTime());
        today.add(Calendar.DATE,43);
        String end=iso.format(today.getTime());
        List<String> ids=new ArrayList<>(shows.keySet());
        int from=checked,to=Math.min(from+10,ids.size());
        h.work(()->{
            List<List<Episode>> results=new ArrayList<>();
            for(int i=from;i<to&&version==h.revision;i++){
                String id=ids.get(i);
                try{results.add(upcoming(id,Api.episodes(id),recent,end));}
                catch(Exception unavailable){results.add(null);}
            }
            return results;
        },results->{
            for(List<Episode> batch:results){
                checked++;
                if(batch==null)failed++;
                else for(Episode episode:batch)if(episode.day.compareTo(start)>=0)schedule.add(episode);
            }
            Collections.sort(schedule,(a,b)->{
                int order=a.day.compareTo(b.day);
                if(order==0)order=a.id.compareTo(b.id);
                if(order==0)order=Integer.compare(a.season,b.season);
                return order==0?Integer.compare(a.number,b.number):order;
            });
            render(null);
            try{NewEpisodes.update(h,shows.keySet(),ids,from,results);}
            catch(Exception error){h.status.append("   ·   Home update failed");}
        });
    }
    private void render(String focus){
        h.screen("Episode calendar","Next 30 days   ·   "+checked+"/"+shows.size()+" series checked   ·   "+schedule.size()+" episodes"+(failed>0?"   ·   "+failed+" lookups failed":""));
        if(checked<shows.size())h.button(h.content,"Check next "+Math.min(10,shows.size()-checked)+" series",this::load);
        h.button(h.content,"Refresh calendar",()->new EpisodeCalendar(h).show());
        if(schedule.isEmpty())h.content.addView(h.text("No upcoming dates found in the available results.",16,Home.MUTED));
        String previous="";
        for(Episode episode:schedule){
            if(!previous.equals(episode.day)){
                previous=episode.day;
                h.content.addView(h.text(previous,17,Home.GOLD));
            }
            String title=shows.get(episode.id);
            TextView entry=h.button(h.content,title+"   ·   S"+episode.season+" E"+episode.number,
                ()->h.go(()->render(episode.key()),()->h.openTitle(episode.id,"series",title)));
            if(episode.key().equals(focus)||focus==null&&episode==schedule.get(0))entry.requestFocus();
        }
    }
}
