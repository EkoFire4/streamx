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
    final Map<String,String> downloads=new HashMap<>();
    void indexDownloads(JSONArray files){
        downloads.clear();
        for(int i=0;i<files.length();i++){
            JSONObject file=files.optJSONObject(i);
            if(file==null)continue;
            String media=file.optString("media"),job=file.optString("id");
            if((media.equals(id)||media.startsWith(id+":"))&&Rules.id(media)
                &&job.matches("offline-[a-f0-9-]{36}")&&!downloads.containsKey(media))
                downloads.put(media,job.substring(8));
        }
    }
    JSONArray history(String shelf)throws Exception{
        JSONArray rows=Library.rows(h,shelf);
        if(downloads.isEmpty())return rows;
        Map<String,String> ids=new HashMap<>();
        for(Map.Entry<String,String> entry:downloads.entrySet())ids.put("offline-"+entry.getValue(),entry.getKey());
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            String media=ids.get(row.optString("key"));
            if(media!=null)row.put("key",media).put("localCopy",true);
        }
        return rows;
    }
    void local(String key){
        String job=downloads.get(key);
        try{
            JSONObject record=Transfers.load(h,job);
            if(!key.equals(record.optString("media"))||!job.equals(record.optString("job"))
                ||!Transfers.complete(Transfers.file(h,record,true),record.optLong("size")))throw new java.io.IOException();
            h.launchPlayer(new android.content.Intent(h,Player.class).putExtra("job",job));
        }catch(Exception e){h.status.setText("Saved copy unavailable. Reconnect storage or choose a source.");}
    }
    void show(JSONObject seed){
        if(!id.matches("tt[0-9]{7,12}")||!("series".equals(type)||"movie".equals(type))){
            h.screen(title,"Invalid title identifier");return;
        }
        meta=seed;
        render(true);
        JSONArray[] saved=new JSONArray[1];
        h.work(()->{
            saved[0]=Transfers.offlineShelf(h);
            try{return Api.get(Api.META+"/meta/"+type+"/"+id+".json").getJSONObject("meta");}
            catch(Exception unavailable){return null;}
        },data->{
            indexDownloads(saved[0]);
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
            .setItems(labels,(dialog,index)->h.go(back,()->{
                if(genre)new Discover(h,true).fromTitle(type,labels[index]);
                else new CastCredits(h,labels[index]).show(type);
            })).show());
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
            if(!loading&&downloads.containsKey(id))h.button(h.content,"↓   Play saved copy",()->local(id));
            h.button(h.content,"View sources & downloads",()->h.go(back,()->h.sources(id,title)));
        }else if(!seasons.isEmpty()){
            h.button(h.content,"Episodes   ·   "+seasonName(selected)+"   ·   "+seasons.size()+" seasons",
                ()->h.go(back,()->episodes(-1))).requestFocus();
            h.button(h.content,"Find episode",()->h.go(back,()->episodeSearch("")));
            if(!loading)continueSeries(back);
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
    static final class Suggestion {
        final int season,number;
        final long position;
        Suggestion(int s,int n,long ms){season=s;number=n;position=ms;}
    }
    // History is newest first and bounded. Start after the latest completion
    // so a long series does not jump back to episodes that aged out.
    Suggestion suggest(JSONArray watching,JSONArray finished,String today){
        Map<String,JSONObject> done=byKey(finished);
        String anchor=null;
        for(JSONArray shelf:new JSONArray[]{watching,finished}){
            for(int i=0;i<shelf.length();i++){
                JSONObject row=shelf.optJSONObject(i);
                if(row==null)continue;
                String key=row.optString("key");
                if(!key.startsWith(id+":")||!Rules.id(key))continue;
                String[] parts=key.split(":");
                int s=Integer.parseInt(parts[1]),n=Integer.parseInt(parts[2]);
                if(s==0||n==0||!seasons.containsKey(s)||!seasons.get(s).containsKey(n))continue;
                if(shelf==watching){
                    if(row.optLong("position")>0)return new Suggestion(s,n,row.optLong("position"));
                    continue;
                }
                anchor=key;break;
            }
        }
        if(anchor==null)return null;
        boolean after=false;
        for(int s:seasons.keySet())for(int n:seasons.get(s).keySet()){
            String key=id+":"+s+":"+n;
            if(key.equals(anchor))after=true;
            if(!after||s==0||n==0||done.containsKey(key))continue;
            String date=value(seasons.get(s).get(n),"released");
            if(date.length()>=10&&date.substring(0,10).compareTo(today)>0)return null;
            return new Suggestion(s,n,0);
        }
        return null;
    }
    static String spoilerKey(){return Profiles.shelf(Profiles.active,"hideEpisodeSpoilers");}
    boolean hideSpoilers(){return h.getSharedPreferences("prefs",0).getBoolean(spoilerKey(),false);}
    static String synopsis(JSONObject row){
        String overview=value(row,"overview");
        return overview.isEmpty()?value(row,"description"):overview;
    }
    void continueSeries(Runnable back){
        try{
            java.text.SimpleDateFormat day=new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.US);
            day.setTimeZone(TimeZone.getTimeZone("UTC"));
            JSONArray watching=history(Library.WATCH);
            JSONArray finished=history(Library.DONE);
            Suggestion pick=suggest(watching,finished,day.format(new Date()));
            if(pick==null)return;
            String key=id+":"+pick.season+":"+pick.number;
            String label="S"+pick.season+" E"+pick.number+
                (hideSpoilers()&&!byKey(finished).containsKey(key)?"":"   "+Api.episodeName(seasons.get(pick.season).get(pick.number)));
            String action=pick.position>0?"Resume at "+Library.clock(pick.position):"Up next";
            JSONObject progress=byKey(watching).get(key);
            boolean localFirst=downloads.containsKey(key)&&(progress==null||progress.optBoolean("localCopy"));
            if(localFirst)h.button(h.content,"↓   "+action+"   ·   "+label,()->local(key));
            h.button(h.content,"▶   "+(localFirst?"Stream":action)+"   ·   "+label,()->h.go(back,()->h.quick(key,title+" · "+label)));
            if(!localFirst&&downloads.containsKey(key))h.button(h.content,"↓   Play saved episode",()->local(key));
            h.button(h.content,"Show in season",()->{selected=pick.season;h.go(back,()->{filter=Filter.ALL;episodes(pick.number);});});
        }catch(Exception e){h.problem(e);}
    }
    static final int PAGE=12;
    static Map<String,JSONObject> byKey(JSONArray items){
        Map<String,JSONObject> result=new HashMap<>();
        for(int i=0;i<items.length();i++){
            JSONObject item=items.optJSONObject(i);
            if(item!=null&&!result.containsKey(item.optString("key")))result.put(item.optString("key"),item);
        }
        return result;
    }
    enum Filter {
        ALL("All episodes"), UNWATCHED("Unwatched"), STARTED("In progress"), SAVED("Saved");
        final String label;
        Filter(String label){this.label=label;}
    }
    Filter filter=Filter.ALL;

    List<Integer> visibleEpisodes(Set<String> progress,Set<String> done){
        List<Integer> result=new ArrayList<>();
        for(int n:seasons.get(selected).keySet()){
            String key=id+":"+selected+":"+n;
            boolean started=progress.contains(key);
            if(filter==Filter.ALL || (filter==Filter.SAVED && downloads.containsKey(key))
                || (filter==Filter.STARTED && started)
                || (filter==Filter.UNWATCHED && !started && !done.contains(key)))result.add(n);
        }
        return result;
    }

    JSONArray unsavedEpisodes(List<Integer> numbers){
        JSONArray result=new JSONArray();
        for(int n:numbers){
            if(!downloads.containsKey(id+":"+selected+":"+n))result.put(seasons.get(selected).get(n));
        }
        return result;
    }

    static final class Match {
        final int season,number;
        final String label;
        Match(int season,int number,String name){
            this.season=season;this.number=number;
            label="S"+season+" E"+number+(name.isEmpty()?"":"   ·   "+name);
        }
    }
    List<Match> matches(String text,boolean protect,Set<String> completed){
        String query=text.trim().toLowerCase(Locale.ROOT);
        List<Match> hits=new ArrayList<>();
        if(query.isEmpty())return hits;
        java.util.regex.Matcher code=java.util.regex.Pattern.compile(
            "(?:s([0-9]{1,4})\\s*e|([0-9]{1,4})x|e?)([0-9]{1,4})").matcher(query);
        int season=-1,episode=-1;
        if(code.matches()){
            String part=code.group(1)!=null?code.group(1):code.group(2);
            if(part!=null)season=Integer.parseInt(part);
            episode=Integer.parseInt(code.group(3));
        }
        for(int s:seasons.keySet()){
            if(season>=0&&season!=s)continue;
            for(Map.Entry<Integer,JSONObject> row:seasons.get(s).entrySet()){
                int n=row.getKey();
                boolean hidden=protect&&!completed.contains(id+":"+s+":"+n);
                String name=hidden?"":Api.episodeName(row.getValue());
                if(episode>=0?n==episode:name.toLowerCase(Locale.ROOT).contains(query))
                    hits.add(new Match(s,n,name));
            }
        }
        return hits;
    }
    void episodeSearch(String previous){
        h.screen(title,"Find an episode across all seasons, including specials.");
        EditText field=h.input("Episode title, S02E03, 2x03 or E3",false);
        field.setText(previous);field.setSelection(previous.length());
        Runnable search=()->{
            String text=field.getText().toString().trim();
            if(text.isEmpty()){h.status.setText("Enter a title or episode number.");return;}
            boolean protect=hideSpoilers();
            Set<String> completed=Collections.emptySet();
            if(protect)try{completed=byKey(history(Library.DONE)).keySet();}
            catch(Exception unavailable){/* Leave all names hidden. */}
            List<Match> hits=matches(text,protect,completed);
            if(hits.isEmpty()){
                h.status.setText(protect?"No match. Try S02E03 for hidden episodes.":"No match. Try part of the title or S02E03.");
                return;
            }
            if(hits.size()==1){jump(hits.get(0),text);return;}
            String[] labels=new String[hits.size()];
            for(int i=0;i<labels.length;i++)labels[i]=hits.get(i).label;
            new AlertDialog.Builder(h).setTitle(hits.size()+" matches").setItems(labels,
                (dialog,index)->jump(hits.get(index),text)).show();
        };
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        field.setOnEditorActionListener((v,action,event)->{
            if(action!=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH)return false;
            search.run();return true;
        });
        h.button(h.content,"Search all seasons",search);
        if(hideSpoilers())h.content.addView(h.text("Unwatched titles are hidden. Search by number instead.",14,MUTED));
        field.requestFocus();
    }
    private void jump(Match hit,String text){
        h.go(()->episodeSearch(text),()->{selected=hit.season;filter=Filter.ALL;episodes(hit.number);});
    }
    void episodes(int focus){
        TreeMap<Integer,JSONObject> rows=seasons.get(selected);
        Map<String,JSONObject> progress=new HashMap<>(),done=new HashMap<>();
        try{
            progress=byKey(history(Library.WATCH));
            done=byKey(history(Library.DONE));
        }catch(Exception e){h.problem(e);}
        Set<String> completed=done.keySet();
        boolean protect=hideSpoilers();
        List<Integer> numbers=visibleEpisodes(progress.keySet(),done.keySet());
        int start=Math.max(0,numbers.indexOf(focus))/PAGE*PAGE;
        int end=Math.min(start+PAGE,numbers.size());
        String range=numbers.isEmpty()?"0 episodes":(start+1)+"–"+end+" of "+numbers.size();
        h.screen(title,seasonName(selected)+"   /   "+range);
        Filter[] filters=Filter.values();
        h.button(h.content,"Filter   ·   "+filter.label+"   ▼",()->{
            String[] labels=new String[filters.length];
            for(int i=0;i<labels.length;i++)labels[i]=filters[i].label;
            new AlertDialog.Builder(h).setTitle("Filter episodes").setSingleChoiceItems(labels,filter.ordinal(),
                (d,i)->{d.dismiss();filter=filters[i];episodes(-1);}).show();
        });
        if(filter==Filter.UNWATCHED || filter==Filter.STARTED){
            JSONArray batch=unsavedEpisodes(numbers);
            if(batch.length()>0){
                String scope=filter==Filter.UNWATCHED?"unwatched":"in-progress";
                h.button(h.content,"↓   Download "+scope+" episodes ("+batch.length()+")",
                    ()->h.seasonDownload(id,title,batch,selected,scope));
            }
        }
        LinearLayout tools=h.line(true);h.content.addView(tools);
        h.button(tools,"▼   "+seasonName(selected),()->{
            List<Integer> keys=new ArrayList<>(seasons.keySet());
            String[] labels=new String[keys.size()];
            for(int i=0;i<keys.size();i++)labels[i]=seasonName(keys.get(i))+"   ·   "+seasons.get(keys.get(i)).size()+" episodes";
            new AlertDialog.Builder(h).setTitle("Choose season").setSingleChoiceItems(labels,keys.indexOf(selected),
                (d,i)->{d.dismiss();selected=keys.get(i);episodes(-1);}).show();
        }).requestFocus();
        h.button(tools,"↓   Download season",()->h.seasonDownload(id,title,meta.optJSONArray("videos"),selected,null));
        if(numbers.isEmpty()){
            h.status.setText("No episodes match this filter in "+seasonName(selected)+".");
            h.button(h.content,"Show all episodes",()->{filter=Filter.ALL;episodes(-1);}).requestFocus();
            return;
        }
        if(numbers.size()>PAGE)h.button(tools,"Jump to",()->{
            String[] labels=new String[numbers.size()];
            for(int i=0;i<numbers.size();i++){
                int n=numbers.get(i);
                labels[i]="E"+n+(protect&&!completed.contains(id+":"+selected+":"+n)?"":"   "+Api.episodeName(rows.get(n)));
            }
            new AlertDialog.Builder(h).setTitle(seasonName(selected)).setSingleChoiceItems(labels,
                Math.max(0,numbers.indexOf(focus)),(d,i)->{d.dismiss();episodes(numbers.get(i));}).show();
        });
        if(start>0)h.button(tools,"← Previous",()->episodes(numbers.get(start-1)));
        if(end<numbers.size())h.button(tools,"Next →",()->episodes(numbers.get(end)));
        for(int i=start;i<end;i++){
            int n=numbers.get(i);
            String key=id+":"+selected+":"+n;
            JSONObject e=rows.get(n),resume=progress.get(key);
            boolean hidden=protect&&!completed.contains(key);
            String name=hidden?"":Api.episodeName(e);
            String label=(downloads.containsKey(key)?"↓ Saved   ·   ":"")+"S"+selected+" E"+n;
            String date=value(e,"released");
            if(date.length()>=10)label+="   ·   "+date.substring(0,10);
            if(resume!=null)label+="   ·   Resume "+Library.clock(resume.optLong("position"));
            else if(done.containsKey(key))label+="   ·   ✓ Watched";
            String episodeTitle=title+" · S"+selected+" E"+n+"  "+name;
            LinearLayout card=h.line(true);
            card.setTag(key);card.setFocusableInTouchMode(true);card.setClickable(true);
            card.setClipToOutline(true);card.setBackground(h.bg(PANEL));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,h.dp(110));
            lp.setMargins(h.dp(4),h.dp(5),h.dp(4),h.dp(5));h.content.addView(card,lp);
            FrameLayout still=new FrameLayout(h);
            still.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff344458,BG}));
            card.addView(still,new LinearLayout.LayoutParams(h.dp(184),-1));
            TextView number=h.text("E"+n,24,GOLD);number.setGravity(Gravity.CENTER);still.addView(number);
            ImageView image=new ImageView(h);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if(!hidden){still.addView(image);h.posters.fetch(image,value(e,"thumbnail"));}
            if(resume!=null&&resume.optLong("duration")>0){
                ProgressBar bar=new ProgressBar(h,null,android.R.attr.progressBarStyleHorizontal);
                bar.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));
                bar.setProgress((int)(100.0*resume.optLong("position")/resume.optLong("duration")));
                still.addView(bar,new FrameLayout.LayoutParams(-1,h.dp(10),Gravity.BOTTOM));
            }
            LinearLayout copy=h.line(false);copy.setGravity(Gravity.CENTER_VERTICAL);
            copy.setPadding(h.dp(10),0,h.dp(12),0);card.addView(copy,new LinearLayout.LayoutParams(0,-1,1));
            TextView info=h.text(label,12,GOLD);info.setSingleLine();copy.addView(info);
            TextView heading=h.text(name.isEmpty()?"Episode "+n:name,17,WHITE);
            heading.setTypeface(Typeface.DEFAULT_BOLD);heading.setSingleLine();heading.setEllipsize(TextUtils.TruncateAt.END);copy.addView(heading);
            String summary=hidden?"Hold Select to reveal episode details":synopsis(e);
            if(hidden)card.setOnLongClickListener(v->{
                String actual=Api.episodeName(e);
                String plot=synopsis(e);
                new AlertDialog.Builder(h).setTitle(actual.isEmpty()?"Episode "+n:actual)
                    .setMessage(plot.isEmpty()?"No synopsis available.":plot)
                    .setPositiveButton("Close",null).show();
                return true;
            });
            if(!summary.isEmpty()){
                TextView plot=h.text(summary,13,MUTED);plot.setMaxLines(2);plot.setEllipsize(TextUtils.TruncateAt.END);copy.addView(plot);
            }
            card.setOnFocusChangeListener((v,on)->{
                GradientDrawable ring=h.bg(0);if(on)ring.setStroke(h.dp(3),GOLD);
                card.setForeground(ring);card.setBackground(h.bg(on?0xff30394a:PANEL));
            });
            card.setOnClickListener(v->{
                Runnable sources=()->h.go(()->episodes(n),()->h.sources(key,episodeTitle));
                if(!downloads.containsKey(key)){sources.run();return;}
                new AlertDialog.Builder(h).setTitle(episodeTitle)
                    .setItems(new String[]{"Play saved copy","View sources & downloads"},(d,choice)->{
                        if(choice==0)local(key);else sources.run();
                    }).show();
            });
            if(n==focus)card.requestFocus();
        }
        if(end<numbers.size())h.button(h.content,"Next episodes   →",()->episodes(numbers.get(end)));
    }
}
