package app.mediaforge.tv;

import java.util.*;
import java.text.SimpleDateFormat;
import org.json.*;

final class FixtureBackup {
    static String source(int index){return "https://sporting-events.org/data/"+SportsCalendar.ALL[index].slug+"/";}
    interface Fetch {JSONObject get(String url)throws Exception;}

    static List<MatchCentre.Match> load(int index,String stamp,long now,boolean manual,Fetch fetch)throws Exception{
        List<MatchCentre.Match> primary=null;
        boolean stale=false;
        manual=manual||SportsCalendar.ALL[index].path.isEmpty();
        if(!manual)try{
            primary=MatchCentre.parse(fetch.get("https://site.api.espn.com/apis/site/v2/sports/"+SportsCalendar.ALL[index].path+"/scoreboard?dates="+stamp));
            for(var match:primary){
                match.competition=MatchCentre.LEAGUES[index];
                long elapsed=now-match.time;
                if(("pre".equals(match.state)&&elapsed>900000)||("in".equals(match.state)&&elapsed>14400000))stale=true;
            }
            if(!primary.isEmpty()&&!stale)return primary;
        }catch(Exception unavailable){primary=null;}
        try{
            JSONObject data=fetch.get("https://sporting-events.org/data/"+SportsCalendar.ALL[index].slug+".json");
            List<MatchCentre.Match> result=new ArrayList<>();
            SimpleDateFormat day=new SimpleDateFormat("yyyyMMdd",Locale.US);
            SimpleDateFormat utc=new SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.US);
            utc.setTimeZone(TimeZone.getTimeZone("UTC"));utc.setLenient(false);
            JSONArray events=data.getJSONArray("events");
            for(int i=0;i<events.length()&&result.size()<60;i++){
                JSONObject row=events.optJSONObject(i);
                if(row==null||!"scheduled".equals(row.optString("status")))continue;
                String home=row.optString("home_team","").trim(),away=row.optString("away_team","").trim();
                if(home.isEmpty()||away.isEmpty()){
                    home=row.optString("fixture","").trim();away="";
                    if(home.isEmpty())continue;
                }
                String clock=row.optString("time_utc","");
                boolean dateOnly=clock.isEmpty();
                if(!dateOnly&&!clock.matches("[0-9]{2}:[0-9]{2}"))continue;
                try{
                    String date=row.getString("date_utc");
                    Date time=utc.parse(date+" "+(dateOnly?"12:00":clock));
                    if(!(dateOnly?date.replace("-",""):day.format(time)).equals(stamp))continue;
                    var match=new MatchCentre.Match(index,time.getTime(),home,away,dateOnly?Long.MAX_VALUE:now);
                    match.dateOnly=dateOnly;
                    result.add(match);
                }catch(Exception malformed){/* Skip incomplete fixture. */}
            }
            if(!result.isEmpty()||manual)return result;
        }catch(Exception unavailable){if(primary==null||primary.isEmpty())throw unavailable;}
        if(primary==null||stale)throw new java.io.IOException("No current fixture data");
        return primary;
    }
}
