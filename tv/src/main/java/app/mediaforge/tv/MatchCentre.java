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
    static final String[] LEAGUES=new String[SportsCalendar.ALL.length];
    static {for(int i=0;i<LEAGUES.length;i++)LEAGUES[i]=SportsCalendar.ALL[i].name;}
    static final class Team {
        final String name,shortName,badge,score;
        final int color;
        Team(String label){
            name=shortName=label;
            ClubStyle style=ClubStyle.of(label);
            color=style.color;badge=style.badge;score="";
        }
        Team(JSONObject entry)throws Exception{
            JSONObject team=entry.getJSONObject("team");
            String hex=team.optString("color","");
            color=hex.matches("[a-fA-F0-9]{6}")?Color.parseColor("#"+hex):
                ClubStyle.of(team.getString("displayName")).color;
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
        String competition;
        final String logo,venue;
        int secondary=-1;
        boolean dateOnly;
        Match(int index,long kickoff,String first,String second,long now){
            secondary=index;competition=LEAGUES[index];time=kickoff;logo=venue=detail="";
            home=new Team(first);away=new Team(second);
            state=time>now?"pre":"scheduled";
        }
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
        String score(){return away.name.isEmpty()?"":secondary>=0||"pre".equals(state)?"VS":home.score+"  –  "+away.score;}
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
    int league=-1,day,selectedMatch;
    String filter="All Events";
    final android.content.SharedPreferences prefs;
    final Set<String> following;
    List<Match> fixtures=Collections.emptyList();
    String warning;
    boolean scheduleOnly;
    MatchCentre(Home h,LiveTv live,List<LiveList.Channel> rows){
        this.h=h;this.live=live;this.rows=rows;
        prefs=h.getSharedPreferences(Profiles.shelf(Profiles.active,"sports"),0);
        if(h.getSharedPreferences("prefs",0).getBoolean(Profiles.shelf(Profiles.active,"mySportsFirst"),false))filter="My Sports";
        following=new HashSet<>(prefs.getStringSet("following",Collections.emptySet()));
    }
    boolean follows(Match m){
        return following.contains("League · "+m.competition)||following.contains("Team · "+m.home.name)
            ||following.contains("Team · "+m.away.name);
    }
    void follow(String name){
        if(!following.add(name))following.remove(name);
        prefs.edit().putStringSet("following",new HashSet<>(following)).apply();
    }
    void manageSaved(){
        List<String> names=new ArrayList<>();
        for(String name:LEAGUES)names.add("League · "+name);
        manage(names,false);
    }
    void manage(List<String> names){manage(names,true);}
    void manage(List<String> names,boolean redraw){
        List<String> options=new ArrayList<>(new LinkedHashSet<>(names));
        for(String item:following)if(!options.contains(item))options.add(item);
        boolean[] checked=new boolean[options.size()];
        for(int i=0;i<checked.length;i++)checked[i]=following.contains(options.get(i));
        new AlertDialog.Builder(h).setTitle("Follow teams and competitions")
            .setMultiChoiceItems(options.toArray(new String[0]),checked,(d,i,on)->{
                if(on!=following.contains(options.get(i)))follow(options.get(i));
            }).setPositiveButton("Done",null).setOnDismissListener(d->{if(redraw)display();}).show();
    }
    Calendar date(int offset){
        Calendar c=Calendar.getInstance();c.add(Calendar.DATE,offset);return c;
    }
    void open(){
        h.screen("Sports Hub","Loading fixtures…");
        h.button(h.content,"Cancel",h::onBackPressed).requestFocus();
        int revision=h.revision;
        int selected=league;
        boolean manual=scheduleOnly;
        String stamp=new SimpleDateFormat("yyyyMMdd",Locale.US).format(date(day).getTime());
        List<Match> result=new ArrayList<>();
        List<Integer> requested=new ArrayList<>();
        for(int i=0;i<LEAGUES.length;i++){
            if(selected>=0?i==selected:i<6||following.contains("League · "+LEAGUES[i]))requested.add(i);
        }
        int[] left={requested.size()}, errors={0};
        for(int i:requested){
            int index=i;
            h.pool.execute(()->{
                if(h.revision!=revision)return;
                List<Match> batch=new ArrayList<>();
                try{
                    batch.addAll(FixtureBackup.load(index,stamp,System.currentTimeMillis(),manual,url->Api.get(url,4000,6000)));
                }catch(Exception e){batch=null;}
                List<Match> matches=batch;
                h.ui.post(()->{
                    if(h.revision!=revision)return;
                    if(matches==null)errors[0]++;else result.addAll(matches);
                    if(--left[0]!=0)return;
                    Collections.sort(result,(a,b)->rank(a)==rank(b)?Long.compare(a.time,b.time):Integer.compare(rank(a),rank(b)));
                    warning=errors[0]>0?"Some competitions unavailable. Try Refresh.":null;
                    fixtures=result;selectedMatch=0;display();
                });
            });
        }
    }
    void display(){
        List<Match> visible=new ArrayList<>();
        for(Match m:fixtures){
            if(filter.equals("My Sports")&&!follows(m))continue;
            if(filter.equals("Live Now")&&rank(m)!=0)continue;
            if(filter.equals("Starting Soon")&&(rank(m)!=1||m.time<System.currentTimeMillis()||m.time>System.currentTimeMillis()+7200000))continue;
            visible.add(m);
        }
        draw(visible,warning!=null?warning:filter.equals("My Sports")?"No followed fixtures here. Use Follow or pick another day.":null);
    }
    void competitions(){competitions(null);}
    void competitions(String group){
        h.go(this::display,()->{
            h.screen("Competitions","Choose a sport to expand its competitions and calendars");
            h.button(h.content,"Featured and followed",()->{league=-1;filter="All Events";h.history.pop();open();}).requestFocus();
            String last="";
            LinearLayout row=null;
            int column=0;
            for(int i=0;i<LEAGUES.length;i++){
                String sport=SportsCalendar.ALL[i].group;
                if(!sport.equals(last)){
                    last=sport;column=0;
                    boolean expanded=sport.equals(group);
                    TextView heading=h.button(h.content,(expanded?"▾  ":"▸  ")+sport,()->{
                        h.history.pop();competitions(expanded?null:sport);
                    });
                    pill(heading,expanded,false,0xff82dcff);
                    heading.setOnFocusChangeListener((v,f)->pill(heading,expanded,f,0xff82dcff));
                    if(expanded)heading.requestFocus();
                }
                if(!sport.equals(group))continue;
                if(column++%3==0){row=h.line(true);h.content.addView(row);}
                int n=i;
                String key="League · "+LEAGUES[n];
                TextView tile=h.button(row,"",()->new AlertDialog.Builder(h).setTitle(LEAGUES[n])
                    .setItems(Arrays.copyOf(new String[]{"View fixtures",following.contains(key)?"Unfollow":"Follow","Table"},n<6?3:2),(d,j)->{
                        if(j==2){table(n);return;}
                        if(j==0){league=n;filter="All Events";h.history.pop();open();}
                        else{follow(key);h.history.pop();competitions();}
                    }).show());
                int games=0;
                for(Match game:fixtures)if(game.competition.equals(LEAGUES[i]))games++;
                String detail=games>0?games+" fixtures":SportsCalendar.ALL[n].path.isEmpty()?"Calendar":"Fixtures";
                tile.setSingleLine(false);tile.setMaxLines(2);tile.setTextSize(15);
                tile.setText((following.contains(key)?"★  ":"")+LEAGUES[i]+"\n"+detail+"   ›");
                int tint=ClubStyle.of(LEAGUES[i]).color;
                tile.setOnFocusChangeListener((v,f)->cardStyle(tile,tint,f));
                cardStyle(tile,tint,false);
                LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)tile.getLayoutParams();
                lp.width=0;lp.weight=1;lp.height=h.dp(78);
            }
        });
    }
    void table(int index){
        h.go(this::display,()->{
            h.screen(LEAGUES[index],"Loading standings…");
            h.button(h.content,"Back",h::onBackPressed).requestFocus();
            h.work(()->LeagueResults.load(index),data->{
                if(data==null){
                    h.status.setText("Standings unavailable from the current feeds.");
                    h.button(h.content,"View fixtures",()->{league=index;filter="All Events";h.history.pop();open();});
                    return;
                }
                try{
                    JSONArray entries=data.getJSONArray("rows");
                    h.status.setText((data.has("date")?"Estimated through "+data.getString("date")+" · football-data.co.uk    ":"")+"P    W    D    L    GD    Pts     ·     OK to follow");
                    for(int i=0;i<entries.length();i++){
                        JSONObject entry=entries.getJSONObject(i);
                        String name=entry.getJSONObject("team").getString("displayName");
                        JSONArray stats=entry.getJSONArray("stats");
                        Map<String,String> values=new HashMap<>();
                        for(int j=0;j<stats.length();j++){
                            JSONObject stat=stats.getJSONObject(j);
                            values.put(stat.optString("name"),stat.optString("displayValue","–"));
                        }
                        String key="Team · "+name;
                        LinearLayout row=h.line(true);h.content.addView(row);
                        TextView team=h.button(row,"",()->{});
                        String rankLabel=(i+1)+"   ";
                        team.setText(rankLabel+(following.contains(key)?"★  ":"")+name);
                        team.setOnClickListener(v->{follow(key);team.setText(rankLabel+(following.contains(key)?"★  ":"")+name);});
                        ((LinearLayout.LayoutParams)team.getLayoutParams()).weight=1;
                        ((LinearLayout.LayoutParams)team.getLayoutParams()).width=0;
                        for(String field:new String[]{"gamesPlayed","wins","ties","losses","pointDifferential","points"})
                            row.addView(line(values.containsKey(field)?values.get(field):"–",14,Home.WHITE),h.dp(56),-2);
                    }
                }catch(Exception e){h.status.setText("No league table available.");}
            });
        });
    }
    void guideSection(boolean fights){
        h.go(this::display,()->{
            if(rows.isEmpty()||fights&&live.guide==null){
                h.screen("Sports Hub","Load your channels and programme guide in Live TV first.");
                h.button(h.content,"Live TV",()->{h.sidebar.select(8);live.show();}).requestFocus();return;
            }
            SportsHub hub=new SportsHub(h,rows,live);
            if(!fights){
                h.screen("League Networks","Sports channels grouped by playlist category");
                Map<String,List<LiveList.Channel>> groups=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                for(LiveList.Channel row:rows){
                    if(!SportsHub.SPORT.matcher(row.group+" "+row.name).find()&&!SportsHub.NETWORK.matcher(row.name).find())continue;
                    String group=row.group.isEmpty()?"Sports":row.group;
                    if(!groups.containsKey(group))groups.put(group,new ArrayList<>());
                    groups.get(group).add(row);
                }
                h.button(h.content,"All sports channels",()->h.go(()->{h.history.pop();guideSection(false);},
                    ()->hub.channels(0,()->new GuideScreen(h,new LiveProviders(h,Profiles.active).active(),live,rows,0).openSports()))).requestFocus();
                for(var group:groups.entrySet()){
                    List<LiveList.Channel> channels=group.getValue();
                    h.button(h.content,group.getKey()+"   ·   "+channels.size()+" channels",()->{
                        String[] labels=new String[channels.size()];
                        for(int i=0;i<labels.length;i++)labels[i]=live.health.label(channels.get(i));
                        new AlertDialog.Builder(h).setTitle(group.getKey()).setItems(labels,
                            (d,i)->live.playSport(channels,i,()->{h.history.pop();guideSection(false);})).show();
                    });
                }
                return;
            }
            h.screen("Fight Night","Boxing, MMA and wrestling in the current TV guide");
            h.button(h.content,"Back",h::onBackPressed).requestFocus();
            int count=0;
            for(SportsHub.Event e:SportsHub.events(live.guide,rows,System.currentTimeMillis())){
                if(!e.show.title.matches("(?i).*\\b(ufc|wwe|boxing|mma|wrestling|aew|bellator|pfl)\\b.*"))continue;
                h.button(h.content,e.show.title+"   ·   "+new SimpleDateFormat("HH:mm",Locale.getDefault()).format(new Date(e.show.start)),()->hub.choose(e,0));
                if(++count==60)break;
            }
            if(count==0)h.status.setText("No fights found in the current guide window.");
        });
    }
    TextView controls(LinearLayout root){
        LinearLayout bar=h.line(true);root.addView(bar,-1,h.dp(43));
        bar.addView(line("SPORTS HUB",16,Home.GOLD));
        HorizontalScrollView days=new HorizontalScrollView(h);days.setFocusable(false);days.setHorizontalScrollBarEnabled(false);
        LinearLayout dates=h.line(true);days.addView(dates);bar.addView(days,new LinearLayout.LayoutParams(0,-1,1));
        for(int i=-1;i<=7;i++){
            int offset=i;
            String text=i==-1?"Yesterday":i==0?"Today":i==1?"Tomorrow":new SimpleDateFormat("EEE d",Locale.getDefault()).format(date(i).getTime());
            TextView button=h.compactAction(h.button(dates,(day==i?"● ":"")+text,()->{day=offset;open();}));
            if(day==i)button.post(()->button.requestRectangleOnScreen(new android.graphics.Rect(0,0,button.getWidth(),button.getHeight()),true));
        }
        h.compactAction(h.button(bar,"Refresh",this::open));
        h.compactAction(h.button(bar,scheduleOnly?"Feed · Backup":"Feed · Auto",()->{
            scheduleOnly=!scheduleOnly;filter="All Events";open();
        }));
        HorizontalScrollView tabs=new HorizontalScrollView(h);tabs.setFocusable(false);tabs.setHorizontalScrollBarEnabled(false);
        LinearLayout nav=h.line(true);tabs.addView(nav);root.addView(tabs,-1,h.dp(44));
        TextView active=null;
        for(String tab:new String[]{"My Sports","Live Now","Starting Soon","Fight Night","All Events","Competitions","League Networks","Tables","Follow"}){
            TextView b=h.compactAction(h.button(nav,(filter.equals(tab)?"● ":"")+tab,()->{
                switch(tab){
                    case "Competitions":competitions();return;
                    case "Tables":new AlertDialog.Builder(h).setTitle("Tables").setItems(Arrays.copyOf(LEAGUES,6),(d,i)->table(i)).show();return;
                    case "League Networks":guideSection(false);return;
                    case "Fight Night":guideSection(true);return;
                    case "Follow":
                        List<String> names=new ArrayList<>();
                        for(String name:LEAGUES)names.add("League · "+name);
                        for(Match m:fixtures){if(m.away.name.isEmpty())continue;names.add("Team · "+m.home.name);names.add("Team · "+m.away.name);}
                        manage(names);return;
                    default:filter=tab;selectedMatch=0;
                        if(tab.equals("Live Now")&&day!=0){day=0;league=-1;open();return;}
                        if(league>=0){league=-1;open();}else display();
                }
            }));
            boolean chosen=filter.equals(tab);
            int tint=tab.equals("Live Now")?0xffff8a93:0xff83e4ff;
            String icon=tab.equals("My Sports")?"★":tab.equals("Live Now")?"●":tab.equals("Starting Soon")?"◷":
                tab.equals("Follow")?"+":tab.equals("Tables")?"≡":tab.equals("Competitions")?"◆":"›";
            b.setText(icon+"  "+tab);
            pill(b,chosen,b.hasFocus(),tint);
            b.setOnFocusChangeListener((v,f)->pill(b,chosen,f,tint));
            if(chosen)active=b;
        }
        return active;
    }
    private void pill(TextView view,boolean active,boolean focused,int accent){
        GradientDrawable shape=new GradientDrawable(GradientDrawable.Orientation.TL_BR,focused?
            new int[]{0xfffff4cf,0xffffcd63}:active?new int[]{0xff23476a,0xff17324d}:new int[]{0xff18283e,0xff101b2e});
        shape.setCornerRadius(h.dp(22));
        shape.setStroke(h.dp(1),focused?Home.GOLD:active?accent:0xff334960);
        view.setBackground(shape);view.setTextColor(focused?0xff101727:active?accent:0xffe3ebfa);
        view.setTypeface(Typeface.DEFAULT_BOLD);
    }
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
        if(m.dateOnly){
            SimpleDateFormat date=new SimpleDateFormat("EEE d MMM",Locale.getDefault());
            date.setTimeZone(TimeZone.getTimeZone("UTC"));
            return date.format(new Date(m.time))+" · Time TBC";
        }
        return new SimpleDateFormat("EEE d MMM  ·  HH:mm",Locale.getDefault()).format(new Date(m.time));
    }
    private String status(Match m){
        if(m.secondary>=0)return "SCHEDULE ONLY";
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
        bar.addView(line(m.competition.isEmpty()?LEAGUES[Math.max(0,league)]:m.competition,big?14:11,Home.WHITE),
            new LinearLayout.LayoutParams(0,-1,1));
        bar.addView(line(big?status(m):rank(m)==0?"LIVE":m.score(),big?14:11,rank(m)==0?0xffffb5ad:Home.GOLD));
        return bar;
    }
    private View crest(Team team,boolean big){
        FrameLayout frame=new FrameLayout(h);
        TextView initials=h.text("",big?30:10,Home.WHITE);
        StringBuilder letters=new StringBuilder();
        for(String word:team.name.split(" +"))if(!word.isEmpty()&&letters.length()<3)letters.append(word.charAt(0));
        initials.setText(letters.toString().toUpperCase(Locale.ROOT));
        initials.setGravity(Gravity.CENTER);
        GradientDrawable disc=new GradientDrawable();
        disc.setColor(shade(team.color,.52f));disc.setShape(GradientDrawable.OVAL);
        disc.setStroke(h.dp(1),0x88ffffff);initials.setBackground(disc);
        int size=h.dp(big?84:20);
        frame.addView(initials,new FrameLayout.LayoutParams(size,size,Gravity.CENTER));
        if(!team.badge.isEmpty()){
            ImageView image=new ImageView(h){
                @Override public void setImageBitmap(android.graphics.Bitmap bitmap){
                    super.setImageBitmap(bitmap);
                    initials.setVisibility(bitmap==null?View.VISIBLE:View.GONE);
                }
            };
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            frame.addView(image,-1,-1);
            h.posters.fetch(image,team.badge);
        }
        return frame;
    }
    private LinearLayout team(Team team,boolean big,boolean showScore){
        LinearLayout side=h.line(!big);side.setGravity(Gravity.CENTER);
        TextView name=line(team.name,big?24:12,Home.WHITE);
        if(big){
            name.setGravity(Gravity.CENTER);
            name.setSingleLine(false);name.setMaxLines(2);
            side.addView(crest(team,true),new LinearLayout.LayoutParams(-1,0,1));
            side.addView(name,-1,-2);
        }else{
            side.setPadding(h.dp(5),0,h.dp(4),0);
            side.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{shade(team.color,.49f),shade(team.color,.24f)}));
            side.addView(crest(team,false),h.dp(20),h.dp(20));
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
        if(m.away.name.isEmpty()){
            TextView title=line(m.home.name,24,Home.WHITE);
            title.setSingleLine(false);title.setMaxLines(3);title.setGravity(Gravity.CENTER);
            sides.addView(title,-1,-1);
        }else{
        sides.addView(team(m.home,true,false),new LinearLayout.LayoutParams(0,-1,1));
        TextView score=line(m.score(),32,Home.WHITE);
        score.setGravity(Gravity.CENTER);score.setBackground(h.bg(0x88071122));
        sides.addView(score,h.dp(132),h.dp(60));
        sides.addView(team(m.away,true,false),new LinearLayout.LayoutParams(0,-1,1));
        }
        LinearLayout foot=h.line(true);
        foot.addView(line(time(m)+(m.venue.isEmpty()?"":"    ·    "+m.venue),13,Home.WHITE),new LinearLayout.LayoutParams(0,-1,1));
        foot.addView(line("‹   "+(selectedMatch+1)+" / "+count+"   ›",13,Home.GOLD));
        hero.addView(foot,-1,h.dp(27));
        hero.setContentDescription(m.home.name+" "+m.score()+" "+m.away.name+" "+time(m));
    }
    private void select(int index,List<Match> matches,LinearLayout hero,LinearLayout rail,TextView credit){
        selectedMatch=index;
        Match selected=matches.get(index);
        feature(hero,selected,matches.size());
        credit.setText(selected.secondary<0?"← → Browse    ·    OK Coverage    ·    ESPN scores may be delayed":
            "Schedule only    ·    "+FixtureBackup.source(selected.secondary));
        if(selected.secondary>=0)android.text.util.Linkify.addLinks(credit,android.text.util.Linkify.WEB_URLS);
        credit.setFocusable(false);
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
    private void cardStyle(TextView tile,int tint,boolean focus){
        GradientDrawable shape=new GradientDrawable(GradientDrawable.Orientation.TL_BR,focus?
            new int[]{0xfffff0cd,Home.GOLD}:new int[]{shade(tint,.56f),0xff14243c});
        shape.setCornerRadius(h.dp(12));
        shape.setStroke(h.dp(1),focus?Home.WHITE:shade(tint,.8f));
        tile.setBackground(shape);tile.setTextColor(focus?0xff0b1428:Home.WHITE);
    }
    private void liveShelf(LinearLayout root){
        long now=System.currentTimeMillis();
        Match next=null;
        for(Match m:fixtures)if(!m.dateOnly&&m.time>now&&(next==null||m.time<next.time))next=m;
        int target=next==null?0:fixtures.indexOf(next);
        TextView feature=h.button(root,"",()->{filter="All Events";selectedMatch=target;display();});
        feature.setSingleLine(false);feature.setMaxLines(3);feature.setTextSize(19);
        feature.setText(next==null?"Explore sports   ›\nView today’s fixtures and calendars":
            "UP NEXT   ·   "+time(next)+"\n"+next.home.name+(next.away.name.isEmpty()?"":"  v  "+next.away.name));
        feature.setOnFocusChangeListener((v,f)->cardStyle(feature,0xff187fa5,f));
        cardStyle(feature,0xff187fa5,false);
        root.addView(line("No confirmed live scores   ·   Browse sports channels",14,Home.WHITE));
        LinearLayout strip=h.line(true);
        root.addView(strip,-1,h.dp(86));
        List<LiveList.Channel> options=new ArrayList<>();
        Set<String> names=new HashSet<>();
        if(live.guide!=null){
            for(var c:rows){
                var show=live.guide.at(live.guide.resolve(c),now,false);
                if(show!=null&&(SportsHub.SPORT.matcher(c.searchText).find()||SportsHub.SPORT.matcher(show.title).find())
                        &&names.add(c.name))options.add(c);
                if(options.size()==4)break;
            }
        }
        for(var c:rows){
            if(options.size()==4)break;
            if(!SportsHub.SPORT.matcher(c.searchText).find()&&!SportsHub.NETWORK.matcher(c.name).find())continue;
            if(names.add(c.name))options.add(c);
            if(options.size()==4)break;
        }
        for(int i=0;i<options.size();i++){
            var c=options.get(i);
            int pos=i;
            var listing=live.guide==null?null:live.guide.at(live.guide.resolve(c),now,false);
            TextView tile=h.button(strip,"",()->live.playSport(options,pos,this::display));
            tile.setSingleLine(false);tile.setMaxLines(3);tile.setTextSize(13);
            tile.setText((listing==null?"▶  Watch channel":"On air · "+listing.title)+"\n"+c.name);
            int tint=ClubStyle.of(c.name).color;
            tile.setOnFocusChangeListener((v,f)->cardStyle(tile,tint,f));
            cardStyle(tile,tint,false);
            var lp=(LinearLayout.LayoutParams)tile.getLayoutParams();lp.width=0;lp.weight=1;
        }
        h.compactAction(h.button(root,rows.isEmpty()?"Open Live TV":"All sports channels   ›",()->guideSection(false)));
    }
    void draw(List<Match> matches,String failure){
        h.screen("Match Centre",failure==null?"":failure);
        h.scroll.setVisibility(View.GONE);h.stage.setVisibility(View.VISIBLE);
        LinearLayout root=h.line(false);
        root.setPadding(h.dp(19),h.dp(9),h.dp(19),h.dp(10));
        h.stage.addView(root,-1,-1);
        TextView leagues=controls(root);
        if(matches.isEmpty()){
            if(filter.equals("Live Now")){liveShelf(root);leagues.requestFocus();return;}
            root.addView(h.text(failure==null?(league<0?"No featured events. Open Competitions to choose a sport.":LEAGUES[league]+" · No events listed for this date."):failure,16,Home.WHITE));
            leagues.requestFocus();return;
        }
        selectedMatch=Math.min(selectedMatch,matches.size()-1);
        LinearLayout hero=h.line(false);
        hero.setPadding(h.dp(16),h.dp(8),h.dp(16),h.dp(7));
        root.addView(hero,new LinearLayout.LayoutParams(-1,0,1));
        TextView credit=line("",12,Home.WHITE);
        root.addView(credit,-1,h.dp(26));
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

            if(m.away.name.isEmpty()){
                TextView title=line(m.home.name,13,Home.WHITE);
                title.setSingleLine(false);title.setMaxLines(2);
                tile.addView(title,-1,h.dp(54));
            }else{
            tile.addView(team(m.home,false,rank(m)!=1),-1,h.dp(27));
            tile.addView(team(m.away,false,rank(m)!=1),-1,h.dp(27));
            }
            tile.addView(line(time(m),11,Home.MUTED),-1,h.dp(22));
            tile.setFocusableInTouchMode(true);tile.setFocusable(true);
            tile.setOnFocusChangeListener((v,f)->{if(f)select(index,matches,hero,rail,credit);});
            tile.setOnClickListener(v->{select(index,matches,hero,rail,credit);coverage(m,matches);});
            tile.setOnKeyListener((v,k,e)->{
                if(k!=KeyEvent.KEYCODE_DPAD_UP)return false;
                if(e.getAction()==KeyEvent.ACTION_DOWN)hero.requestFocus();
                return true;
            });
        }
        hero.setFocusableInTouchMode(true);hero.setFocusable(true);
        hero.setOnClickListener(v->coverage(matches.get(selectedMatch),matches));
        hero.setOnFocusChangeListener((v,f)->select(selectedMatch,matches,hero,rail,credit));
        hero.setOnKeyListener((v,k,e)->{
            if(e.getAction()!=KeyEvent.ACTION_DOWN)return false;
            if(k==KeyEvent.KEYCODE_DPAD_DOWN)return rail.getChildAt(selectedMatch).requestFocus();
            if(k==KeyEvent.KEYCODE_DPAD_UP)return leagues.requestFocus();
            if(k!=KeyEvent.KEYCODE_DPAD_LEFT&&k!=KeyEvent.KEYCODE_DPAD_RIGHT)return false;
            int next=selectedMatch+(k==KeyEvent.KEYCODE_DPAD_LEFT?-1:1);
            if(next<0||next>=matches.size())return false;
            select(next,matches,hero,rail,credit);return true;
        });
        hero.requestFocus();
        if(hero.getChildCount()==0)select(selectedMatch,matches,hero,rail,credit);
    }
    void coverage(Match m,List<Match> matches){
        int revision=h.revision;
        XmlGuide guide=live.guide;
        h.pool.execute(()->{
            List<BroadcastFinder.Pick> results=BroadcastFinder.find(m,rows,guide,live.health,System.currentTimeMillis());
            h.ui.post(()->{
                if(h.revision!=revision||h.isFinishing())return;
                boolean single=m.away.name.isEmpty();
                AlertDialog.Builder dialog=new AlertDialog.Builder(h).setTitle(single?m.home.name:m.home.name+" vs "+m.away.name);
                if(results.isEmpty())dialog.setMessage(guide==null?"No matching channel labels. Load a programme guide for better results.":"No matching broadcast in the current guide window.");
                else{
                    List<LiveList.Channel> choices=new ArrayList<>();
                    String[] names=new String[results.size()];
                    for(int i=0;i<names.length;i++){
                        var pick=results.get(i);
                        choices.add(pick.channel);
                        names[i]=(pick.confirmed?(pick.airing?"Confirmed · On air":"Confirmed · Upcoming"):"Possible")
                            +"   ·   "+live.health.label(pick.channel);
                    }
                    dialog.setItems(names,(d,i)->live.playSport(choices,i,()->draw(matches,null)));
                }
                dialog.setNeutralButton("Follow",(d,i)->manage(single?Collections.singletonList("League · "+m.competition):
                    Arrays.asList("Team · "+m.home.name,"Team · "+m.away.name,"League · "+m.competition)));
                dialog.setNegativeButton("Close",null).show();
            });
        });
    }
}
