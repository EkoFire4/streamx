package app.mediaforge.tv;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

final class LiveList {
    static final int MAX_BYTES=8*1024*1024;
    static final Pattern GROUP=Pattern.compile("(?i)group-title=\"([^\"]*)\"");
    static final class Channel {
        final String name,group,url;
        Channel(String name,String group,String url){
            this.name=name;this.group=group;this.url=url;
        }
    }
    static boolean secure(String url){
        try{
            URI u=new URI(url);
            return "https".equalsIgnoreCase(u.getScheme()) && u.getHost()!=null &&
                u.getRawUserInfo()==null && u.getFragment()==null && url.length()<=8192;
        }catch(Exception ignored){return false;}
    }
    static List<Channel> parse(byte[] data,String base){
        if(data.length>MAX_BYTES||!secure(base))throw new IllegalArgumentException();
        String body=new String(data,StandardCharsets.UTF_8).replaceFirst("^\uFEFF","").trim();
        if(!body.startsWith("#EXTM3U"))throw new IllegalArgumentException();
        if(body.contains("#EXT-X-TARGETDURATION:")||body.contains("#EXT-X-STREAM-INF:"))
            return Collections.singletonList(new Channel("Live stream","HLS",base));
        Map<String,Channel> channels=new LinkedHashMap<>();
        String name=null,group="";
        for(String raw:body.split("\r?\n")){
            String line=raw.trim();
            if(line.startsWith("#EXTINF:")){
                boolean quoted=false;
                name=null;
                for(int i=8;i<line.length();i++){
                    char c=line.charAt(i);
                    if(c=='"')quoted=!quoted;
                    if(c==','&&!quoted){
                        Matcher match=GROUP.matcher(line.substring(0,i));
                        group=match.find()?match.group(1).trim():"";
                        name=line.substring(i+1).trim();
                        break;
                    }
                }
            }else if(!line.isEmpty()&&!line.startsWith("#")){
                if(name!=null&&!name.isEmpty()&&name.length()<=160&&group.length()<=100){
                    try{
                        String url=URI.create(base).resolve(line).toString();
                        if(secure(url)&&!channels.containsKey(url))
                            channels.put(url,new Channel(name,group,url));
                    }catch(IllegalArgumentException ignored){}
                }
                name=null;
                if(channels.size()>30000)throw new IllegalArgumentException();
            }
        }
        if(channels.isEmpty())throw new IllegalArgumentException();
        return new ArrayList<>(channels.values());
    }
}
