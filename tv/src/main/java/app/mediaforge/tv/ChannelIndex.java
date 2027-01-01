package app.mediaforge.tv;

import java.util.*;
import java.util.regex.Pattern;

final class ChannelIndex {
    private static final Pattern SPACE=Pattern.compile("[\\s._-]+");
    static String normalize(String name){
        return SPACE.matcher(name.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }
    static List<LiveList.Channel> search(List<LiveList.Channel> channels,String query){
        String[] words=normalize(query).split(" ");
        List<LiveList.Channel> results=new ArrayList<>();
        outer:for(LiveList.Channel c:channels){
            String text=c.searchText;
            for(String part:words)if(!text.contains(part))continue outer;
            results.add(c);
        }
        return results;
    }
    static List<String> remember(String saved,String current){
        List<String> order=new ArrayList<>();
        order.add(current);
        if(saved!=null)for(String entry:saved.split(",")){
            if(!entry.isEmpty()&&!order.contains(entry))order.add(entry);
            if(order.size()==20)break;
        }
        return order;
    }
}
