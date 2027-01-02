package app.mediaforge.tv;

import java.util.HashMap;
import java.util.Map;

/** Main thread, scoped to the current Live TV browser. Only scores keyed by feed fingerprint leave this class. */
final class FeedHealth {
    private final Map<String,Integer> scores=new HashMap<>();
    void restore(String url,int value){if(value!=0)scores.put(url,value);}
    int score(String url){Integer score=scores.get(url);return score==null?0:score;}
    void stable(String url){scores.put(url,Math.min(3,score(url)+1));}
    void failed(String url){scores.put(url,Math.max(-4,Math.min(-1,score(url)-2)));}
    String label(LiveList.Channel row){
        int value=score(row.url);
        return row.name+(value>0?"   ·   Played smoothly":value<0?"   ·   Recent issue":"");
    }
}
