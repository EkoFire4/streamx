package app.mediaforge.tv;

import java.util.LinkedHashMap;
import java.util.Map;

/** Only feed fingerprints are serialized. The vault provides encryption and slot binding. */
final class FeedHistory {
    static final long TTL=7L*86400000;
    private final LinkedHashMap<String,Entry> recent=new LinkedHashMap<>();
    private static final class Entry {
        final int value;
        final long time;
        Entry(int value,long time){this.value=value;this.time=time;}
    }
    FeedHistory(String data,long now){
        if(data==null)return;
        for(String line:data.split("\n")){
            String[] fields=line.split(",");
            if(fields.length!=3)continue;
            try{
                long time=Long.parseLong(fields[2]);
                if(time>0&&time<=now&&time>now-TTL)put(fields[0],Integer.parseInt(fields[1]),time);
            }catch(NumberFormatException ignored){}
        }
    }
    int score(String id){
        Entry e=recent.get(id);
        return e==null?0:e.value;
    }
    void put(String id,int value,long time){
        if(id==null||!id.matches("[A-Za-z0-9+/]{43}=")||value< -4||value>3)return;
        recent.remove(id);
        if(value!=0)recent.put(id,new Entry(value,time));
        if(recent.size()>256)recent.remove(recent.keySet().iterator().next());
    }
    String encode(){
        StringBuilder text=new StringBuilder();
        for(Map.Entry<String,Entry> row:recent.entrySet()){
            Entry e=row.getValue();
            text.append(row.getKey()).append(',').append(e.value).append(',').append(e.time).append('\n');
        }
        return text.toString();
    }
}
