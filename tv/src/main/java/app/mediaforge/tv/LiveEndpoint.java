package app.mediaforge.tv;

import java.net.URI;
import java.util.Locale;

/** Only vary the format of a numeric Xtream live ID. Keep authority and raw query intact. */
final class LiveEndpoint {
    static String backup(LiveList.Channel current,java.util.List<LiveList.Channel> rows){
        return backup(current,rows,new FeedHealth());
    }
    static String backup(LiveList.Channel current,java.util.List<LiveList.Channel> rows,FeedHealth health){
        String best=null;
        if(rows==null||current.guideId.trim().isEmpty())return null;
        for(LiveList.Channel row:rows){
            if(row.guideId.equals(current.guideId)&&row.name.equalsIgnoreCase(current.name)
                &&row.group.equals(current.group)&&!row.url.equals(current.url)
                &&(best==null||health.score(row.url)>health.score(best)))best=row.url;
        }
        return best;
    }
    static String variant(String original,boolean hls){
        if(!LiveList.playable(original,true))return original;
        URI uri=URI.create(original);
        String path=uri.getRawPath();
        String[] parts=path.split("/",-1);
        if(parts.length==5){
            if(!"live".equalsIgnoreCase(parts[1]))return original;
        }else if(parts.length!=4)return original;
        for(int i=1;i<parts.length;i++)if(parts[i].isEmpty())return original;
        String file=parts[parts.length-1].toLowerCase(Locale.ROOT);
        int dot=file.indexOf('.');
        String id=dot<0?file:file.substring(0,dot);
        if(!id.matches("[0-9]+"))return original;
        String suffix=dot<0?"":file.substring(dot);
        if(!suffix.isEmpty()&&!suffix.equals(".ts")&&!suffix.equals(".m3u8"))return original;
        if(hls&&!suffix.equals(".ts")||!hls&&suffix.equals(".ts"))return original;
        int end=original.indexOf('?');
        if(end<0)end=original.length();
        return original.substring(0,end-suffix.length())+(hls?".m3u8":".ts")+original.substring(end);
    }
}
