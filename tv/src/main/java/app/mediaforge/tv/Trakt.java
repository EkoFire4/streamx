package app.mediaforge.tv;

import java.io.*;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
import android.content.Context;

/** Personal Trakt application. No shared app secret is shipped with the APK. */
final class Trakt {
    interface Transport {String send(String endpoint,JSONObject body,String client,String token)throws Exception;}
    final Context context;
    final String slot;
    final Transport transport;
    Trakt(Context c){this(c,Trakt::send);}
    Trakt(Context c,Transport transport){
        context=c.getApplicationContext();
        slot=Profiles.shelf(Profiles.active,"trakt-v1");
        this.transport=transport;
    }
    boolean linked(){return context.getSharedPreferences("secure",0).contains(slot);}
    static String send(String endpoint,JSONObject body,String client,String token)throws Exception{
        HttpURLConnection connection=Api.open("https://api.trakt.tv/"+endpoint);
        try{
            connection.setRequestProperty("Content-Type","application/json");
            connection.setRequestProperty("trakt-api-version","2");
            connection.setRequestProperty("trakt-api-key",client);
            if(token!=null)connection.setRequestProperty("Authorization","Bearer "+token);
            if(body!=null){
                connection.setDoOutput(true);
                try(OutputStream out=connection.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
            }
            int status=connection.getResponseCode();
            if(status<200||status>=300){
                if(endpoint.equals("oauth/device/token")&&status==400)throw new Api.Failure("Approval pending. Finish at trakt.tv/activate and try again.");
                if(status==429)throw new Api.Failure("Trakt is busy. Wait before trying again.");
                if(status==401)throw new Api.Failure("Trakt access expired or denied. Reconnect under Settings.");
                throw new Api.Failure("Trakt request failed (HTTP "+status+").");
            }
            try(InputStream in=connection.getInputStream();ByteArrayOutputStream data=new ByteArrayOutputStream()){
                byte[] b=new byte[8192];int n;
                while((n=in.read(b))!=-1){
                    if(data.size()+n>2000000)throw new IOException();
                    data.write(b,0,n);
                }
                return data.toString("UTF-8");
            }
        }finally{connection.disconnect();}
    }
    JSONObject start(String client)throws Exception{
        return new JSONObject(transport.send("oauth/device/code",new JSONObject().put("client_id",client),client,null));
    }
    private void store(JSONObject credentials,String response)throws Exception{
        JSONObject token=new JSONObject(response);
        long seconds=token.getLong("expires_in");
        for(String name:new String[]{"access_token","refresh_token"}){
            String value=token.getString(name);
            if(value.isEmpty())throw new IOException();
            credentials.put(name,value);
        }
        credentials.put("expires",System.currentTimeMillis()+seconds*1000L);
        Vault.save(context,slot,credentials.toString());
    }
    void finish(String client,String secret,String device)throws Exception{
        synchronized(Trakt.class){
            JSONObject credentials=new JSONObject().put("client_id",client).put("client_secret",secret);
            JSONObject request=new JSONObject(credentials.toString()).put("code",device);
            store(credentials,transport.send("oauth/device/token",request,client,null));
        }
    }
    void forget()throws Exception{
        synchronized(Trakt.class){Vault.save(context,slot,null);}
    }
    String call(String endpoint,JSONObject body)throws Exception{
        String client,access;
        synchronized(Trakt.class){
            String raw=Vault.read(context,slot);
            if(raw==null)throw new Api.Failure("Connect Trakt in Settings.");
            JSONObject credentials=new JSONObject(raw);
            client=credentials.getString("client_id");
            if(credentials.getLong("expires")<=System.currentTimeMillis()+60000){
                JSONObject request=new JSONObject().put("client_id",client).put("client_secret",credentials.getString("client_secret"))
                    .put("refresh_token",credentials.getString("refresh_token")).put("grant_type","refresh_token")
                    .put("redirect_uri","urn:ietf:wg:oauth:2.0:oob");
                store(credentials,transport.send("oauth/token",request,client,null));
            }
            access=credentials.getString("access_token");
        }
        return transport.send(endpoint,body,client,access);
    }
    static JSONObject payload(String id,boolean series,long watched)throws Exception{
        if(!Rules.id(id))throw new IllegalArgumentException();
        String[] parts=id.split(":");
        JSONObject title=new JSONObject().put("ids",new JSONObject().put("imdb",parts[0]));
        JSONObject event=title;
        if(parts.length==3){
            series=true;
            event=new JSONObject().put("number",Integer.parseInt(parts[2]));
            JSONObject season=new JSONObject().put("number",Integer.parseInt(parts[1])).put("episodes",new JSONArray().put(event));
            title.put("seasons",new JSONArray().put(season));
        }
        if(watched>0){
            java.text.SimpleDateFormat format=new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",Locale.US);
            format.setTimeZone(TimeZone.getTimeZone("UTC"));
            event.put("watched_at",format.format(new Date(watched)));
        }
        return new JSONObject().put(series?"shows":"movies",new JSONArray().put(title));
    }
    static JSONArray parse(String json)throws Exception{
        JSONArray rows=new JSONArray(json),out=new JSONArray();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);if(row==null)continue;
            JSONObject title=row.optJSONObject("movie");
            if(title==null)title=row.optJSONObject("show");
            if(title==null)title=row;
            JSONObject ids=title.optJSONObject("ids");
            if(ids==null)continue;
            String id=ids.optString("imdb","");
            if(!id.matches("tt[0-9]{7,12}"))continue;
            JSONObject episode=row.optJSONObject("episode");
            String name=title.optString("title",id);
            if(episode!=null){
                int s=episode.optInt("season",-1),n=episode.optInt("number",-1);
                id+=":"+s+":"+n;
                if(!Rules.id(id))continue;
                name+="   S"+s+" E"+n;
            }
            out.put(new JSONObject().put("id",id).put("name",name).put("year",title.optInt("year",0)));
        }
        return out;
    }
}
