package app.mediaforge.tv;

import java.util.*;
import java.util.regex.Pattern;

/** Schedule evidence always ranks above channel-name hints. */
final class BroadcastFinder {
    private static final Pattern EN=Pattern.compile("\\b(english|eng|uk|gb|usa|us|australia|ireland)\\b");
    private static final Pattern EXTRA=Pattern.compile("\\b(replay|highlights?|preview|review|repeat|classic|post match|pre match)\\b");
    private static final Pattern NOISE=Pattern.compile("[^\\p{L}\\p{N}]+");
    static final class Pick {
        final LiveList.Channel channel;
        final boolean confirmed,english,airing;
        Pick(LiveList.Channel channel,boolean confirmed,boolean airing){
            this.channel=channel;this.confirmed=confirmed;this.airing=airing;
            english=EN.matcher(channel.searchText).find();
        }
    }
    static String text(String value){return ChannelIndex.normalize(NOISE.matcher(value).replaceAll(" "));}
    static List<Pick> find(MatchCentre.Match match,List<LiveList.Channel> rows,XmlGuide guide,FeedHealth health,long now){
        List<Pick> result=new ArrayList<>();
        String league=text(match.competition);
        boolean single=match.away.name.isEmpty();
        String event=text(match.home.name);
        for(var row:rows){
            String key=guide==null?null:guide.resolve(row);
            var schedule=key==null?null:guide.listings.get(key);
            boolean confirmed=false,airing=false,possible=false,conflict=false;
            if(schedule!=null)for(var show:schedule.values()){
                if(show.end<=now)continue;
                long gap=Math.abs(show.start-match.time);
                if(!match.dateOnly&&(gap>5400000L||show.end<=match.time))continue;
                String title=text(show.title);
                if(!match.dateOnly&&show.start<=match.time&&match.time<show.end)conflict=true;
                if(EXTRA.matcher(title).find())continue;
                boolean both=single?event.length()>=5&&title.contains(event):match.matches(show);
                if(both&&!match.dateOnly&&gap<=3600000L){
                    confirmed=true;airing=show.start<=now;break;
                }
                if(both||(!match.dateOnly&&league.length()>=3&&title.contains(league)))possible=true;
            }
            if(!confirmed&&!possible&&!conflict&&!match.dateOnly&&match.time+4*3600000L>now){
                String label=row.searchText;
                possible=(league.length()>=3&&(" "+label+" ").contains(" "+league+" "))
                    ||(league.equals("champions league")&&label.contains("ucl"))
                    ||(!single&&match.home.matches(label)&&match.away.matches(label));
            }
            if(confirmed||possible)result.add(new Pick(row,confirmed,airing));
        }
        result.sort(Comparator.comparing((Pick p)->!p.confirmed).thenComparing(p->!p.airing)
            .thenComparing(p->!p.english).thenComparingInt(p->-health.score(p.channel.url)));
        return result;
    }
}
