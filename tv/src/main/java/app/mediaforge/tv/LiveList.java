package app.mediaforge.tv;

import java.net.URI;
import java.io.*;
import java.util.zip.GZIPInputStream;
import java.util.*;
import java.util.regex.*;

final class LiveList {
    static final int MAX_BYTES=32*1024*1024;
    static final Pattern GROUP=Pattern.compile("(?i)group-title=\"([^\"]*)\"");
    static final Pattern GUIDE_ID=Pattern.compile("(?i)(?:^|\\s)tvg-id=\"([^\"]*)\"");
    private static final Pattern NAME=Pattern.compile("(?i)(?:^|\\s)tvg-name=\"([^\"]+)\"");
    static final class InvalidPlaylist extends IllegalArgumentException {
        private InvalidPlaylist(String reason){super(reason);}
    }
    static String problem(Exception e){
        if(e instanceof InvalidPlaylist||e instanceof PlaylistFetch.Timeout)return e.getMessage();
        if(e instanceof java.net.SocketTimeoutException)return "Playlist request timed out. Retry or check the provider.";
        if(e instanceof javax.net.ssl.SSLException)return "Secure connection failed. Check the TV clock and provider certificate.";
        if(e instanceof java.net.UnknownHostException)return "Provider address not found. Check the server name and connection.";
        return "Could not import channels. Check the connection and playlist address.";
    }
    private static final Pattern EPG=Pattern.compile("(?i)\\s(?:x-tvg-url|url-tvg|tvg-url)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s]+))");
    static String guideLink(String header,String base){
        Matcher m=EPG.matcher(header);
        while(m.find()){
            String value=m.group(1)!=null?m.group(1):m.group(2)!=null?m.group(2):m.group(3);
            for(String item:value.split(",")){
                String part=item.trim();
                if(part.isEmpty())continue;
                try{
                    String url=URI.create(base).resolve(part).toString();
                    if(secure(url)&&!url.equals(base))return url;
                }catch(IllegalArgumentException ignored){}
            }
        }
        return null;
    }
    static boolean sameProvider(String base,String url){
        if(!secure(base)||!secure(url))return false;
        URI a=URI.create(base),b=URI.create(url);
        return a.getHost().equalsIgnoreCase(b.getHost())&&
            (a.getPort()<0?443:a.getPort())==(b.getPort()<0?443:b.getPort());
    }
    static final class Channel {
        String playlistGuide;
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
        return playable(url,false);
    }
    static boolean playable(String url,boolean compatibility){
        try{
            URI u=new URI(url);
            return ("https".equalsIgnoreCase(u.getScheme())||compatibility&&"http".equalsIgnoreCase(u.getScheme())) && u.getHost()!=null &&
                u.getRawUserInfo()==null && u.getFragment()==null && url.length()<=8192;
        }catch(Exception ignored){return false;}
    }
    static List<Channel> parse(byte[] data,String base){
        try{return read(new ByteArrayInputStream(data),base);}
        catch(IOException e){throw new InvalidPlaylist("Incomplete playlist. Retry the import.");}
    }
    static List<Channel> read(InputStream source,String base)throws IOException{
        return read(source,base,false);
    }
    static List<Channel> read(InputStream source,String base,boolean compatibility)throws IOException{
        if(!secure(base))throw new IllegalArgumentException();
        BufferedInputStream raw=new BufferedInputStream(source);
        raw.mark(2);
        boolean gzip=raw.read()==31&&raw.read()==139;
        raw.reset();
        try(InputStream in=gzip?new GZIPInputStream(raw):raw){
            return decode(in,base,compatibility);
        }catch(java.util.zip.ZipException|EOFException e){
            throw new InvalidPlaylist("Damaged or incomplete playlist. Retry the import.");
        }
    }
    private static List<Channel> decode(InputStream in,String base,boolean compatibility)throws IOException{
        Map<String,Channel> channels=new LinkedHashMap<>();
        String name=null,group="",guideId="";
        String discovered=null;
        boolean header=false,http=false,hls=false;
        byte[] buffer=new byte[16384];
        ByteArrayOutputStream row=new ByteArrayOutputStream();
        int total=0,pos=0,count=0;
        while(true){
            if(pos==count){
                count=in.read(buffer);
                pos=0;
                if(count<0&&row.size()==0)break;
                if(count>0&&(total+=count)>MAX_BYTES)
                    throw new InvalidPlaylist("Playlist exceeds 32 MiB after expansion. Request a live-only export.");
            }
            int start=pos;
            while(pos<count&&buffer[pos]!='\n'&&buffer[pos]!='\r')pos++;
            row.write(buffer,start,pos-start);
            if(row.size()>65536)throw new InvalidPlaylist("Playlist line exceeds 64 KiB. Check the M3U format.");
            if(pos==count)continue;
            if(count<0)count=0;
            else pos++;
            String line=row.toString("UTF-8").trim();
            row.reset();
            if(line.isEmpty())continue;
            if(!header){
                if(line.startsWith("\uFEFF"))line=line.substring(1).trim();
                if(line.isEmpty())continue;
                if(!line.startsWith("#EXTM3U"))throw new InvalidPlaylist("Provider did not return an M3U playlist. Check the link and login.");
                discovered=guideLink(line,base);
                header=true;
                continue;
            }
            if(line.startsWith("#EXT-X-TARGETDURATION:")||line.startsWith("#EXT-X-STREAM-INF:"))hls=true;
            if(hls)continue;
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
                        if(playable(url,compatibility)&&!channels.containsKey(url)){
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
        if(hls)return Collections.singletonList(new Channel("Live stream","HLS",base));
        if(channels.isEmpty())throw new InvalidPlaylist(http?
            "No usable HTTPS channels. HTTP streams detected. Ask for HTTPS channel links.":
            "No playable entries. Use an M3U with named HTTPS live channels.");
        for(Channel channel:channels.values())channel.playlistGuide=discovered;
        return new ArrayList<>(channels.values());
    }
}
