package app.mediaforge.tv;

import android.app.AlertDialog;
import android.text.*;
import android.text.style.*;
import android.widget.TextView;
import java.util.*;
import java.util.regex.Pattern;

final class SportsHub {
    private static final Pattern SPORT=Pattern.compile(
        "(?i)\\b(sports?|football|soccer|basketball|cricket|tennis|rugby|baseball|hockey|boxing|golf|motorsport|formula 1|f1|nba|nfl|nhl|mlb|ufc|premier league|champions league|la liga|bundesliga|serie a|uefa|fifa)\\b");
    private static final Pattern MATCH=Pattern.compile("(?i)\\S\\s+(?:v|vs|versus)\\.?\\s+\\S");
    static final class Event {
        final XmlGuide.Show show;
        final List<Integer> channels=new ArrayList<>();
        Event(XmlGuide.Show show){this.show=show;}
    }
    static List<Event> events(XmlGuide guide,List<LiveList.Channel> rows,long now){
        Map<String,Event> groups=new LinkedHashMap<>();
        for(int i=0;i<rows.size();i++){
            LiveList.Channel channel=rows.get(i);
            TreeMap<Long,XmlGuide.Show> schedule=guide.listings.get(guide.resolve(channel));
            if(schedule==null)continue;
            boolean sports=SPORT.matcher(channel.group+" "+channel.name).find();
            for(XmlGuide.Show show:schedule.values()){
                if(show.end<=now||show.start>=now+21600000L)continue;
                if(!sports&&!SPORT.matcher(show.title).find()&&!MATCH.matcher(show.title).find())continue;
                String key=show.start+"|"+show.title.trim().toLowerCase(Locale.ROOT);
                Event event=groups.get(key);
                if(event==null){event=new Event(show);groups.put(key,event);}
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
    void draw(int offset){
        long now=System.currentTimeMillis();
        List<Event> list=events(live.guide,rows,now);
        int start=offset>=list.size()?0:offset;
        h.screen("Sports Hub",list.isEmpty()?"No sports listings in this guide window. Check the channel filter or refresh the TV guide.":
            list.size()+" broadcasts    ·    Now and next 6 hours    ·    Select to see channels");
        if(list.isEmpty()){h.button(h.content,"Back to TV guide",h::onBackPressed).requestFocus();return;}
        if(start>0)h.button(h.content,"Earlier",()->draw(start-PAGE));
        for(int i=start;i<Math.min(start+PAGE,list.size());i++){
            Event event=list.get(i);
            TextView card=h.button(h.content,"",()->choose(event,start));
            card.setPadding(h.dp(20),h.dp(14),h.dp(20),h.dp(14));
            card.setMaxLines(4);card.setEllipsize(TextUtils.TruncateAt.END);
            card.setLineSpacing(h.dp(3),1);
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
        String[] labels=new String[options.size()];
        for(int j=0;j<labels.length;j++)labels[j]=rows.get(options.get(j)).name;
        new AlertDialog.Builder(h).setTitle(now<event.show.start?
            "Starts at "+clock.format(new Date(event.show.start))+" · Tune in early":"Watch now")
            .setItems(labels,(dialog,j)->live.playSport(rows,options.get(j),()->draw(start)))
            .setNegativeButton("Cancel",null).show();
    }
}
