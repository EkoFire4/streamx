package app.mediaforge.tv;

import android.content.SharedPreferences;
import org.json.*;
import java.util.*;
import java.util.regex.*;

final class SourcePolicy {
    static final String[] RES={"1080p","720p","2160p","480p","Provider order"};
    static final String[] CAPS={"Unlimited","1 GB","2 GB","3 GB","5 GB","8 GB","12 GB","20 GB","40 GB"};
    private static final Pattern PIXELS=Pattern.compile("(?i)(?<![0-9])(2160|1080|720|480)[pi]?\\b|\\b(4k|uhd)\\b");
    final int preferred;
    final long cap;
    SourcePolicy(SharedPreferences prefs){
        this(prefs.getString("resolution",RES[0]),prefs.getString("sizeCap",CAPS[0]));
    }
    SourcePolicy(String resolution,String limit){
        preferred=height(resolution);
        cap=limit.endsWith(" GB")?Long.parseLong(limit.split(" ")[0])*1000000000L:0;
    }
    static int height(String label){
        Matcher m=PIXELS.matcher(label);
        if(!m.find())return 0;
        return m.group(1)==null?2160:Integer.parseInt(m.group(1));
    }
    int score(JSONObject source){
        String label=(source.optString("file")+" "+source.optString("label")).toLowerCase(Locale.ROOT);
        int h=height(label);
        int tier=h==preferred?0:h==0?4000:h<preferred?preferred-h:5000+h;
        int codec=label.contains("av1")||label.contains("dolby vision")?2:
            label.contains("264")||label.contains("avc")?0:1;
        return tier*10+codec;
    }
    JSONArray rank(JSONArray raw){
        List<JSONObject> rows=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        for(int i=0;i<raw.length();i++){
            JSONObject s=raw.optJSONObject(i);
            if(s==null)continue;
            String url=s.optString("url");
            long bytes=s.optLong("size",0);
            if(cap>0&&(bytes<=0||bytes>cap))continue;
            if(url.length()>32000||!Addons.https(url)||!seen.add(url))continue;
            rows.add(s);
        }
        if(preferred>0)Collections.sort(rows,(a,b)->{
            int diff=Integer.compare(score(a),score(b));
            if(diff!=0)return diff;
            long x=a.optLong("size"),y=b.optLong("size");
            return Long.compare(x>0?x:Long.MAX_VALUE,y>0?y:Long.MAX_VALUE);
        });
        return new JSONArray(rows);
    }
}
