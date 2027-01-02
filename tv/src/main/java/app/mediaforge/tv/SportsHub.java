package app.mediaforge.tv;

import android.app.AlertDialog;
import android.text.*;
import android.text.style.*;
import android.widget.*;
import java.util.*;
import java.util.regex.Pattern;

final class SportsHub {
    private static final Pattern SPORT=Pattern.compile(
        "(?i)\\b(sports?|football|soccer|basketball|cricket|tennis|rugby|baseball|hockey|boxing|golf|motorsport|formula 1|f1|nba|nfl|nhl|mlb|ufc|premier league|champions league|la liga|bundesliga|serie a|uefa|fifa)\\b");
    private static final Pattern MATCH=Pattern.compile("(?i)\\S\\s+(?:v|vs|versus)\\.?\\s+\\S");
    static final class Event {
        XmlGuide.Show show;
        final List<Integer> channels=new ArrayList<>();
        Event(XmlGuide.Show show){this.show=show;}
    }
    static List<Event> events(XmlGuide guide,List<LiveList.Channel> rows,long now){
        return events(guide,rows,now,Window.ALL,"");
    }
    enum Window {
        ALL("All"), NOW("On air"), NEXT("Upcoming");
        final String label;
        Window(String label){this.label=label;}
    }
    static List<Event> events(XmlGuide guide,List<LiveList.Channel> rows,long now,Window window,String query){
        String[] words=ChannelIndex.normalize(query).split(" ");
        Map<String,Event> groups=new LinkedHashMap<>();
        for(int i=0;i<rows.size();i++){
            LiveList.Channel channel=rows.get(i);
            TreeMap<Long,XmlGuide.Show> schedule=guide.listings.get(guide.resolve(channel));
            if(schedule==null)continue;
            boolean sports=SPORT.matcher(channel.group+" "+channel.name).find();
            for(XmlGuide.Show show:schedule.values()){
                if(show.end<=now||show.start>=now+21600000L)continue;
                if(window==Window.NOW&&show.start>now||window==Window.NEXT&&show.start<=now)continue;
                if(!sports&&!SPORT.matcher(show.title).find()&&!MATCH.matcher(show.title).find())continue;
                if(!words[0].isEmpty()){
                    String text=ChannelIndex.normalize(show.title)+" "+channel.searchText;
                    boolean matches=true;
                    for(String word:words)if(!text.contains(word)){matches=false;break;}
                    if(!matches)continue;
                }
                String key=show.start+"|"+show.title.trim().toLowerCase(Locale.ROOT);
                Event event=groups.get(key);
                if(event==null){event=new Event(show);groups.put(key,event);}
                if(show.end>event.show.end)event.show=show;
                event.channels.add(i);
            }
        }
        List<Event> events=new ArrayList<>(groups.values());
        Collections.sort(events,(a,b)->Long.compare(a.show.start,b.show.start));
        return events;
    }

    private final Home h;
    private final List<LiveList.Channel> rows;
    private final LiveTv live;
    private final java.text.DateFormat clock;
    private static final int PAGE=16;
    SportsHub(Home h,List<LiveList.Channel> rows,LiveTv live){
        this.h=h;this.rows=rows;this.live=live;
        clock=android.text.format.DateFormat.getTimeFormat(h);
    }
    private Window window=Window.ALL;
    private String query="";
    private void search(){
        EditText field=new EditText(h);
        field.setSingleLine(true);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(80)});
        field.setHint("Team, competition or channel");
        field.setText(query);
        field.setSelection(query.length());
        new AlertDialog.Builder(h).setTitle("Search Sports Hub").setView(field)
            .setPositiveButton("Search",(d,i)->{query=field.getText().toString().trim();draw(0);})
            .setNegativeButton("Cancel",null).show();
    }
    private static final Pattern NETWORK=Pattern.compile("(?i)\\b(espn|dazn|bein|eurosport|fs1|fs2)\\d*");
    void channels(int start,Runnable guide){
        List<LiveList.Channel> matches=new ArrayList<>();
        for(LiveList.Channel row:rows){
            if(SPORT.matcher(row.group+" "+row.name).find()||
                NETWORK.matcher(row.name).find())matches.add(row);
        }
        h.screen("Sports Hub",matches.isEmpty()?"No sports channels recognised. Load the TV guide to find scheduled events.":
            matches.size()+" sports channels   ·   Match Centre for fixtures and scores");
        LinearLayout actions=h.line(true);h.content.addView(actions);
        TextView load=h.compactAction(h.button(actions,"Match Centre   ·   Scores",()->h.go(()->channels(start,guide),new MatchCentre(h,live,rows)::open)));
        h.compactAction(h.button(actions,"Load sports listings",guide));
        if(matches.isEmpty())load.requestFocus();
        if(start>0)h.button(h.content,"Previous",()->channels(start-PAGE,guide));
        for(int i=start;i<Math.min(start+PAGE,matches.size());i++){
            int position=i;
            TextView item=h.button(h.content,matches.get(i).name,
                ()->live.playSport(matches,position,()->channels(start,guide)));
            if(i==start)item.requestFocus();
        }
        if(start+PAGE<matches.size())h.button(h.content,"More channels",()->channels(start+PAGE,guide));
    }
    void draw(int offset){
        long now=System.currentTimeMillis();
        List<Event> list=events(live.guide,rows,now,window,query);
        int start=offset>=list.size()?0:offset;
        boolean filtered=window!=Window.ALL||!query.isEmpty();
        String summary=list.isEmpty()?(filtered?"No matches. Try clearing filters.":"No sports listings. Refresh the TV guide."):
            list.size()+" broadcasts    ·    Next 6 hours";
        h.screen("Sports Hub",summary+(query.isEmpty()?"":"    ·    "+query));
        LinearLayout bar=h.line(true);
        h.content.addView(bar);
        TextView active=null;
        for(Window choice:Window.values()){
            TextView tab=h.compactAction(h.button(bar,(choice==window?"✓  ":"")+choice.label,()->{
                window=choice;draw(0);
            }));
            if(choice==window)active=tab;
        }
        h.compactAction(h.button(bar,"Search",this::search));
        if(filtered)h.compactAction(h.button(bar,"Clear filters",()->{window=Window.ALL;query="";draw(0);}));
        h.compactAction(h.button(bar,"Match Centre",()->h.go(()->draw(start),new MatchCentre(h,live,rows)::open)));
        if(list.isEmpty()){
            h.button(h.content,"Back to TV guide",h::onBackPressed);
            active.requestFocus();return;
        }
        if(start>0)h.button(h.content,"Earlier",()->draw(start-PAGE));
        for(int i=start;i<Math.min(start+PAGE,list.size());i++){
            Event event=list.get(i);
            TextView card=h.button(h.content,"",()->choose(event,start));
            card.setPadding(h.dp(20),h.dp(14),h.dp(20),h.dp(14));
            card.setMaxLines(4);card.setEllipsize(TextUtils.TruncateAt.END);
            card.setLineSpacing(h.dp(3),1);
            android.view.View.OnFocusChangeListener style=card.getOnFocusChangeListener();
            card.setOnFocusChangeListener((v,f)->{
                style.onFocusChange(v,f);
                card.setTextSize(f?22:15);
                card.setMinHeight(h.dp(f?220:43));
            });
            label(card,event,now);
            if(i==start)card.requestFocus();
        }
        if(start+PAGE<list.size())h.button(h.content,"More broadcasts",()->draw(start+PAGE));
        h.button(h.content,"Update times",()->draw(start));
    }
    private void label(TextView card,Event event,long now){
        XmlGuide.Show show=event.show;
        String state=now<show.start?"UPCOMING":now<show.end?"ON AIR":"ENDED";
        SpannableStringBuilder text=new SpannableStringBuilder(state+"     "+clock.format(new Date(show.start))+" – "+clock.format(new Date(show.end))+"\n");
        int from=text.length();
        text.append(show.title);
        text.setSpan(new RelativeSizeSpan(1.55f),from,text.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new StyleSpan(android.graphics.Typeface.BOLD),from,text.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.append("\n").append(rows.get(event.channels.get(0)).name);
        if(event.channels.size()>1)text.append("   +"+(event.channels.size()-1)+" more");
        card.setText(text);
        long boundary=now<show.start?show.start:show.end;
        int revision=h.revision;
        if(boundary>now)card.postDelayed(()->{
            if(h.revision==revision)label(card,event,System.currentTimeMillis());
        },Math.min(60000,boundary-now+10));
    }
    private void choose(Event event,int start){
        long now=System.currentTimeMillis();
        List<Integer> options=new ArrayList<>();
        for(int i:event.channels){
            XmlGuide.Show show=live.guide.listings.get(live.guide.resolve(rows.get(i))).get(event.show.start);
            if(show.end>now)options.add(i);
        }
        if(options.isEmpty()){draw(0);return;}
        Collections.sort(options,(a,b)->Integer.compare(live.health.score(rows.get(b).url),live.health.score(rows.get(a).url)));
        String[] labels=new String[options.size()];
        for(int j=0;j<labels.length;j++)labels[j]=live.health.label(rows.get(options.get(j)));
        new AlertDialog.Builder(h).setTitle(now<event.show.start?
            "Starts at "+clock.format(new Date(event.show.start))+" · Tune in early":"Watch now")
            .setItems(labels,(dialog,j)->live.playSport(rows,options.get(j),()->draw(start)))
            .setNegativeButton("Cancel",null).show();
    }
}
