package app.mediaforge.tv;

import android.content.Context;
import android.net.Uri;
import java.net.*;
import java.io.*;
import org.json.*;

final class Api {
    static final String META="https://v3-cinemeta.strem.io";
    static class Failure extends IOException {
        final boolean pauseQueue,retry;
        Failure(String msg){this(msg,false,false);}
        Failure(String msg,boolean pauseQueue,boolean retry){
            super(msg);this.pauseQueue=pauseQueue;this.retry=retry;
        }
        static Failure http(int status){
            return new Failure(status==429?"Provider busy. Resume later.":"Request failed (HTTP "+status+"). Check connection and account.",
                status==429||status==401||status==403,status==408||status>=500);
        }
    }
    static HttpURLConnection open(String url)throws Exception{
        HttpURLConnection h=(HttpURLConnection)new URL(url).openConnection();
        h.setInstanceFollowRedirects(false);
        h.setUseCaches(false);
        h.setConnectTimeout(10000);
        h.setReadTimeout(30000);
        h.setRequestProperty("Accept-Encoding","identity");
        return h;
    }
    static JSONObject get(String url)throws Exception{
        HttpURLConnection h=open(url);
        try{
            int status=h.getResponseCode();
            if(status!=200)throw Failure.http(status);
            try(InputStream in=h.getInputStream()){
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                byte[] b=new byte[16384];int n;
                while((n=in.read(b))!=-1){
                    if(out.size()+n>6000000)throw new IOException();
                    out.write(b,0,n);
                }
                return new JSONObject(out.toString("UTF-8"));
            }
        }finally{h.disconnect();}
    }
    static JSONArray search(String type,String q)throws Exception{
        return get(META+"/catalog/"+type+"/top"+(q.isEmpty()?"":"/search="+Uri.encode(q))+".json").getJSONArray("metas");
    }
    static int episodeNumber(JSONObject row){
        return row.optInt("episode",row.optInt("number",-1));
    }
    static String episodeName(JSONObject row){
        String title=row.isNull("title")?"":row.optString("title").trim();
        return title.isEmpty()&&!row.isNull("name")?row.optString("name"):title;
    }
    static JSONArray episodes(String id)throws Exception{
        return get(META+"/meta/series/"+id+".json").getJSONObject("meta").getJSONArray("videos");
    }
    static JSONArray sources(Context c,String id)throws Exception{
        if(!Rules.id(id))throw new Failure("Check the IMDb ID.");
        String key=Vault.read(c,"account");
        if(key==null)throw new Failure("Connect your private account in Settings first.",true,false);
        JSONArray all=get(Rules.BASE+"/u-"+Rules.account(key)+"/stream/"+(id.contains(":")?"series":"movie")+"/"+id+".json").getJSONArray("streams");
        JSONArray found=new JSONArray();
        for(int i=0;i<all.length();i++){
            JSONObject item=all.getJSONObject(i);
            String url=item.optString("url");
            if(!Rules.ticket(url))continue;
            JSONObject hints=item.optJSONObject("behaviorHints");
            String file=hints==null?"":hints.optString("filename","");
            long size=hints==null?0:hints.optLong("videoSize",0);
            found.put(new JSONObject().put("media",id).put("url",url).put("file",file).put("size",size)
                .put("label",item.optString("name")+"  •  "+item.optString("title")));
        }
        return found;
    }
}
