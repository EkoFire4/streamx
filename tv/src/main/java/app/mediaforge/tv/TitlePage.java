package app.mediaforge.tv;

import android.app.AlertDialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.*;
import org.json.*;
import java.util.*;
import static app.mediaforge.tv.Home.*;

final class TitlePage {
    final Home h;
    final String id,type;
    String title;
    JSONObject meta;
    final TreeMap<Integer,TreeMap<Integer,JSONObject>> seasons=new TreeMap<>();
    int selected=-1;

    TitlePage(Home home,String id,String type,String name){
        h=home;this.id=id;this.type=type;title=name;
    }
    static String value(JSONObject data,String key){
        return data.isNull(key)?"":data.optString(key).trim();
    }
    static String names(JSONObject data,String key,int limit){
        JSONArray list=data.optJSONArray(key);
        if(list==null)return value(data,key);
        List<String> out=new ArrayList<>();
        for(int i=0;i<list.length()&&out.size()<limit;i++){
            if(list.opt(i) instanceof String&&!list.optString(i).isEmpty())out.add(list.optString(i));
        }
        return TextUtils.join(", ",out);
    }
    void show(JSONObject seed){
        if(!id.matches("tt[0-9]{7,12}")||!("series".equals(type)||"movie".equals(type))){
            h.screen(title,"Invalid title identifier");return;
        }
        meta=seed;
        render(true);
        h.work(()->{
            try{return Api.get(Api.META+"/meta/"+type+"/"+id+".json").getJSONObject("meta");}
            catch(Exception unavailable){return null;}
        },data->{
            if(data==null){
                render(false);
                h.status.setText("Details unavailable. Check your connection.");
                return;
            }
            meta=data;
            if(!value(data,"name").isEmpty())title=value(data,"name");
            int focus=h.content.indexOfChild(h.getCurrentFocus());
            boolean side=h.sidebar.hasFocus();
            render(false);
            if(side)h.sidebar.focusActive();
            else if(focus>2&&focus<h.content.getChildCount())h.content.getChildAt(focus).requestFocus();
        });
    }
    void index(JSONArray videos){
        seasons.clear();
        if(videos==null)return;
        for(int i=0;i<videos.length();i++){
            JSONObject e=videos.optJSONObject(i);
            if(e==null)continue;
            int s=e.optInt("season",-1),n=Api.episodeNumber(e);
            if(s<0||s>9999||n<0||n>9999)continue;
            if(!seasons.containsKey(s))seasons.put(s,new TreeMap<>());
            seasons.get(s).put(n,e);
        }
        if(!seasons.isEmpty()&&!seasons.containsKey(selected)){
            Integer regular=seasons.ceilingKey(1);
            selected=regular==null?0:regular;
        }
    }
    void hero(){
        FrameLayout frame=new FrameLayout(h);
        h.content.addView(frame,0,new LinearLayout.LayoutParams(-1,h.dp(220)));
        ImageView art=new ImageView(h);art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frame.addView(art);
        h.posters.backdrop(art,value(meta,"background"));
        LinearLayout copy=h.line(false);
        copy.setGravity(Gravity.CENTER_VERTICAL);
        copy.setPadding(h.dp(14),0,h.dp(12),0);
        copy.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{BG,0xe6090d15,0xb0090d15,0x18090d15}));
        frame.addView(copy);
        if(!value(meta,"background").isEmpty()){
            copy.setTranslationX(-h.dp(10));copy.setAlpha(.65f);
            copy.animate().translationX(0).alpha(1f).setDuration(220).start();
        }
        List<String> facts=new ArrayList<>();
        facts.add("movie".equals(type)?"MOVIE":"SERIES");
        for(String key:new String[]{"releaseInfo","runtime","imdbRating"}){
            String v=value(meta,key);
            if(!v.isEmpty())facts.add(key.equals("imdbRating")?"IMDb "+v:v);
        }
        copy.addView(h.text(TextUtils.join("   ·   ",facts),14,GOLD));
        TextView heading=h.text(title,26,WHITE);
        heading.setTypeface(Typeface.DEFAULT_BOLD);heading.setMaxLines(2);
        heading.setEllipsize(TextUtils.TruncateAt.END);copy.addView(heading);
        TextView plot=h.text(value(meta,"description"),15,WHITE);
        plot.setMaxLines(4);plot.setEllipsize(TextUtils.TruncateAt.END);
        copy.addView(plot,new LinearLayout.LayoutParams((int)(h.getResources().getDisplayMetrics().widthPixels*.49),-2));
    }
    String seasonName(int number){return number==0?"Specials":"Season "+number;}
    void explore(String field,boolean genre,Runnable back){
        JSONArray values=meta.optJSONArray(field);
        if(values==null)return;
        Set<String> choices=new LinkedHashSet<>();
        for(int i=0;i<values.length()&&choices.size()<20;i++){
            if(!(values.opt(i) instanceof String))continue;
            String value=values.optString(i).trim();
            if(Discover.safe(value)&&(!genre||Discover.genreIndex(value,type)>0))choices.add(value);
        }
        if(choices.isEmpty())return;
        String[] labels=choices.toArray(new String[0]);
        String label=genre?"Browse by genre":"Explore cast";
        h.button(h.content,label,()->new AlertDialog.Builder(h).setTitle(label)
            .setItems(labels,(dialog,index)->h.go(back,()->new Discover(h,genre).fromTitle(type,labels[index]))).show());
    }
    void render(boolean loading){
        boolean movie="movie".equals(type);
        index(meta.optJSONArray("videos"));
        h.screen(title,loading?"Loading details…":names(meta,"genres",4));
        h.content.removeViewAt(0);
        hero();
        Runnable back=()->{if(loading)show(meta);else render(false);};
        if(movie){
            h.button(h.content,"▶   Quick Play",()->h.go(back,()->h.quick(id,title))).requestFocus();
            h.button(h.content,"View sources & downloads",()->h.go(back,()->h.sources(id,title)));
        }else if(!seasons.isEmpty()){
            h.button(h.content,"Episodes   ·   "+seasonName(selected)+"   ·   "+seasons.size()+" seasons",
                ()->h.go(back,()->episodes(-1))).requestFocus();
        }else{
            h.button(h.content,loading?"Loading episodes…":"Retry episode lookup",()->{if(!loading)show(meta);}).requestFocus();
            if(!loading)h.status.setText("No episode information available.");
        }
        h.saveButton(id,type,title);
        if(!value(meta,"description").isEmpty())h.button(h.content,"Full synopsis",()->
            new AlertDialog.Builder(h).setTitle(title).setMessage(value(meta,"description")).setPositiveButton("Close",null).show());
        if(!loading){
            explore("cast",false,back);
            explore("genres",true,back);
        }
        List<String> details=new ArrayList<>();
        for(String field:new String[]{"country","language","awards"}){
            String fact=names(meta,field,3);
            if(!fact.isEmpty())details.add(fact);
        }
        if(!details.isEmpty())h.content.addView(h.text(TextUtils.join("   ·   ",details),14,MUTED));
        for(String key:new String[]{"cast","director","writer"}){
            String people=names(meta,key,8);
            if(people.isEmpty())continue;
            String label=key.equals("cast")?"Cast":key.equals("director")?"Directed by":"Written by";
            h.content.addView(h.text(label,15,GOLD));
            h.content.addView(h.text(people,16,WHITE));
        }
        String genre=names(meta,"genres",1);
        if(!loading&&!genre.isEmpty()){
            h.content.addView(h.text("For you   ·   "+genre,19,GOLD));
            JSONObject seed=new JSONObject();
            try{
                seed.put("id",id);
                for(String field:new String[]{"genres","cast","director"})seed.put(field,meta.opt(field));
            }catch(JSONException e){h.problem(e);return;}
            h.posterRow(Api.META+"/catalog/"+type+"/top/genre="+Uri.encode(genre)+".json",type,seed,back);
        }
    }
    void episodes(int focus){
        TreeMap<Integer,JSONObject> rows=seasons.get(selected);
        h.screen(title,rows.size()+" episodes");
        h.button(h.content,"▼   "+seasonName(selected)+"   ·   Change season",()->{
            List<Integer> keys=new ArrayList<>(seasons.keySet());
            String[] labels=new String[keys.size()];
            for(int i=0;i<keys.size();i++)labels[i]=seasonName(keys.get(i))+"   ·   "+seasons.get(keys.get(i)).size()+" episodes";
            new AlertDialog.Builder(h).setTitle("Choose season").setSingleChoiceItems(labels,keys.indexOf(selected),
                (d,i)->{d.dismiss();selected=keys.get(i);episodes(-1);}).show();
        }).requestFocus();
        h.button(h.content,"↓   Download season",()->h.seasonDownload(id,title,meta.optJSONArray("videos"),selected));
        for(int n:rows.keySet()){
            JSONObject e=rows.get(n);
            String key=id+":"+selected+":"+n;
            String name=Api.episodeName(e);
            String label="S"+selected+" E"+n+"   "+name;
            String summary=value(e,"overview");
            if(summary.isEmpty())summary=value(e,"description");
            String date=value(e,"released");
            if(date.length()>=10)label+="   ·   "+date.substring(0,10);
            String episodeTitle=title+" · "+label;
            TextView entry=h.button(h.content,label+(summary.isEmpty()?"":"\n"+summary),
                ()->h.go(()->episodes(n),()->h.sources(key,episodeTitle)));
            entry.setMaxLines(4);entry.setEllipsize(TextUtils.TruncateAt.END);
            if(n==focus)entry.requestFocus();
        }
    }
}
