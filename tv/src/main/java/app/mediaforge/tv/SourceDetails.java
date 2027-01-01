package app.mediaforge.tv;

import java.util.*;
import java.util.regex.*;

/** Only display known tags. Provider metadata is not a verified track list. */
final class SourceDetails {
    private static final Pattern HDR=Pattern.compile("(?i)\\b(HDR10[+]|HDR10|HDR|HLG)(?![a-z0-9])");
    private static final Pattern CHANNELS=Pattern.compile("(?i)(?:\\b|ddp?|aac|ac3|dts)([57]\\.1|2\\.0)\\b");
    private final Set<String> video,audio;
    SourceDetails(Set<String> video,Set<String> audio){
        this.video=video;
        this.audio=audio;
    }

    String describe(String raw){
        String tags=raw.replace('_',' ');
        List<String> parts=new ArrayList<>();
        int height=SourcePolicy.height(tags);
        if(height>0)parts.add(height==2160?"4K":height+"p");
        boolean missingVideo=false,missingAudio=false;
        for(VideoSupport.Codec c:VideoSupport.Codec.values()){
            if(!c.marker.matcher(tags).find())continue;
            parts.add(c.label);
            missingVideo|=!video.isEmpty()&&!video.contains(c.mime);
        }
        Matcher hdr=HDR.matcher(tags);
        if(hdr.find())parts.add(hdr.group().toUpperCase(Locale.ROOT));
        for(AudioSupport.Codec c:AudioSupport.Codec.values()){
            if(!c.marker.matcher(tags).find())continue;
            parts.add(c.label);
            missingAudio|=!audio.isEmpty()&&!audio.contains(c.mime);
        }
        Matcher channels=CHANNELS.matcher(tags);
        if(channels.find())parts.add(channels.group(1));
        if(SourcePolicy.englishAudio(tags))parts.add("English audio");
        if(missingVideo)parts.add("Video decoder unlisted");
        if(missingAudio)parts.add("Audio decoder unlisted");
        return android.text.TextUtils.join(" · ",parts);
    }
}
