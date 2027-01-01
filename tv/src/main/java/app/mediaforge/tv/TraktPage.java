package app.mediaforge.tv;

import android.app.AlertDialog;
import android.widget.*;
import org.json.*;
import static app.mediaforge.tv.Home.*;

final class TraktPage {
    final Home h;
    final Trakt api;
    TraktPage(Home h){this.h=h;api=new Trakt(h);}
    void show(){
        h.screen("Trakt","Applies to the current profile. Only titles you explicitly send are uploaded.");
        if(!api.linked()){connect();return;}
        TraktProgress progress=new TraktProgress(h,api);
        h.button(h.content,"Send resume point to Trakt",()->h.go(this::show,()->progress.show(true)));
        h.button(h.content,"Get resume point from Trakt",()->h.go(this::show,()->progress.show(false)));
        for(String type:new String[]{"movies","shows"}){
            String label=type.equals("movies")?"Movies":"Series";
            h.content.addView(h.text(label,18,GOLD));
            TextView watch=list("Watchlist","sync/watchlist/"+type,type);
            if(type.equals("movies"))watch.requestFocus();
            list("Recommendations","recommendations/"+type,type);
            list("Recent history","sync/history/"+(type.equals("movies")?"movies":"episodes"),type);
        }
        h.button(h.content,"Send a finished title to Trakt",()->h.go(this::show,this::finished));
        h.button(h.content,"Disconnect on this TV",()->new AlertDialog.Builder(h).setTitle("Remove local Trakt credentials?")
            .setMessage("Your Trakt lists stay online. Revoke app access separately in Trakt settings.")
            .setNegativeButton("Cancel",null).setPositiveButton("Disconnect",(d,i)->{
                h.work(()->{api.forget();return true;},ok->show());
            }).show());
    }
    void connect(){
        h.status.setText("Use your own Trakt application from trakt.tv/oauth/applications. Choose the device flow and use urn:ietf:wg:oauth:2.0:oob as the redirect URI. Credentials are encrypted on this TV.");
        EditText client=h.input("Trakt client ID",true),secret=h.input("Trakt client secret",true);
        client.requestFocus();
        h.button(h.content,"Get activation code",()->{
            String id=client.getText().toString().trim(),key=secret.getText().toString().trim();
            if(!id.matches("[A-Za-z0-9_-]{20,128}")||!key.matches("[A-Za-z0-9_-]{20,128}")){
                h.status.setText("Enter both Trakt app credentials.");return;
            }
            client.setText("");secret.setText("");
            h.screen("Trakt","Requesting a one-time code…");
            h.button(h.content,"Start again",this::show).requestFocus();
            h.work(()->api.start(id),code->{
                String device=code.getString("device_code");
                h.screen("Activate Trakt","On your phone visit trakt.tv/activate and enter this code. Keep the code private.");
                h.content.addView(h.text(code.getString("user_code"),32,GOLD));
                long expires=android.os.SystemClock.elapsedRealtime()+code.getLong("expires_in")*1000L;
                long interval=Math.max(5,code.optInt("interval",5))*1000L;
                long[] next={0};
                h.button(h.content,"I approved access",()->{
                    long now=android.os.SystemClock.elapsedRealtime();
                    if(now>=expires){h.status.setText("Code expired. Start again.");return;}
                    if(now<next[0]){h.status.setText("Wait a few seconds before retrying.");return;}
                    next[0]=now+interval;
                    h.status.setText("Checking approval…");
                    h.work(()->{api.finish(id,key,device);return true;},ok->show());
                }).requestFocus();
                h.button(h.content,"Start again",this::show);
            });
        });
    }
    TextView list(String name,String endpoint,String kind){
        return h.button(h.content,name,()->h.go(this::show,()->load(name,endpoint,kind,1)));
    }
    void load(String name,String endpoint,String kind,int page){
        h.screen("Trakt   ·   "+name,"Loading page "+page+"…");
        h.button(h.content,"Back to Trakt",h::onBackPressed).requestFocus();
        h.work(()->new JSONArray(api.call(endpoint+"?page="+page+"&limit=30",null)),raw->{
            JSONArray rows=Trakt.parse(raw.toString());
            h.status.setText(rows.length()+" titles with IMDb IDs   ·   Page "+page);
            for(int i=0;i<rows.length();i++){
                JSONObject item=rows.getJSONObject(i);
                String id=item.getString("id"),title=item.getString("name");
                int year=item.optInt("year");
                TextView entry=h.button(h.content,title+(year>0?"   ·   "+year:""),()->
                    h.go(()->load(name,endpoint,kind,page),()->h.openTitle(id,kind.equals("shows")?"series":"movie",title)));
                if(i==0)entry.requestFocus();
            }
            if(page>1)h.button(h.content,"Previous page",()->load(name,endpoint,kind,page-1));
            if(raw.length()==30&&!endpoint.startsWith("recommendations"))h.button(h.content,"Next page",()->load(name,endpoint,kind,page+1));
        });
    }
    void finished(){
        h.screen("Send to Trakt","Choose a completed movie or episode. Offline entries without a title ID are excluded.");
        try{
            JSONArray items=Library.rows(h,Library.DONE);
            int count=0;
            for(int i=0;i<items.length();i++){
                JSONObject item=items.getJSONObject(i);
                String id=item.getString("key"),title=item.getString("title");
                if(!Rules.id(id))continue;
                long time=item.getLong("finished");
                TextView entry=h.button(h.content,title,()->new AlertDialog.Builder(h).setTitle("Add to Trakt history?")
                    .setMessage(title+"\nThis shares the title and completion time. Sending again can duplicate a play.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Send",(d,n)->write("sync/history",id,false,time)).show());
                if(count++==0)entry.requestFocus();
            }
            if(count==0)h.button(h.content,"No eligible titles   ·   Back",h::onBackPressed).requestFocus();
        }catch(Exception e){h.problem(e);}
    }
    void watchlist(String id,String type,String title){
        h.button(h.content,"Trakt watchlist",()->new AlertDialog.Builder(h).setTitle(title)
            .setItems(new String[]{"Add to Trakt watchlist","Remove from Trakt watchlist"},(d,i)->
                write(i==0?"sync/watchlist":"sync/watchlist/remove",id,type.equals("series"),0)).show());
    }
    void write(String path,String id,boolean series,long time){
        h.status.setText("Updating Trakt…");
        h.work(()->new JSONObject(api.call(path,Trakt.payload(id,series,time))),result->{
            String field=path.endsWith("/remove")?"deleted":"added";
            JSONObject changes=result.optJSONObject(field);
            String kind=id.contains(":")?"episodes":series?"shows":"movies";
            String message=changes!=null&&changes.optInt(kind)>0?"Trakt updated":"Trakt reported no change";
            h.status.setText(message);
            Toast.makeText(h,message,Toast.LENGTH_SHORT).show();
        });
    }
}
