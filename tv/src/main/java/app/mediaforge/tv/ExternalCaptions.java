package app.mediaforge.tv;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.Toast;
import androidx.media3.extractor.text.Subtitle;
import androidx.media3.extractor.text.SubtitleParser;
import androidx.media3.extractor.text.subrip.SubripParser;
import androidx.media3.extractor.text.webvtt.WebvttParser;
import androidx.media3.ui.SubtitleView;
import org.json.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.util.*;
import java.util.concurrent.*;

final class ExternalCaptions {
    static final int PICK=129;
    static final String BASE="https://opensubtitles-v3.strem.io/subtitles/";
    private final Player host;
    final SubtitleView overlay;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final String media;
    private final String profile=Profiles.active;
    private List<JSONObject> choices;
    private boolean searching,showResults,closed;
    private Subtitle track;
    private int last=-2,request;
    private String active;

    ExternalCaptions(Player host,String media){
        this.host=host;this.media=media;
        overlay=new SubtitleView(host);
        overlay.setVisibility(View.GONE);
        host.view.addView(overlay,new android.widget.FrameLayout.LayoutParams(-1,-1));
    }
    static String language(String code){
        String tag=code.toLowerCase(Locale.ROOT).replace('_','-');
        if(!tag.matches("[a-z]{2,3}(-[a-z]{2})?"))return "und";
        String iso=tag.split("-")[0];
        switch(iso){
            case "eng":iso="en";break;
            case "fra":case "fre":iso="fr";break;
            case "spa":iso="es";break;
            case "deu":case "ger":iso="de";break;
            case "chi":case "zho":iso="zh";break;
        }
        return new Locale(iso).getDisplayLanguage(Locale.ENGLISH);
    }
    static boolean allowed(String url){
        if(!Addons.https(url))return false;
        Uri uri=Uri.parse(url);
        return uri.getPort()==-1&&uri.getHost()!=null&&uri.getHost().matches("subs[0-9]*\\.strem\\.io")
            &&uri.getPath()!=null&&uri.getPath().contains("/download/");
    }
    static List<JSONObject> options(JSONArray rows,String preferred){
        List<JSONObject> result=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        for(int i=0;i<rows.length()&&result.size()<500;i++){
            JSONObject row=rows.optJSONObject(i);
            if(row==null)continue;
            String url=row.optString("url");
            if(allowed(url)&&seen.add(url))result.add(row);
        }
        String target=language(preferred);
        Collections.sort(result,(a,b)->{
            String x=language(a.optString("lang")),y=language(b.optString("lang"));
            if(x.equals(y))return 0;
            return x.equals(target)?-1:y.equals(target)?1:x.compareTo(y);
        });
        return result;
    }
    static Subtitle parse(InputStream source)throws Exception{
        try(InputStream in=source;ByteArrayOutputStream buffer=new ByteArrayOutputStream()){
            if(in==null)throw new IOException();
            byte[] chunk=new byte[8192];int n;
            while((n=in.read(chunk))!=-1){
                if(buffer.size()+n>2*1024*1024)throw new IOException();
                buffer.write(chunk,0,n);
            }
            byte[] data=buffer.toByteArray();
            String prefix=new String(data,0,Math.min(32,data.length),"UTF-8").replace("\ufeff","").trim();
            SubtitleParser parser=prefix.startsWith("WEBVTT")?new WebvttParser():new SubripParser();
            Subtitle result=parser.parseToLegacySubtitle(data,0,data.length);
            if(result.getEventTimeCount()==0)throw new IOException();
            return result;
        }
    }
    void toast(String text){Toast.makeText(host,text,Toast.LENGTH_LONG).show();}
    void start(){
        if(track!=null){display();return;}
        if(!host.menu.subtitlesOff()&&media!=null&&Rules.id(media)&&host.preference("subtitleLookup",2)==1&&choices==null)
            search(false);
    }
    void search(boolean manual){
        if(media==null||!Rules.id(media)){if(manual)toast("No IMDb ID available. Choose a local subtitle file.");return;}
        if(choices!=null){if(manual)languages();return;}
        showResults|=manual;
        if(manual)toast("Checking OpenSubtitles…");
        if(searching)return;
        searching=true;
        String preferred=host.menu.subtitleLanguage();
        worker.execute(()->{
            List<JSONObject> matches=null;
            try{
                String type=media.contains(":")?"series":"movie";
                matches=options(Api.get(BASE+type+"/"+media+".json").getJSONArray("subtitles"),preferred);
            }catch(Exception ignored){}
            List<JSONObject> results=matches;
            host.runOnUiThread(()->{
                searching=false;
                boolean show=showResults;showResults=false;
                if(closed||host.menu==null||!profile.equals(Profiles.active))return;
                choices=results;
                if(!show)return;
                if(choices==null)toast("Subtitle lookup failed. Try again later.");
                else languages();
            });
        });
    }
    void languages(){
        if(choices.isEmpty()){toast("No matching subtitles found.");choices=null;return;}
        Map<String,List<JSONObject>> groups=new LinkedHashMap<>();
        for(JSONObject row:choices){
            String lang=language(row.optString("lang"));
            if(!groups.containsKey(lang))groups.put(lang,new ArrayList<>());
            groups.get(lang).add(row);
        }
        List<String> keys=new ArrayList<>(groups.keySet());
        String preferred=language(host.menu.subtitleLanguage());
        if(keys.remove(preferred))keys.add(0,preferred);
        String[] labels=new String[keys.size()];
        for(int i=0;i<labels.length;i++)labels[i]=keys.get(i)+"   ·   "+groups.get(keys.get(i)).size();
        host.menu.close();
        host.menu.dialog=new AlertDialog.Builder(host).setTitle("OpenSubtitles · Language")
            .setItems(labels,(d,i)->versions(keys.get(i),groups.get(keys.get(i)))).show();
    }
    void versions(String lang,List<JSONObject> rows){
        String[] labels=new String[rows.size()];
        for(int i=0;i<labels.length;i++){
            JSONObject item=rows.get(i);
            String label=item.optString("movieReleaseName",item.optString("subtitleFileName",""));
            labels[i]=(i+1)+"   "+label.substring(0,Math.min(96,label.length())).replaceAll("[\\p{Cntrl}]"," ");
        }
        host.menu.dialog=new AlertDialog.Builder(host).setTitle(lang+" · Choose a release")
            .setItems(labels,(d,i)->load(null,rows.get(i).optString("url"),lang)).show();
    }
    void pick(){
        try{
            if(Profiles.current(host).has("pin")){
                toast("This profile locks when leaving the player. Use online or embedded subtitles.");return;
            }
            host.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),PICK);
        }catch(Exception e){toast("No document picker available on this device.");}
    }
    void load(Uri local,String url,String label){
        int version=++request;
        worker.execute(()->{
            HttpURLConnection connection=null;
            try{
                Subtitle parsed;
                if(local!=null&&"content".equals(local.getScheme()))parsed=parse(host.getContentResolver().openInputStream(local));
                else{
                    if(url==null||!allowed(url))throw new IOException();
                    connection=Api.open(url);
                    if(connection.getResponseCode()!=200)throw new IOException();
                    parsed=parse(connection.getInputStream());
                }
                host.runOnUiThread(()->{
                    if(closed||version!=request||!profile.equals(Profiles.active))return;
                    track=parsed;active=label;
                    if(host.menu!=null){display();toast("Subtitles · "+label);}
                });
            }catch(Exception failure){
                host.runOnUiThread(()->{if(!closed&&version==request)toast("Could not load subtitles. Choose another release or a UTF-8 SRT or WebVTT file.");});
            }finally{if(connection!=null)connection.disconnect();}
        });
    }
    boolean isActive(){return track!=null&&overlay.getVisibility()==View.VISIBLE;}
    void display(){
        host.view.removeCallbacks(update);
        host.view.setShowSubtitleButton(false);
        if(host.view.getSubtitleView()!=null)host.view.getSubtitleView().setVisibility(View.GONE);
        overlay.setVisibility(View.VISIBLE);
        last=-2;update.run();
    }
    private final Runnable update=new Runnable(){
        public void run(){
            if(track==null||host.menu==null||closed)return;
            long us=(host.menu.player.getCurrentPosition()-host.timing.delay())*1000L;
            int next=track.getNextEventTimeIndex(us);
            if(last!=next){overlay.setCues(track.getCues(us));last=next;}
            host.view.postDelayed(this,80);
        }
    };
    void off(){
        request++;track=null;active=null;
        host.view.removeCallbacks(update);
        overlay.setCues(Collections.emptyList());overlay.setVisibility(View.GONE);
        host.view.setShowSubtitleButton(true);
        if(host.view.getSubtitleView()!=null)host.view.getSubtitleView().setVisibility(View.VISIBLE);
    }
    void menu(){
        host.menu.dialog=new AlertDialog.Builder(host).setTitle(active==null?"External subtitles":"External · "+active)
            .setItems(new String[]{"OpenSubtitles · Send title ID"+(choices==null?"":" ("+choices.size()+")"),
                "Open local SRT or WebVTT","Remove external subtitles",
                "Automatic lookup   ·   "+(host.preference("subtitleLookup",2)==1?"On":"Off")},(d,i)->{
                if(i==0)search(true);
                if(i==1)pick();
                if(i==2)off();
                if(i==3){
                    boolean enabled=host.preference("subtitleLookup",2)==1;
                    if(enabled){host.remember("subtitleLookup",0);toast("Automatic lookup off");}
                    else host.menu.dialog=new AlertDialog.Builder(host).setTitle("Enable automatic subtitle lookup?")
                        .setMessage("Send the IMDb movie or episode ID to OpenSubtitles via Stremio when playback starts, including offline titles. Choose a release manually.")
                        .setNegativeButton("Cancel",null).setPositiveButton("Enable",(a,b)->{host.remember("subtitleLookup",1);search(false);}).show();
                }
            }).show();
    }
    void pause(){showResults=false;}
    void stop(){host.view.removeCallbacks(update);}
    void close(){closed=true;worker.shutdownNow();stop();}
}
