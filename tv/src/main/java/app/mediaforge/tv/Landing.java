package app.mediaforge.tv;

import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import static app.mediaforge.tv.Home.*;

/** Fixed feature area above vertically scrolling, remote-navigable shelves. */
final class Landing {
    private final Home h;
    private final ArrayList<ArrayList<View>> rows=new ArrayList<>();
    private final HashMap<String,JSONObject> known=new HashMap<>();
    private LinearLayout shelves;
    private ScrollView scroller;
    private ImageView art;
    private TextView eyebrow,title,meta,plot,play,info,save;
    private Trailer preview;
    private final Map<ImageView,Entry> personalImages=new HashMap<>();
    private int generation;
    private View current;
    private int preferredColumn;
    private boolean movingVertically;
    private String source;
    private List<JSONObject> catalogues;
    private int nextIndex;
    private static final String OFFLINE="offline";
    private JSONArray offlineItems=new JSONArray();
    private final Map<String,Integer> personalIndex=new HashMap<>();
    private static final String SAVED="saved";
    private final List<Shelf> loaded=new ArrayList<>();
    private static final class Shelf {
        final String heading,type;
        final JSONArray items;
        Shelf(String heading,String type,JSONArray items){
            this.heading=heading;this.type=type;this.items=items;
        }
    }
    private int personalRow(String type){Integer index=personalIndex.get(type);return index==null?-1:index;}
    boolean focusTile(){return current!=null&&current.requestFocus();}
    // Keep only catalogue data across navigation. Re-read progress after playback.
    void restore(){
        if(catalogues==null&&(loaded.isEmpty()||OFFLINE.equals(loaded.get(0).type))){h.landing();return;}
        Landing next=new Landing(h);
        next.source=source;next.catalogues=catalogues;next.nextIndex=nextIndex;
        next.offlineItems=offlineItems;next.begin();
        for(Shelf shelf:loaded)next.row(shelf.heading,shelf.type,shelf.items,false);
        int firstCatalogue=next.rows.size()-loaded.size();
        if(catalogues!=null)next.load(catalogues,nextIndex);
        if(active!=null){
            int index=active.resume||active.savedTitle||active.offline||active.shelf.type.startsWith(HomePicks.PREFIX)
                ?next.personalRow(active.shelf.type):loaded.indexOf(active.shelf)+firstCatalogue;
            if(index>=0&&index<next.rows.size()){
                for(View tile:next.rows.get(index)){
                    if(active.id.equals(tile.getTag())){tile.requestFocus();break;}
                }
            }
        }
    }
    private final class Entry {
        final String id,type,name;
        final JSONObject data;
        final boolean resume,savedTitle,offline,recent;
        Shelf shelf;
        Entry(JSONObject m,String kind,boolean watching){
            data=m;recent=NewEpisodes.ROW.equals(kind);offline=OFFLINE.equals(kind);resume=watching;savedTitle=recent||kind.startsWith("collection:")||SAVED.equals(kind)||Library.FAV.equals(kind);
            id=(watching||savedTitle)?m.optString("key"):m.optString("imdb_id",m.optString("id"));
            type=savedTitle?m.optString("type","movie"):kind.startsWith(HomePicks.PREFIX)?kind.substring(HomePicks.PREFIX.length()):kind;name=m.optString((watching||savedTitle)?"title":"name",id);
        }
        JSONObject details(){JSONObject item=(resume||savedTitle)?known.get(id.split(":")[0]):null;return item==null?data:item;}
    }
    private Entry active;
    Landing(Home home){h=home;}
    private TextView label(String text,int size,int color,int lines){
        TextView v=h.text(text,size,color);v.setMaxLines(lines);
        v.setEllipsize(TextUtils.TruncateAt.END);v.setIncludeFontPadding(false);
        v.setPadding(0,0,0,h.dp(5));return v;
    }
    void begin(){
        h.screen("Home","Loading your collections…");generation=h.revision;
        draw();
        try{
            HomeRows layout=new HomeRows(h,HomeRows.PERSONAL,HomeRows.LOCAL);
            for(String id:layout.order){
                if(layout.hidden.contains(id))continue;
                if("offline".equals(id)){offlineRow(offlineItems);continue;}
                if(NewEpisodes.ROW.equals(id)){
                    try{row("New Episodes   ·   Last 14 days",id,NewEpisodes.rows(h),false);}
                    catch(Exception error){h.status.setText("Refresh dates in Episode calendar.");}
                    continue;
                }
                boolean watch=Library.WATCH.equals(id);
                String kind=watch?"":Library.LIST.equals(id)?SAVED:id;
                row(HomeRows.LABELS.get(HomeRows.LOCAL.indexOf(id)),kind,Library.rows(h,id),watch);
            }
            new Watchlists(h).home(this);
        }
        catch(Exception e){h.problem(e);}
    }
    void start(){
        h.screen("Home","Loading your collections…");
        h.work(()->Transfers.offlineShelf(h),items->{
            offlineItems=items;begin();
            loadManifest();
        });
    }
    void offlineRow(JSONArray items){
        row("Available offline",OFFLINE,items,false);
    }
    private void loadManifest(){
        h.work(()->{
            String custom=Vault.read(h,"catalog");
            if(custom==null&&h.builtin==null)h.builtin=Addons.defaults();
            source=custom==null?h.builtin:custom;
            return Api.get(source+"manifest.json").getJSONArray("catalogs");
        },list->{
            catalogues=HomeRows.featured(h,list);
            load(catalogues,0);
        });
    }
    private void load(List<JSONObject> chosen,int index){
        nextIndex=index;
        if(index>=chosen.size()){
            picks();
            if(active==null){
                h.status.setText("No featured titles. Choose Movies, Series or Search.");
                h.button(h.content,"Setup guide",()->h.go(h::landing,h::setupGuide));
                h.button(h.content,"Customise Home",h::settings).requestFocus();
            }
            return;
        }
        JSONObject r=chosen.get(index);
        String type=r.optString("type"),name=r.optString("name","Popular");
        h.pool.execute(()->{
            if(generation!=h.revision)return;
            JSONArray list=new JSONArray();
            try{list=Api.get(source+"catalog/"+type+"/"+Uri.encode(r.getString("id"))+".json").getJSONArray("metas");}
            catch(Exception ignored){}
            JSONArray result=list;
            h.ui.post(()->{
                if(generation!=h.revision)return;
                row(name+"   ·   "+(type.equals("movie")?"Movies":"Series"),type,result,false);
                load(chosen,index+1);
            });
        });
    }
    private void picks(){
        try{
            Set<String> genres=HomePicks.genres(h);
            if(genres.isEmpty())return;
            Set<String> excluded=ForYou.excluded(h,"");
            for(String type:new String[]{"movie","series"}){
                JSONArray items=new JSONArray();
                for(Shelf shelf:loaded)if(type.equals(shelf.type))
                    for(int i=0;i<Math.min(100,shelf.items.length());i++)items.put(shelf.items.opt(i));
                row("For You   ·   "+(type.equals("movie")?"Movies":"Series"),
                    HomePicks.PREFIX+type,HomePicks.rank(items,genres,excluded),false);
            }
        }catch(Exception e){h.status.setText("Could not load For You rows.");}
    }
    void draw(){
        FrameLayout frame=new FrameLayout(h);
        int height=h.getResources().getConfiguration().screenHeightDp;
        int hero=Math.max(210,Math.min(380,(int)(height*.48f)));
        h.stage.addView(frame,new LinearLayout.LayoutParams(-1,h.dp(hero)));
        frame.setBackgroundColor(Color.BLACK);
        FrameLayout media=new FrameLayout(h);frame.addView(media);
        art=new ImageView(h);art.setScaleType(ImageView.ScaleType.CENTER_CROP);media.addView(art);
        View side=new View(h);side.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{h.surface(),0xf0090d15,0xb5090d15,0x42090d15,0x08090d15}));frame.addView(side);
        View fade=new View(h);fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
            new int[]{h.surface(),0x72090d15,0x14090d15,0,0}));frame.addView(fade);
        View black=new View(h);black.setBackgroundColor(Color.BLACK);black.setAlpha(0f);frame.addView(black);
        LinearLayout column=h.line(false);column.setGravity(Gravity.CENTER_VERTICAL);
        column.setPadding(h.dp(23),0,0,0);
        int wide=h.dp((int)(h.getResources().getConfiguration().screenWidthDp*.51f));
        frame.addView(column,new FrameLayout.LayoutParams(wide,-1));
        eyebrow=label("",11,GOLD,1);eyebrow.setLetterSpacing(.13f);
        eyebrow.setTypeface(Typeface.DEFAULT_BOLD);column.addView(eyebrow);
        title=label("",31,WHITE,2);title.setTypeface(Typeface.create("sans-serif-black",0));column.addView(title);
        meta=label("",13,GOLD,1);column.addView(meta);
        plot=label("",14,0xffe0e5ee,2);plot.setPadding(0,h.dp(3),0,h.dp(7));column.addView(plot);
        LinearLayout actions=h.line(true);actions.setTranslationX(-h.dp(4));column.addView(actions);
        play=h.button(actions,"▶  Play",this::launch);
        info=h.button(actions,"More info",()->{if(active.resume)removeProgress();else details();});
        save=h.button(actions,"+",this::toggle);
        preview=new Trailer(h,frame,fit->{
            black.animate().alpha(fit==null?0f:1f).setDuration(280).start();
            column.getLayoutParams().width=fit==null?wide:fit.details;
            column.requestLayout();
        });
        preview.background(media);
        for(TextView action:new TextView[]{play,info,save}){
            action.setSingleLine();action.setPadding(h.dp(10),0,h.dp(10),0);action.setMinHeight(h.dp(36));
            View.OnFocusChangeListener before=action.getOnFocusChangeListener();
            action.setOnFocusChangeListener((v,f)->{
                before.onFocusChange(v,f);
                if(f&&active!=null)preview.schedule(active.details(),v);else preview.stop();
            });
            action.setOnKeyListener((v,key,e)->{
                if(e.getAction()!=0)return false;
                if(action==play&&key==KeyEvent.KEYCODE_DPAD_LEFT){h.sidebar.focusActive();return true;}
                return key==KeyEvent.KEYCODE_DPAD_DOWN&&current!=null&&current.requestFocus();
            });
        }
        shelves=h.line(false);scroller=new ScrollView(h);scroller.setFocusable(false);
        scroller.addView(shelves);scroller.setVerticalScrollBarEnabled(false);
        h.stage.addView(scroller,new LinearLayout.LayoutParams(-1,0,1));
    }
    private void launch(){
        Entry a=active;
        if(a.recent){
            h.go(this::restore,()->h.sources(a.data.optString("episodeId"),a.name+"   ·   "+a.data.optString("badge")));
            return;
        }
        if(a.id.startsWith("offline-")){
            String jobId=a.id.substring(8);
            try{
                JSONObject job=Transfers.load(h,jobId);
                if(!jobId.equals(job.getString("job"))||!Transfers.complete(Transfers.file(h,job,true),job.optLong("size")))
                    throw new java.io.IOException();
                h.launchPlayer(new Intent(h,Player.class).putExtra("job",jobId));
            }catch(Exception unavailable){
                Toast.makeText(h,"File unavailable. Check Downloads or reconnect storage.",Toast.LENGTH_LONG).show();
                h.landing();
            }
        }
        else if(a.type.equals("series")&&!a.resume)open();
        else h.go(this::restore,()->h.quick(a.id,a.name));
    }
    private void open(){
        Entry a=active;
        h.go(this::restore,()->h.openTitle(a.id,a.type,a.name));
    }
    private void details(){
        Entry a=active;
        h.go(this::restore,()->new TitlePage(h,a.id,a.type,a.name).show(a.details()));
    }
    private void removeProgress(){
        Entry item=active;
        new android.app.AlertDialog.Builder(h).setTitle("Remove from Continue Watching?")
            .setMessage("This clears the saved position for "+item.name+". Downloaded files are kept.")
            .setNegativeButton("Cancel",null).setPositiveButton("Remove",(dialog,which)->{
                if(h.visibleLanding!=this)return;
                try{Library.update(h,Library.WATCH,item.id,null);restore();}
                catch(Exception e){Toast.makeText(h,"Could not remove title",Toast.LENGTH_SHORT).show();}
            }).show();
    }
    private void toggle(){
        try{
            boolean add=Library.find(h,Library.LIST,active.id)==null;
            Library.update(h,Library.LIST,active.id,add?new JSONObject().put("type",active.type).put("title",active.name):null);
            Toast.makeText(h,add?"Added to My List":"Removed from My List",Toast.LENGTH_SHORT).show();
            restore();
        }catch(Exception e){Toast.makeText(h,"Unable to update My List",Toast.LENGTH_SHORT).show();}
    }
    private void saved(boolean added){
        save.setText(added?"✓":"+");save.setContentDescription(added?"Remove from My List":"Add to My List");
    }
    private void show(Entry a,View tile){
        current=tile;active=a;
        String kind=a.offline?"OFFLINE":a.resume?"CONTINUE WATCHING":"series".equals(a.type)?"SERIES":"MOVIE";
        eyebrow.setText(kind+"    /    MENU  ·  "+(h.getSharedPreferences("secure",0).contains("account")?"QUICK ACTIONS":"SETUP & SHORTCUTS"));
        JSONObject data=a.details();
        title.setText(a.name);title.setTextSize(a.name.length()>25?23:31);
        ArrayList<String> bits=new ArrayList<>();
        if(data.optDouble("imdbRating",0)>0)bits.add("★ "+data.optString("imdbRating"));
        if(a.offline)bits.add("Offline   ·   "+android.text.format.Formatter.formatFileSize(h,a.data.optLong("size")));
        if(a.recent)bits.add(a.data.optString("badge")+"   ·   "+a.data.optString("day"));
        if(a.resume)bits.add("Resume "+Library.clock(a.data.optLong("position")));
        for(String key:new String[]{"year","runtime"})if(!data.optString(key).isEmpty())bits.add(data.optString(key));
        JSONArray genres=data.optJSONArray("genres");if(genres!=null&&genres.length()>0)bits.add(genres.optString(0));
        meta.setText(TextUtils.join("   ·   ",bits));
        String desc=data.optString("description","");
        plot.setText(desc.equalsIgnoreCase("Plot unknown.")?"":desc);
        play.setText(a.recent?"View sources":a.offline?"▶  Play offline":a.resume?"▶  Resume":a.type.equals("series")?"Episodes":"▶  Play");
        info.setVisibility(a.offline?View.GONE:View.VISIBLE);
        info.setText(a.resume?"Remove":"More info");save.setVisibility(a.resume||a.offline?View.GONE:View.VISIBLE);
        try{if(!a.resume&&!a.offline)saved(Library.find(h,Library.LIST,a.id)!=null);}catch(Exception ignored){}
        h.posters.backdrop(art,data.optString("background",data.optString("poster")));
    }
    void row(String heading,String type,JSONArray entries,boolean resume){
        Shelf shelf=new Shelf(heading,type,entries);
        LinearLayout section=h.line(false);section.setPadding(h.dp(18),h.dp(2),0,0);
        TextView caption=label(heading,17,WHITE,1);caption.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout header=h.line(true);
        header.setPadding(h.dp(5),0,h.dp(22),0);
        header.addView(caption,new LinearLayout.LayoutParams(0,-2,1));
        TextView counter=label("",12,MUTED,1);
        counter.setPadding(h.dp(10),0,0,h.dp(5));
        header.addView(counter);section.addView(header);
        HorizontalScrollView rail=new HorizontalScrollView(h);rail.setFocusable(false);rail.setHorizontalScrollBarEnabled(false);
        LinearLayout strip=h.line(true);rail.addView(strip);section.addView(rail);
        ArrayList<View> cards=new ArrayList<>();int y=rows.size();
        for(int i=0;i<entries.length()&&cards.size()<(resume?20:16);i++){
            JSONObject m=entries.optJSONObject(i);if(m==null)continue;
            Entry a=new Entry(m,type,resume);a.shelf=shelf;
            if(!resume&&!a.offline&&!a.id.matches("tt[0-9]{7,12}"))continue;
            if(!resume&&!a.offline&&!a.savedTitle)known.put(a.id,m);
            int x=cards.size();
            FrameLayout card=new FrameLayout(h);card.setFocusableInTouchMode(true);card.setClickable(true);
            card.setTag(a.id);card.setContentDescription(a.name);card.setClipToOutline(true);card.setBackground(h.posterBg(PANEL));
            LinearLayout.LayoutParams lp=h.posterLayout(Integer.MAX_VALUE,4,10);
            if(resume||a.offline){lp.width=h.dp(168);lp.height=h.dp(95);}
            strip.addView(card,lp);cards.add(card);
            ImageView image=new ImageView(h);image.setScaleType(ImageView.ScaleType.CENTER_CROP);card.addView(image);
            TextView name=label(a.name,resume||a.savedTitle||a.offline?12:h.posterTitleSize(),WHITE,2);name.setPadding(h.dp(8),h.dp(8),h.dp(8),h.dp(10));
            name.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xff090d15,0x00000000}));
            card.addView(name,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
            boolean pinned=h.posterTitles()&&!resume&&!a.savedTitle&&!a.offline;
            if(resume||a.savedTitle)personalImages.put(image,a);
            if(resume){
                ProgressBar bar=new ProgressBar(h,null,android.R.attr.progressBarStyleHorizontal);
                bar.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));
                long duration=m.optLong("duration");if(duration>0)bar.setProgress((int)(100.0*m.optLong("position")/duration));
                card.addView(bar,new FrameLayout.LayoutParams(-1,h.dp(10),Gravity.BOTTOM));
            }else if(a.savedTitle||a.offline){
                image.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{a.type.equals("series")?0xff34525d:0xff564332,PANEL}));
                if(type.startsWith("collection:"))h.posters.fetch(image,m.optString("poster"));
                TextView badge=label(a.recent?a.data.optString("badge"):a.offline?"↓  OFFLINE":a.type.equals("series")?"SERIES":"MOVIE",10,GOLD,1);
                badge.setPadding(h.dp(8),h.dp(9),0,0);
                card.addView(badge,new FrameLayout.LayoutParams(-1,-2));
            }else{
                if(pinned){
                    card.removeView(name);
                    h.addPosterTitle(card,a.name);
                }else{card.removeView(image);card.addView(image);}
                h.posters.fetch(image,m.optString("poster"));
            }
            if(!resume&&!a.offline)card.setOnLongClickListener(v->{
                if(current!=v)return false;
                toggle();return true;
            });
            card.setOnClickListener(v->{if(resume||a.offline||a.recent)launch();else details();});
            card.setOnFocusChangeListener((v,f)->{
                GradientDrawable ring=h.posterBg(Color.TRANSPARENT);if(f)h.focusRing(ring);
                card.setForeground(ring);
                h.movePoster(card,f,false);
                if(!pinned){
                    if(f&&!resume)name.bringToFront();else if(!a.savedTitle&&!a.offline&&!resume)image.bringToFront();
                }
                caption.setTextColor(f?h.posterFocus():WHITE);
                counter.setTextColor(f?WHITE:MUTED);
                counter.setText(f?(x+1)+"  /  "+cards.size():String.valueOf(cards.size()));
                if(!f){preview.stop();return;}
                if(!movingVertically)preferredColumn=x;
                show(a,v);preview.schedule(a.details(),v);
                scroller.post(()->scroller.scrollTo(0,section.getTop()));
            });
            card.setOnKeyListener((v,k,event)->{
                if(event.getAction()!=0)return false;
                if(k==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE||k==KeyEvent.KEYCODE_MEDIA_PLAY){launch();return true;}
                if(k==KeyEvent.KEYCODE_DPAD_LEFT&&x==0){h.sidebar.focusActive();return true;}
                if(k==KeyEvent.KEYCODE_DPAD_UP&&y==0)return play.requestFocus();
                int target=y+(k==KeyEvent.KEYCODE_DPAD_DOWN?1:k==KeyEvent.KEYCODE_DPAD_UP?-1:0);
                if(target==y||target<0||target>=rows.size())return false;
                ArrayList<View> next=rows.get(target);
                // Crossing a shorter shelf should not reset the horizontal position.
                movingVertically=true;
                try{return next.get(Math.min(preferredColumn,next.size()-1)).requestFocus();}
                finally{movingVertically=false;}
            });
            if(active==null)show(a,card);
        }
        if(cards.isEmpty())return;
        counter.setText(String.valueOf(cards.size()));
        if(resume||NewEpisodes.ROW.equals(type)||type.startsWith(HomePicks.PREFIX)||type.startsWith("collection:")||SAVED.equals(type)||Library.FAV.equals(type)||OFFLINE.equals(type))personalIndex.put(type,y);
        else loaded.add(shelf);
        rows.add(cards);shelves.addView(section);
        if(y==0){
            h.visibleLanding=this;h.trailer=preview;h.scroll.setVisibility(View.GONE);h.stage.setVisibility(View.VISIBLE);
            cards.get(0).requestFocus();
        }
        if(!resume)refreshArt();
    }
    private void refreshArt(){
        for(ImageView image:personalImages.keySet()){
            Entry entry=personalImages.get(image);
            JSONObject data=known.get(entry.id.split(":")[0]);
            if(data!=null)h.posters.fetch(image,data.optString(
                entry.resume?"background":"poster",data.optString("poster")));
        }
        if((active.resume||active.savedTitle)&&active.details()!=active.data)show(active,current);
    }
}
