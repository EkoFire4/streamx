package app.mediaforge.tv;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

final class LiveList {
    static final int MAX_BYTES=8*1024*1024;
    static final Pattern GROUP=Pattern.compile("(?i)group-title=\"([^\"]*)\"");
    static final Pattern GUIDE_ID=Pattern.compile("(?i)(?:^|\\s)tvg-id=\"([^\"]*)\"");
    private static final Pattern NAME=Pattern.compile("(?i)(?:^|\\s)tvg-name=\"([^\"]+)\"");
    static final class InvalidPlaylist extends IllegalArgumentException {
        private InvalidPlaylist(String reason){super(reason);}
    }
    static String problem(Exception e){
        if(e instanceof InvalidPlaylist)return e.getMessage();
        if(e instanceof java.net.SocketTimeoutException)return "Playlist request timed out. Retry or check the provider.";
        if(e instanceof javax.net.ssl.SSLException)return "Secure connection failed. Check the TV clock and provider certificate.";
        if(e instanceof java.net.UnknownHostException)return "Provider address not found. Check the server name and connection.";
        return "Could not import channels. Check the connection and playlist address.";
    }
    static final class Channel {
        final String name,group,url,searchText;
        String favouriteId,guideId="";
        Channel(String name,String group,String url){
            this.name=name;this.group=group;this.url=url;
            searchText=ChannelIndex.normalize(name+" "+group);
        }
    }
    static String xtream(String server,String user,String password)throws Exception{
        String base=server.trim().replaceFirst("/+$","");
        if(!secure(base)||new URI(base).getRawQuery()!=null||user.trim().isEmpty()||password.isEmpty())
            throw new IllegalArgumentException();
        String url=base+"/get.php?username="+java.net.URLEncoder.encode(user,"UTF-8")+
            "&password="+java.net.URLEncoder.encode(password,"UTF-8")+"&type=m3u_plus&output=m3u8";
        if(!secure(url))throw new IllegalArgumentException();
        return url;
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
        if(!body.startsWith("#EXTM3U"))throw new InvalidPlaylist("Provider did not return an M3U playlist. Check the link and login.");
        boolean http=false;
        if(body.contains("#EXT-X-TARGETDURATION:")||body.contains("#EXT-X-STREAM-INF:"))
            return Collections.singletonList(new Channel("Live stream","HLS",base));
        Map<String,Channel> channels=new LinkedHashMap<>();
        String name=null,group="",guideId="";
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
                        Matcher tag=GUIDE_ID.matcher(line.substring(0,i));
                        guideId=tag.find()?tag.group(1).trim():"";
                        name=line.substring(i+1).trim();
                        if(name.isEmpty()){
                            Matcher fallback=NAME.matcher(line.substring(0,i));
                            if(fallback.find())name=fallback.group(1).trim();
                        }
                        break;
                    }
                }
            }else if(!line.isEmpty()&&!line.startsWith("#")){
                if(name!=null&&!name.isEmpty()&&name.length()<=160&&group.length()<=100){
                    try{
                        String url=URI.create(base).resolve(line).toString();
                        if(base.contains("/get.php?")&&URI.create(url).getPath().matches("(?i)^.*/(movie|series)/.*")){
                            name=null;continue;
                        }
                        if(url.regionMatches(true,0,"http://",0,7))http=true;
                        if(secure(url)&&!channels.containsKey(url)){
                            Channel channel=new Channel(name,group,url);
                            channel.guideId=guideId;
                            channels.put(url,channel);
                        }
                    }catch(IllegalArgumentException ignored){}
                }
                name=null;
                if(channels.size()>30000)throw new InvalidPlaylist("Over 30,000 channels. Request a smaller live-only playlist.");
            }
        }
        if(channels.isEmpty())throw new InvalidPlaylist(http?
            "No usable HTTPS channels. HTTP streams detected. Ask for HTTPS channel links.":
            "No playable entries. Use an M3U with named HTTPS live channels.");
        return new ArrayList<>(channels.values());
    }
}
