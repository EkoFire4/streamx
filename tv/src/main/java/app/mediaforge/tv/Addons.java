package app.mediaforge.tv;

import android.content.Context;
import android.net.Uri;
import android.util.Base64;
import org.json.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Addons {
    static final String HONEY="https://honeyforge.vercel.app";
    static boolean https(String s){
        try{
            URI u=new URI(s);
            return "https".equals(u.getScheme())&&u.getHost()!=null&&u.getRawUserInfo()==null&&u.getFragment()==null;
        }catch(Exception e){return false;}
    }
    static String base(String raw)throws Exception{
        String url=raw.trim().replaceFirst("^(stremio|nuvio)://","https://");
        if(!https(url)||!url.endsWith("/manifest.json")||url.contains("?")||url.length()>32000)
            throw new Api.Failure("Enter a secure add-on URL ending in /manifest.json.");
        return url.substring(0,url.length()-13);
    }
    static String defaults()throws Exception{
        JSONArray rows=Api.get(HONEY+"/api/library").getJSONArray("rows"),ids=new JSONArray();
        for(int i=0;i<rows.length();i++){
            JSONObject r=rows.getJSONObject(i);
            if(!r.optBoolean("needsKey",true)&&"cinemeta".equals(r.optString("src")))ids.put(r.getString("id"));
        }
        if(ids.length()==0)throw new Api.Failure("HoneyForge returned no key-free rows.");
        JSONObject cfg=new JSONObject().put("v",1).put("n","MediaForge").put("r",ids)
            .put("c",new JSONArray()).put("a",new JSONArray()).put("cs","neon").put("k",new JSONObject()).put("x","tv1");
        return HONEY+"/a/"+Base64.encodeToString(cfg.toString().getBytes(StandardCharsets.UTF_8),Base64.URL_SAFE|Base64.NO_PADDING|Base64.NO_WRAP)+"/";
    }
    static List<String> installed(Context c)throws Exception{
        String json=Vault.read(c,"addons");
        JSONArray a=new JSONArray(json==null?"[]":json);
        List<String> list=new ArrayList<>();
        for(int i=0;i<a.length();i++)list.add(a.getString(i));
        return list;
    }
    static boolean streams(JSONObject manifest){
        JSONArray resources=manifest.optJSONArray("resources");
        if(resources!=null)for(int i=0;i<resources.length();i++){
            JSONObject r=resources.optJSONObject(i);
            if("stream".equals(r==null?resources.optString(i):r.optString("name")))return true;
        }
        return false;
    }
    static JSONArray direct(String base,String id)throws Exception{
        if(!Rules.id(id))throw new IllegalArgumentException();
        String type=id.contains(":")?"series":"movie";
        JSONArray data=Api.get(base+"stream/"+type+"/"+id+".json").getJSONArray("streams"),out=new JSONArray();
        for(int i=0;i<data.length()&&out.length()<30;i++){
            JSONObject s=data.optJSONObject(i);
            if(s==null||!https(s.optString("url"))||s.optJSONObject("behaviorHints")!=null&&s.optJSONObject("behaviorHints").has("proxyHeaders"))continue;
            JSONObject hints=s.optJSONObject("behaviorHints");
            out.put(new JSONObject().put("url",s.getString("url"))
                .put("size",hints==null?0:hints.optLong("videoSize",0))
                .put("file",hints==null?"":hints.optString("filename","")).put("label",s.optString("name","Add-on")+"  •  "+s.optString("title",s.optString("description","HTTPS video"))));
        }
        return out;
    }
}
