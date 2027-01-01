package app.mediaforge.tv;

import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import java.util.*;
import java.util.regex.Pattern;
import org.json.*;

/** Device-local decoder inventory, not a guarantee for every codec profile or display. */
final class VideoSupport {
    enum Codec {
        AVC("H.264 / AVC","video/avc","[hx][ .-]?264|avc1?"),
        HEVC("H.265 / HEVC","video/hevc","[hx][ .-]?265|hevc|hvc1|hev1"),
        VP9("VP9","video/x-vnd.on2.vp9","vp9|vp09"),
        AV1("AV1","video/av01","av1|av01"),
        DV("Dolby Vision","video/dolby-vision","dolby[ .-]?vision|dovi|dvhe|dvh1");
        final String label,mime;
        final Pattern marker;
        Codec(String label,String mime,String token){
            this.label=label;this.mime=mime;
            marker=Pattern.compile("(?i)(?<![a-z0-9])("+token+")(?![a-z0-9])");
        }
    }
    static Set<String> scan(){return scan("video/");}
    static Set<String> scan(String prefix){
        Set<String> types=new HashSet<>();
        try{
            for(MediaCodecInfo info:new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos())
                if(!info.isEncoder())for(String type:info.getSupportedTypes())
                    if(type.startsWith(prefix))types.add(type.toLowerCase(Locale.ROOT));
        }catch(RuntimeException unavailable){types.clear();}
        return types;
    }
    static String report(){
        Set<String> types=scan();
        if(types.isEmpty())return "Decoder information unavailable. Quick Play keeps its usual order.";
        StringBuilder result=new StringBuilder();
        for(Codec codec:Codec.values())result.append(codec.label).append("   ·   ")
            .append(types.contains(codec.mime)?"Decoder found":"No decoder listed").append('\n');
        return result+"\nIncludes software decoders. Resolution, bit depth, HDR and display compatibility can still affect playback.";
    }
    static JSONArray prioritize(JSONArray rows,Set<String> types)throws JSONException{
        if(types.isEmpty())return rows;
        JSONArray first=new JSONArray();
        List<JSONObject> fallback=new ArrayList<>();
        for(int i=0;i<rows.length();i++){
            JSONObject item=rows.getJSONObject(i);
            String label=item.optString("file")+" "+item.optString("label");
            boolean missing=false;
            for(Codec codec:Codec.values()){
                if(!types.contains(codec.mime)&&codec.marker.matcher(label).find()){
                    missing=true;break;
                }
            }
            if(missing)fallback.add(item);else first.put(item);
        }
        for(JSONObject item:fallback)first.put(item);
        return first;
    }
}
