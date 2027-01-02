package app.mediaforge.tv;

import android.app.AlertDialog;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.widget.*;
import java.util.*;
import java.text.SimpleDateFormat;
import org.json.*;

final class MatchCentre {
    static final String[] LEAGUES={"Premier League","Champions League","La Liga","Serie A","Bundesliga","Ligue 1"};
    static final String[] IDS={"eng.1","uefa.champions","esp.1","ita.1","ger.1","fra.1"};
    static final class Team {
        final String name,shortName,badge,score;
        final int color;
        Team(JSONObject entry)throws Exception{
            JSONObject team=entry.getJSONObject("team");
            String hex=team.optString("color","");
            color=hex.matches("[a-fA-F0-9]{6}")?Color.parseColor("#"+hex):
                ("home".equals(entry.optString("homeAway"))?0xff2469ab:0xff973562);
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
        final String competition,logo,venue;
        Match(JSONObject event,String competition,String logo)throws Exception{
            this.competition=competition;
            this.logo=logo;
            JSONObject place=event.getJSONArray("competitions").getJSONObject(0).optJSONObject("venue");
            venue=place==null?"":place.optString("fullName","");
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
        JSONArray leagues=data.optJSONArray("leagues");
        JSONObject league=leagues==null?null:leagues.optJSONObject(0);
        String title=league==null?"":league.optString("name","");
        JSONArray logos=league==null?null:league.optJSONArray("logos");
        JSONObject logo=logos==null?null:logos.optJSONObject(0);
        String image=logo==null?"":logo.optString("href","");
        if(!image.startsWith("https://a.espncdn.com/"))image="";
        JSONArray events=data.getJSONArray("events");
        for(int i=0;i<events.length()&&result.size()<60;i++){
            try{result.add(new Match(events.getJSONObject(i),title,image));}catch(Exception ignored){}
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
    int selectedMatch;
    private TextView line(String value,int size,int color){
        TextView t=h.text(value,size,color);
        t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(h.dp(5),0,h.dp(5),0);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    private int shade(int color,float strength){
        return androidx.core.graphics.ColorUtils.blendARGB(0xff0b1428,color,strength);
    }
    private ImageView logo(String url){
        ImageView icon=new ImageView(h);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if(!url.isEmpty())h.posters.fetch(icon,url);
        return icon;
    }
    private String time(Match m){
        return new SimpleDateFormat("EEE d MMM  ·  HH:mm",Locale.getDefault()).format(new Date(m.time));
    }
    private String status(Match m){
        return rank(m)==0?"LIVE  "+m.detail:rank(m)==1?"UPCOMING":"FINAL";
    }
    private LinearLayout competition(Match m,boolean big){
        LinearLayout bar=h.line(true);
        int size=h.dp(big?26:17);
        if(!m.logo.isEmpty()){
            ImageView icon=logo(m.logo);
            icon.setBackground(h.bg(0xeef5f7ff));icon.setPadding(2,2,2,2);
            bar.addView(icon,size,size);
        }
        bar.addView(line(m.competition.isEmpty()?LEAGUES[league]:m.competition,big?14:11,Home.WHITE),
            new LinearLayout.LayoutParams(0,-1,1));
        bar.addView(line(big?status(m):rank(m)==0?"LIVE":m.score(),big?14:11,rank(m)==0?0xffffb5ad:Home.GOLD));
        return bar;
    }
    private LinearLayout team(Team team,boolean big,boolean showScore){
        LinearLayout side=h.line(!big);side.setGravity(Gravity.CENTER);
        TextView name=line(team.name,big?24:12,Home.WHITE);
        if(big){
            name.setGravity(Gravity.CENTER);
            name.setSingleLine(false);name.setMaxLines(2);
            side.addView(logo(team.badge),new LinearLayout.LayoutParams(-1,0,1));
            side.addView(name,-1,-2);
        }else{
            side.setPadding(h.dp(5),0,h.dp(4),0);
            side.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{shade(team.color,.49f),shade(team.color,.24f)}));
            side.addView(logo(team.badge),h.dp(20),h.dp(20));
            side.addView(name,new LinearLayout.LayoutParams(0,-1,1));
            if(!"–".equals(team.score)&&!team.score.isEmpty()&&showScore)
                side.addView(line(team.score,12,Home.WHITE));
        }
        return side;
    }

    private void feature(LinearLayout hero,Match m,int count){
        hero.removeAllViews();
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{shade(m.home.color,.32f),shade(m.home.color,.56f),0xff10192f,
                shade(m.away.color,.56f),shade(m.away.color,.32f)});
        bg.setCornerRadius(h.dp(15));bg.setStroke(h.dp(2),hero.hasFocus()?Home.GOLD:0xff43536a);
        hero.setBackground(bg);
        hero.addView(competition(m,true),-1,h.dp(30));
        LinearLayout sides=h.line(true);
        hero.addView(sides,new LinearLayout.LayoutParams(-1,0,1));
        sides.addView(team(m.home,true,false),new LinearLayout.LayoutParams(0,-1,1));
        TextView score=line(m.score(),32,Home.WHITE);
        score.setGravity(Gravity.CENTER);score.setBackground(h.bg(0x88071122));
        sides.addView(score,h.dp(132),h.dp(60));
        sides.addView(team(m.away,true,false),new LinearLayout.LayoutParams(0,-1,1));
        LinearLayout foot=h.line(true);
        foot.addView(line(time(m)+(m.venue.isEmpty()?"":"    ·    "+m.venue),13,Home.WHITE),new LinearLayout.LayoutParams(0,-1,1));
        foot.addView(line("‹   "+(selectedMatch+1)+" / "+count+"   ›",13,Home.GOLD));
        hero.addView(foot,-1,h.dp(27));
        hero.setContentDescription(m.home.name+" "+m.score()+" "+m.away.name+" "+time(m));
    }
    private void select(int index,List<Match> matches,LinearLayout hero,LinearLayout rail){
        selectedMatch=index;
        feature(hero,matches.get(index),matches.size());
        for(int i=0;i<rail.getChildCount();i++){
            View tile=rail.getChildAt(i);
            GradientDrawable bg=h.bg(0xff141f34);
            bg.setStroke(h.dp(2),i==index?(tile.hasFocus()?Home.GOLD:0xff73d3ff):0xff26354e);
            tile.setBackground(bg);
        }
        View tile=rail.getChildAt(index);
        tile.post(()->{
            if(selectedMatch==index)tile.requestRectangleOnScreen(new android.graphics.Rect(0,0,tile.getWidth(),tile.getHeight()),true);
        });
    }
    void draw(List<Match> matches,String failure){
        h.screen("Match Centre",failure==null?"":failure);
        h.scroll.setVisibility(View.GONE);h.stage.setVisibility(View.VISIBLE);
        LinearLayout root=h.line(false);
        root.setPadding(h.dp(19),h.dp(9),h.dp(19),h.dp(10));
        h.stage.addView(root,-1,-1);
        LinearLayout bar=h.line(true);root.addView(bar,-1,h.dp(46));
        bar.addView(line("MATCH CENTRE",17,Home.GOLD),new LinearLayout.LayoutParams(0,-1,1));
        TextView leagues=h.compactAction(h.button(bar,LEAGUES[league]+"   ▾",()->new AlertDialog.Builder(h)
            .setTitle("Competition").setItems(LEAGUES,(d,i)->{league=i;selectedMatch=0;open();}).show()));
        h.compactAction(h.button(bar,"Refresh",this::open));
        if(matches.isEmpty()){
            root.addView(h.text(failure==null?"No fixtures returned. Choose another league.":failure,16,Home.WHITE));
            leagues.requestFocus();return;
        }
        selectedMatch=Math.min(selectedMatch,matches.size()-1);
        LinearLayout hero=h.line(false);
        hero.setPadding(h.dp(16),h.dp(8),h.dp(16),h.dp(7));
        root.addView(hero,new LinearLayout.LayoutParams(-1,0,1));
        root.addView(line("Fixtures     ·     ← → Browse     ·     OK Coverage     ·     ESPN scores may be delayed",12,Home.WHITE),-1,h.dp(26));
        HorizontalScrollView strip=new HorizontalScrollView(h);
        strip.setFocusable(false);strip.setHorizontalScrollBarEnabled(false);
        LinearLayout rail=h.line(true);strip.addView(rail,-2,-1);root.addView(strip,-1,h.dp(106));
        for(int i=0;i<matches.size();i++){
            int index=i;
            Match m=matches.get(i);
            LinearLayout tile=h.line(false);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(h.dp(210),-1);
            lp.setMargins(0,0,h.dp(8),0);rail.addView(tile,lp);
            tile.setPadding(h.dp(4),h.dp(3),h.dp(4),h.dp(3));
            tile.addView(competition(m,false),-1,h.dp(23));

            tile.addView(team(m.home,false,rank(m)!=1),-1,h.dp(27));
            tile.addView(team(m.away,false,rank(m)!=1),-1,h.dp(27));
            tile.addView(line(time(m),11,Home.MUTED),-1,h.dp(22));
            tile.setFocusableInTouchMode(true);tile.setFocusable(true);
            tile.setOnFocusChangeListener((v,f)->{if(f)select(index,matches,hero,rail);});
            tile.setOnClickListener(v->{select(index,matches,hero,rail);coverage(m,matches);});
            tile.setOnKeyListener((v,k,e)->{
                if(k!=KeyEvent.KEYCODE_DPAD_UP)return false;
                if(e.getAction()==KeyEvent.ACTION_DOWN)hero.requestFocus();
                return true;
            });
        }
        hero.setFocusableInTouchMode(true);hero.setFocusable(true);
        hero.setOnClickListener(v->coverage(matches.get(selectedMatch),matches));
        hero.setOnFocusChangeListener((v,f)->select(selectedMatch,matches,hero,rail));
        hero.setOnKeyListener((v,k,e)->{
            if(e.getAction()!=KeyEvent.ACTION_DOWN)return false;
            if(k==KeyEvent.KEYCODE_DPAD_DOWN)return rail.getChildAt(selectedMatch).requestFocus();
            if(k==KeyEvent.KEYCODE_DPAD_UP)return leagues.requestFocus();
            if(k!=KeyEvent.KEYCODE_DPAD_LEFT&&k!=KeyEvent.KEYCODE_DPAD_RIGHT)return false;
            int next=selectedMatch+(k==KeyEvent.KEYCODE_DPAD_LEFT?-1:1);
            if(next<0||next>=matches.size())return false;
            select(next,matches,hero,rail);return true;
        });
        hero.requestFocus();
        if(hero.getChildCount()==0)select(selectedMatch,matches,hero,rail);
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
