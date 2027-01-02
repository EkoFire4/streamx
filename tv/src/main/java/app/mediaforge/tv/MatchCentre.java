package app.mediaforge.tv;

import android.app.AlertDialog;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.*;
import java.util.*;
import java.text.SimpleDateFormat;
import org.json.*;

final class MatchCentre {
    static final String[] LEAGUES={"Premier League","Champions League","La Liga","Serie A","Bundesliga","Ligue 1"};
    static final String[] IDS={"eng.1","uefa.champions","esp.1","ita.1","ger.1","fra.1"};
    static final class Team {
        final String name,shortName,badge,score;
        Team(JSONObject entry)throws Exception{
            JSONObject team=entry.getJSONObject("team");
            name=team.getString("displayName").trim();
            shortName=team.optString("shortDisplayName","").trim();
            String image=team.optString("logo","");
            badge=image.startsWith("https://a.espncdn.com/")?image:"";
            score=entry.optString("score","–");
        }
        boolean matches(String text){
            return contains(text,name)||contains(text,shortName);
        }
        boolean contains(String text,String alias){
            String s=ChannelIndex.normalize(alias);
            return s.length()>=3&&(" "+text+" ").contains(" "+s+" ");
        }
    }
    static final class Match {
        Team home,away;
        final long time;
        final String state,detail;
        Match(JSONObject event)throws Exception{
            SimpleDateFormat utc=new SimpleDateFormat("yyyy-MM-dd'T'HH:mm'Z'",Locale.US);utc.setTimeZone(TimeZone.getTimeZone("UTC"));
            time=utc.parse(event.getString("date")).getTime();
            JSONObject type=event.getJSONObject("status").getJSONObject("type");
            state=type.getString("state");detail=type.optString("shortDetail","");
            JSONArray teams=event.getJSONArray("competitions").getJSONObject(0).getJSONArray("competitors");
            for(int i=0;i<teams.length();i++){
                JSONObject item=teams.getJSONObject(i);
                if("home".equals(item.optString("homeAway")))home=new Team(item);
                if("away".equals(item.optString("homeAway")))away=new Team(item);
            }
            if(home==null||away==null||home.name.isEmpty()||away.name.isEmpty())throw new JSONException("Missing team");
        }
        String score(){return "pre".equals(state)?"VS":home.score+"  –  "+away.score;}
        boolean matches(XmlGuide.Show show){
            String text=ChannelIndex.normalize(show.title.replaceAll("[^\\p{L}\\p{N}]+"," "));
            return Math.abs(show.start-time)<=5400000L&&home.matches(text)&&away.matches(text);
        }
    }
    static List<Match> parse(JSONObject data)throws Exception{
        List<Match> result=new ArrayList<>();
        JSONArray events=data.getJSONArray("events");
        for(int i=0;i<events.length()&&result.size()<60;i++){
            try{result.add(new Match(events.getJSONObject(i)));}catch(Exception ignored){}
        }
        Collections.sort(result,(a,b)->Integer.compare(rank(a),rank(b)));
        return result;
    }
    static int rank(Match m){return "in".equals(m.state)?0:"pre".equals(m.state)?1:2;}
    final Home h;
    final LiveTv live;
    final List<LiveList.Channel> rows;
    int league;
    MatchCentre(Home h,LiveTv live,List<LiveList.Channel> rows){this.h=h;this.live=live;this.rows=rows;}
    void open(){
        h.screen("Match Centre","Loading "+LEAGUES[league]+" from ESPN…");
        h.button(h.content,"Cancel",h::onBackPressed).requestFocus();
        int revision=h.revision;
        int selected=league;
        h.pool.execute(()->{
            try{
                List<Match> matches=parse(Api.get("https://site.api.espn.com/apis/site/v2/sports/soccer/"+IDS[selected]+"/scoreboard"));
                h.ui.post(()->{if(revision==h.revision)draw(matches,null);});
            }catch(Exception e){
                h.ui.post(()->{if(revision==h.revision)draw(Collections.emptyList(),"Scoreboard unavailable. Try Refresh.");});
            }
        });
    }
    TextView label(String value,int size,int color){
        TextView t=h.text(value,size,color);
        t.setGravity(Gravity.CENTER);t.setMaxLines(2);return t;
    }
    LinearLayout team(Team team){
        LinearLayout side=h.line(false);side.setGravity(Gravity.CENTER);
        ImageView crest=new ImageView(h);
        side.addView(crest,h.dp(72),h.dp(72));
        if(!team.badge.isEmpty())h.posters.fetch(crest,team.badge);
        side.addView(label(team.name,19,Home.WHITE));
        return side;
    }
    void draw(List<Match> matches,String failure){
        h.screen("Match Centre",failure!=null?failure:matches.isEmpty()?"No fixtures returned. Choose another league.":"ESPN   ·   Scores may be delayed   ·   Select a match to check TV coverage");
        LinearLayout bar=h.line(true);h.content.addView(bar);
        TextView leagues=h.compactAction(h.button(bar,LEAGUES[league]+"   ▾",()->new AlertDialog.Builder(h)
            .setTitle("Competition").setItems(LEAGUES,(d,i)->{league=i;open();}).show()));
        h.compactAction(h.button(bar,"Refresh",this::open));
        if(matches.isEmpty())leagues.requestFocus();
        for(Match m:matches){
            LinearLayout card=h.line(true);card.setGravity(Gravity.CENTER);
            card.setPadding(h.dp(10),h.dp(14),h.dp(10),h.dp(14));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(h.dp(5),h.dp(6),h.dp(5),h.dp(6));
            h.content.addView(card,lp);
            card.addView(team(m.home),new LinearLayout.LayoutParams(0,-2,1));
            LinearLayout middle=h.line(false);middle.setGravity(Gravity.CENTER);
            String status="in".equals(m.state)?"LIVE   "+m.detail:"pre".equals(m.state)?"KICKOFF":m.detail;
            middle.addView(label(status,14,Home.GOLD));
            middle.addView(label(m.score(),30,Home.WHITE));
            middle.addView(label(new SimpleDateFormat("EEE d MMM  ·  HH:mm",Locale.getDefault()).format(new Date(m.time)),14,Home.WHITE));
            card.addView(middle,new LinearLayout.LayoutParams(0,-2,1));
            card.addView(team(m.away),new LinearLayout.LayoutParams(0,-2,1));
            card.setFocusableInTouchMode(true);card.setFocusable(true);
            card.setOnClickListener(v->coverage(m,matches));
            card.setOnFocusChangeListener((v,f)->{
                int size=h.dp(f?142:72);
                for(int side:new int[]{0,2}){
                    LinearLayout team=(LinearLayout)card.getChildAt(side);
                    team.getChildAt(0).setLayoutParams(new LinearLayout.LayoutParams(size,size));
                    ((TextView)team.getChildAt(1)).setTextSize(f?26:19);
                }
                ((TextView)middle.getChildAt(1)).setTextSize(f?48:30);
                card.setMinimumHeight(f?h.dp(242):0);
                if(f)card.post(()->{
                    if(card.hasFocus())card.requestRectangleOnScreen(new android.graphics.Rect(0,0,card.getWidth(),card.getHeight()));
                });
                GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xff123950,0xff10192f,0xff392445});
                bg.setCornerRadius(h.dp(16));bg.setStroke(h.dp(f?3:1),f?Home.GOLD:0xff35455d);v.setBackground(bg);
            });
            card.getOnFocusChangeListener().onFocusChange(card,false);
            if(m==matches.get(0))card.requestFocus();
        }
    }
    void coverage(Match m,List<Match> matches){
        List<LiveList.Channel> choices=new ArrayList<>();
        long now=System.currentTimeMillis();
        Set<LiveList.Channel> airing=new HashSet<>();
        if(live.guide!=null)for(LiveList.Channel row:rows){
            TreeMap<Long,XmlGuide.Show> schedule=live.guide.listings.get(live.guide.resolve(row));
            if(schedule!=null)for(XmlGuide.Show show:schedule.values()){
                if(show.end>now&&m.matches(show)){
                    choices.add(row);
                    if(show.start<=now)airing.add(row);
                    break;
                }
            }
        }
        AlertDialog.Builder dialog=new AlertDialog.Builder(h).setTitle(m.home.name+" vs "+m.away.name);
        if(choices.isEmpty())dialog.setMessage(live.guide==null?"Load sports listings in Sports Hub to match channels.":"No matching broadcast in the current guide window.");
        else{
            Collections.sort(choices,(a,b)->{
                if(airing.contains(a)!=airing.contains(b))return airing.contains(a)?-1:1;
                return Integer.compare(live.health.score(b.url),live.health.score(a.url));
            });
            String[] names=new String[choices.size()];
            for(int i=0;i<names.length;i++)names[i]=(airing.contains(choices.get(i))?"On air":"Upcoming")+"   ·   "+live.health.label(choices.get(i));
            dialog.setItems(names,(d,i)->live.playSport(choices,i,()->draw(matches,null)));
        }
        dialog.setNegativeButton("Close",null).show();
    }
}
