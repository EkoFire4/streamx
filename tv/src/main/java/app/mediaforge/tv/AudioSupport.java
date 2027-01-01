package app.mediaforge.tv;

import java.util.*;
import java.util.regex.Pattern;
import org.json.*;

/** Decoder hints only. HDMI passthrough may work without a local decoder. */
final class AudioSupport {
    enum Codec {
        AAC("AAC","audio/mp4a-latm","aac|he[ .-]?aac"),
        AC3("Dolby Digital","audio/ac3","(?<!e[ .-])ac[ .-]?3|dd(?![+])"),
        EAC3("Dolby Digital Plus","audio/eac3","e[ .-]?ac[ .-]?3|ddp|dd[+]"),
        TRUEHD("Dolby TrueHD","audio/true-hd","true[ .-]?hd"),
        DTS("DTS","audio/vnd.dts","dts(?![ .-]?hd)"),
        DTSHD("DTS-HD","audio/vnd.dts.hd","dts[ .-]?hd"),
        OPUS("Opus","audio/opus","opus"),
        FLAC("FLAC","audio/flac","flac");
        final String label,mime;
        final Pattern marker;
        Codec(String label,String mime,String token){
            this.label=label;this.mime=mime;
            marker=Pattern.compile("(?i)(?<![a-z0-9])(?:"+token+")(?:[257][.]1|2[.]0)?(?![a-z0-9])");
        }
    }
    static String report(){
        Set<String> types=VideoSupport.scan("audio/");
        if(types.isEmpty())return "Audio decoder information unavailable. Ranking unchanged.";
        StringBuilder result=new StringBuilder();
        for(Codec codec:Codec.values())result.append(codec.label).append("   ·   ")
            .append(types.contains(codec.mime)?"Decoder found":"No decoder listed").append('\n');
        return result+"\nHDMI passthrough may work without a local decoder. This check cannot confirm surround sound or Atmos output.";
    }
    static boolean missing(String label,Set<String> types){
        boolean identified=false;
        for(Codec codec:Codec.values())if(codec.marker.matcher(label).find()){
            if(types.contains(codec.mime))return false;
            identified=true;
        }
        return identified;
    }
    static JSONArray prioritize(JSONArray rows,Set<String> types,boolean english)throws JSONException{
        if(types.isEmpty())return rows;
        // Keep English preference boundaries intact, including across provider groups.
        JSONArray result=new JSONArray();
        List<JSONObject> deferred=new ArrayList<>();
        boolean previous=false;
        for(int i=0;i<rows.length();i++){
            JSONObject item=rows.getJSONObject(i);
            String label=item.optString("file")+" "+item.optString("label");
            boolean preferred=english&&SourcePolicy.englishAudio(label);
            if(preferred!=previous){
                for(JSONObject row:deferred)result.put(row);
                deferred.clear();
            }
            previous=preferred;
            if(missing(label,types))deferred.add(item);else result.put(item);
        }
        for(JSONObject row:deferred)result.put(row);
        return result;
    }
}
