package app.mediaforge.tv;

import android.app.*;
import android.net.Uri;
import android.os.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.content.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public final class Home extends Activity {
    static final int BG=0xff090d15,PANEL=0xff192333,GOLD=0xffffcd79,WHITE=0xfffafafa,MUTED=0xffb3bbcc;
    final ExecutorService pool=Executors.newFixedThreadPool(5);
    final Handler ui=new Handler(Looper.getMainLooper());
    final ArrayDeque<Runnable> history=new ArrayDeque<>();
    LinearLayout content,stage;
    FrameLayout canvas;
    boolean amoled(){return getSharedPreferences("prefs",0).getBoolean("amoled",false);}
    int surface(){return amoled()?Color.BLACK:BG;}
    void applyAppearance(){
        if(amoled()){
            canvas.setBackgroundColor(Color.BLACK);
            sidebar.setBackgroundColor(Color.BLACK);
        }else{
            canvas.setBackground(new GradientDrawable(GradientDrawable.Orientation.TR_BL,new int[]{0xff243145,0xff101925,BG}));
            sidebar.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xff202837,0xff101723,BG}));
        }
    }
    LinearLayout.LayoutParams posterLayout(int maxHeight,int top,int bottom){
        int height=Math.min(maxHeight,posterSize(148));
        int width=height==posterSize(148)?posterSize(99):Math.round(height*2f/3);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(width),dp(height));
        lp.setMargins(posterGap(5),dp(top),posterGap(5),dp(bottom));
        return lp;
    }
    int posterSize(int normal){
        String size=getSharedPreferences("prefs",0).getString("posterSize","Standard");
        return Math.round(normal*("Small".equals(size)?.82f:"Large".equals(size)?1.16f:1f));
    }
    int posterGap(int normal){
        String gap=getSharedPreferences("prefs",0).getString("posterGap","Standard");
        return dp(normal+("Compact".equals(gap)?-2:"Wide".equals(gap)?4:0));
    }
    void movePoster(View card,boolean focused,boolean zoom){
        if(getSharedPreferences("prefs",0).getBoolean("stillPosters",false)){
            card.animate().cancel();
            card.setTranslationY(0);
            card.setScaleX(1f);
            card.setScaleY(1f);
            return;
        }
        if(zoom){
            float scale=focused?1.05f:1f;
            card.animate().scaleX(scale).scaleY(scale).setDuration(140).start();
        }else card.animate().translationY(focused?-dp(3):0).setDuration(130).start();
    }
    int posterTitleSize(){
        switch(getSharedPreferences("prefs",0).getString("posterTitleSize","Standard")){
            case "Large":return 14;
            case "Extra large":return 16;
            default:return 12;
        }
    }
    boolean posterTitles(){
        return getSharedPreferences("prefs",0).getBoolean("posterTitles",false);
    }
    void addPosterTitle(FrameLayout card,String title){
        TextView label=text(title,posterTitleSize(),WHITE);
        label.setMaxLines(2);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setPadding(dp(8),dp(18),dp(8),dp(10));
        label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        label.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
            new int[]{0xfa000000,0xcb000000,0x00000000}));
        card.addView(label,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
    }
    int posterFocus(){
        switch(getSharedPreferences("prefs",0).getString("posterFocus","Gold")){
            case "Ice blue":return 0xff83d5ff;
            case "Mint":return 0xff70f5c4;
            case "Lavender":return 0xffd1b5ff;
            case "White":return Color.WHITE;
            default:return GOLD;
        }
    }
    int posterStroke(){
        String width=getSharedPreferences("prefs",0).getString("posterStroke","Standard");
        return dp("Bold".equals(width)?5:"Thin".equals(width)?2:3);
    }
    void focusRing(GradientDrawable shape){shape.setStroke(posterStroke(),posterFocus());}
    GradientDrawable posterBg(int color){
        String edge=getSharedPreferences("prefs",0).getString("posterEdge","Rounded");
        GradientDrawable shape=bg(color);
        shape.setCornerRadius(dp("Square".equals(edge)?0:"Soft".equals(edge)?18:9));
        return shape;
    }
    Sidebar sidebar;
    final Profiles profiles=new Profiles(this);
    private boolean playing;
    android.app.Dialog liveDialog;
    @Override protected void onStop(){
        if(liveDialog!=null)liveDialog.dismiss();
        if(!playing&&!isFinishing()&&Profiles.unlocked){
            try{if(Profiles.current(this).has("pin"))profiles.choose();}
            catch(Exception e){profiles.choose();}
        }
        super.onStop();
    }
    Trailer trailer;
    AlertDialog pairingDialog;
    final LinkedTV linkedTV=new LinkedTV(this);
    private void cancelPairing(){
        if(pairingDialog!=null&&pairingDialog.isShowing())pairingDialog.cancel();
        pairingDialog=null;
    }
    @Override protected void onPause(){
        stopGuidePreview();
        linkedTV.stop();
        cancelPairing();
        if(trailer!=null)trailer.stop();
        super.onPause();
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(!focused&&trailer!=null)trailer.stop();
    }
    int returnIndex=-1;
    TextView status;
    ScrollView scroll;
    volatile int revision;
    volatile String builtin;
    final Posters posters=new Posters();
    interface Work<T>{T get() throws Exception;}
    interface Result<T>{void show(T data)throws Exception;}
    int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    LinearLayout line(boolean horizontal){
        LinearLayout l=new LinearLayout(this);l.setOrientation(horizontal?0:1);
        l.setGravity(horizontal?Gravity.CENTER_VERTICAL:Gravity.START);return l;
    }
    TextView text(String value,int size,int color){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        t.setPadding(dp(6),dp(4),dp(6),dp(4));return t;
    }
    GradientDrawable bg(int color){GradientDrawable d=new GradientDrawable();d.setCornerRadius(dp(9));d.setColor(color);return d;}
    GradientDrawable highlight(){
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xffffe5ad,GOLD,0xfff5b85c});
        d.setCornerRadius(dp(9));return d;
    }
    void selectable(TextView v,Runnable action){
        v.setFocusableInTouchMode(true);v.setFocusable(true);v.setClickable(true);v.setOnClickListener(x->action.run());
        v.setBackground(bg(PANEL));v.setTextColor(WHITE);
        v.setOnFocusChangeListener((x,f)->{v.setBackground(f?highlight():bg(PANEL));v.setTextColor(f?BG:WHITE);});
    }
    TextView button(LinearLayout parent,String value,Runnable action){
        TextView t=text(value,15,WHITE);selectable(t,action);
        // ScrollView can consume vertical navigation when the next item is
        // outside its viewport. Route adjacent menu rows explicitly.
        if(parent==content)t.setOnKeyListener(verticalKeys(parent));
        t.setTypeface(Typeface.create("sans-serif-medium",0));t.setGravity(Gravity.CENTER_VERTICAL);t.setMinHeight(dp(43));
        t.setPadding(dp(14),dp(8),dp(14),dp(8));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(parent.getOrientation()==0?-2:-1,-2);
        p.setMargins(dp(4),dp(4),dp(4),dp(4));parent.addView(t,p);return t;
    }
    View.OnKeyListener verticalKeys(LinearLayout parent){
        return (view,key,event)->{
            if(event.getAction()!=KeyEvent.ACTION_DOWN||
                (key!=KeyEvent.KEYCODE_DPAD_DOWN&&key!=KeyEvent.KEYCODE_DPAD_UP))return false;
            int step=key==KeyEvent.KEYCODE_DPAD_DOWN?1:-1;
            int index=parent.indexOfChild(view);
            View next=parent.getChildAt(index+=step);
            while((next instanceof TextView&&!next.isFocusable())||next instanceof PosterPreview)next=parent.getChildAt(index+=step);
            if(!(next instanceof TextView)||!next.isFocusable())return false;
            if(!next.requestFocus())return false;
            next.requestRectangleOnScreen(new Rect(0,0,next.getWidth(),next.getHeight()));
            return true;
        };
    }
    Landing visibleLanding;
    LiveTv.Snapshot liveSnapshot;
    GuidePreview guidePreview;
    void stopGuidePreview(){if(guidePreview!=null){guidePreview.stop();guidePreview=null;}}
    void screen(String title,String subtitle){
        stopGuidePreview();
        visibleLanding=null;showingLibrary=false;openSection=-1;
        cancelPairing();
        if(trailer!=null){trailer.stop();trailer=null;}
        revision++;posters.reset();stage.setVisibility(View.GONE);stage.removeAllViews();
        scroll.setVisibility(View.VISIBLE);content.removeAllViews();scroll.scrollTo(0,0);
        TextView h=text(title,28,WHITE);h.setTypeface(Typeface.create("sans-serif-black",0));h.setLetterSpacing(-.025f);content.addView(h);
        status=text(subtitle,14,MUTED);content.addView(status);
    }
    void go(Runnable parent,Runnable next){history.push(parent);next.run();}
    public void onBackPressed(){if(openSection>=0){settings(-1,openSection);return;}if(!history.isEmpty())history.pop().run();else if(Profiles.unlocked&&!sidebar.hasFocus())sidebar.focusActive();else finish();}
    void problem(Exception e){status.setText(e instanceof Api.Failure?e.getMessage():"Could not complete this request. Check connection or add-on settings.");}
    <T> void work(Work<T> job,Result<T> result){
        int version=revision;
        pool.execute(()->{
            try{T data=job.get();ui.post(()->{if(version==revision)try{result.show(data);}catch(Exception e){problem(e);}});}
            catch(Exception e){ui.post(()->{if(version==revision)problem(e);});}
        });
    }
    public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        posters.configure(getSystemService(ActivityManager.class).isLowRamDevice());
        LinearLayout root=line(true);root.setBackgroundColor(BG);
        sidebar=new Sidebar(this);root.addView(sidebar,new LinearLayout.LayoutParams(dp(171),-1));
        canvas=new FrameLayout(this);root.addView(canvas,new LinearLayout.LayoutParams(0,-1,1));
        applyAppearance();
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.setFocusable(false);
        content=line(false);content.setPadding(dp(26),dp(25),dp(30),dp(30));scroll.addView(content);
        canvas.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        stage=line(false);canvas.addView(stage,new FrameLayout.LayoutParams(-1,-1));
        setContentView(root);
        try{
            JSONArray people=Profiles.all(this);
            if(people.length()>1||people.getJSONObject(0).has("pin"))profiles.choose();
            else profiles.enter("owner");
        }catch(Exception e){profiles.choose();}
        if(b==null){
            ImageView intro=new ImageView(this);
            intro.setImageResource(R.drawable.splash);
            intro.setScaleType(ImageView.ScaleType.FIT_CENTER);
            intro.setBackgroundColor(BG);
            intro.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            addContentView(intro,new ViewGroup.LayoutParams(-1,-1));
            intro.animate().scaleX(1.035f).scaleY(1.035f).alpha(0f)
                .setStartDelay(550).setDuration(370).withEndAction(()->{
                    if(intro.getParent() instanceof ViewGroup)((ViewGroup)intro.getParent()).removeView(intro);
                }).start();
        }
    }
    @Override public void onTrimMemory(int level){
        super.onTrimMemory(level);
        posters.trim(level);
    }
    protected void onDestroy(){if(trailer!=null)trailer.stop();revision++;posters.close();pool.shutdownNow();ui.removeCallbacksAndMessages(null);super.onDestroy();}
    void landing(){
        history.clear();returnIndex=-1;sidebar.select(6);
        new Landing(this).start();
    }
    void root(String type){
        history.clear();returnIndex=-1;sidebar.select(type.equals("movie")?0:1);
        catalogs(type,true);
    }
    TextView compactAction(TextView b){
        LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)b.getLayoutParams();
        lp.width=-2;b.setLayoutParams(lp);
        b.setMinHeight(dp(33));b.setTextSize(13);
        b.setPadding(dp(14),dp(5),dp(14),dp(5));
        return b;
    }
    TextView shelfHeading(String name,Runnable open){
        TextView b=button(content,name+"    ›",open);
        b.setTextSize(17);b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setSingleLine(true);b.setEllipsize(TextUtils.TruncateAt.END);
        b.setMinHeight(dp(35));b.setPadding(dp(10),dp(4),dp(8),dp(4));
        b.setOnFocusChangeListener((v,on)->{
            b.setTextColor(on?posterFocus():WHITE);
            b.setBackgroundColor(Color.TRANSPARENT);
            GradientDrawable line=bg(on?posterFocus():0xff435268);
            line.setBounds(0,0,dp(3),dp(17));
            b.setCompoundDrawables(line,null,null,null);
            b.setCompoundDrawablePadding(dp(10));
        });
        b.getOnFocusChangeListener().onFocusChange(b,false);
        return b;
    }
    void catalogs(String type,boolean featured){
        screen(featured?(type.equals("movie")?"Movies":"TV series"):"Collections","Loading catalogue…");
        compactAction(button(content,"Search "+Discover.label(type),()->go(()->catalogs(type,featured),()->search(type))));
        work(()->{
            String custom=Vault.read(this,"catalog");
            if(custom==null&&builtin==null)builtin=Addons.defaults();
            String base=custom==null?builtin:custom;
            return new Object[]{base,Api.get(base+"manifest.json")};
        },data->{
            String base=(String)data[0];JSONObject m=(JSONObject)data[1];JSONArray rows=m.getJSONArray("catalogs");
            status.setText((base.startsWith(Addons.HONEY+"/")?"HoneyForge":m.optString("name","Catalogue"))+"   /   Choose a collection");
            boolean first=true;int previews=0;
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.getJSONObject(i);if(!type.equals(row.optString("type")))continue;
                String name=row.getString("name"),id=row.getString("id");
                if(featured){collection(base,type,name,id,0);return;}
                TextView b=shelfHeading(name,()->go(()->catalogs(type,false),()->collection(base,type,name,id,0)));
                if(previews++<4)previewRow(base,type,id,()->catalogs(type,false));
                if(first){b.requestFocus();first=false;}
            }
            if(first)status.setText("No collections of this type. Try Search.");
        });
    }
    void collection(String base,String type,String name,String id,int skip){
        screen(name,"Loading collection…");
        Runnable restore=()->collection(base,type,name,id,skip);
        Runnable browse=()->{history.clear();go(restore,()->catalogs(type,false));};
        button(content,"Collections",browse);
        work(()->Api.get(base+"catalog/"+type+"/"+android.net.Uri.encode(id)+(skip==0?"":"/skip="+skip)+".json").getJSONArray("metas"),
            list->new Cinema(this,type,name,restore,browse).render(list,()->go(restore,()->collection(base,type,name,id,skip+list.length()))));
    }
    EditText input(String hint,boolean secret){
        EditText e=new EditText(this);e.setSingleLine(true);e.setHint(hint);e.setHintTextColor(MUTED);e.setTextColor(WHITE);
        e.setTextSize(17);e.setSaveEnabled(false);
        if(secret)e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        if(Build.VERSION.SDK_INT>=26)e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        content.addView(e,new LinearLayout.LayoutParams(-1,dp(55)));return e;
    }
    void search(){search("both");}
    void search(String type){
        Discover form=new Discover(this,false);
        form.type=type;
        form.show();
    }
    String clean(String s){return s.replaceAll("(?i)(?:https?|stremio)://\\S+","[link]").replaceAll("[\\p{Cntrl}]"," ");}
    interface ReturnToGrid {void restore(String id);}
    void titles(JSONArray list,String type,ReturnToGrid parent,String selected)throws Exception{
        int count=0;LinearLayout strip=null;
        // Reserve the collapsed rail and page padding. Use the Home shelf density.
        int available=getResources().getDisplayMetrics().widthPixels-dp(66)-content.getPaddingLeft()-content.getPaddingRight();
        int columns=Math.max(2,Math.min(12,Math.round((float)available/(dp(posterSize(99)+8)+2*posterGap(4)))));
        for(int i=0;i<list.length()&&count<150;i++){
            JSONObject m=list.getJSONObject(i);
            String id=m.optString("imdb_id",m.optString("id"));
            if(!id.matches("tt[0-9]{7,12}"))continue;
            String title=m.optString("name",id);
            boolean mixed=type.equals("both");
            String category=mixed?m.optString("type"):type;
            String prefix=mixed?(category.equals("series")?"Series · ":"Movie · "):"";
            if(count%columns==0){strip=line(true);content.addView(strip,new LinearLayout.LayoutParams(-1,-2));}
            LinearLayout card=line(false);
            card.setFocusableInTouchMode(true);card.setFocusable(true);card.setClickable(true);card.setPadding(dp(5),dp(5),dp(5),dp(5));
            card.setClipToOutline(true);card.setBackground(posterBg(PANEL));
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);
            params.setMargins(posterGap(4),dp(5),posterGap(4),dp(5));strip.addView(card,params);
            ImageView art=new ImageView(this){
                @Override protected void onMeasure(int width,int height){
                    int w=MeasureSpec.getSize(width);
                    setMeasuredDimension(w,Math.round(w*1.5f));
                }
            };
            art.setScaleType(ImageView.ScaleType.CENTER_CROP);
            art.setClipToOutline(true);art.setBackground(posterBg(BG));
            card.addView(art,new LinearLayout.LayoutParams(-1,-2));
            posters.fetch(art,m.optString("poster",""));
            int year=Discover.released(m);
            String kind=category.equals("series")?"Series":"Movie";
            TextView info=text(kind+(year>0?"  ·  "+year:""),11,posterFocus());
            info.setTextColor(MUTED);info.setPadding(dp(3),dp(5),dp(3),0);info.setSingleLine(true);
            info.setEllipsize(TextUtils.TruncateAt.END);card.addView(info);
            TextView label=text(title,posterTitleSize(),WHITE);
            label.setTypeface(Typeface.DEFAULT_BOLD);label.setPadding(dp(3),dp(2),dp(3),dp(3));
            label.setLines(2);label.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(label);
            String details=prefix+title+"   "+m.optString("releaseInfo","");
            card.setContentDescription(details);
            card.setOnClickListener(v->go(()->parent.restore(id),()->openTitle(id,category,title)));
            card.setOnFocusChangeListener((v,focus)->{
                GradientDrawable surface=posterBg(focus?0xff293443:PANEL);
                if(focus)focusRing(surface);
                v.setBackground(surface);
                info.setTextColor(focus?posterFocus():MUTED);
                if(focus)status.setText(details);
            });
            if(count++==0||id.equals(selected))card.requestFocus();
        }
        if(strip!=null)while(strip.getChildCount()<columns)strip.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        status.setText(count==0?"No matching titles with IMDb IDs.":count+" titles   /   Select to browse sources");

    }
    private boolean showingLibrary;
    @Override protected void onResume(){
        super.onResume();linkedTV.start();
        if(showingLibrary)library();
    }
    void library(){library(0);}
    private void library(int filter){
        sidebar.select(5);
        screen("Library","Saved privately on this device");
        try{status.setText(Profiles.current(this).getString("name")+"   ·   My List and viewing progress on this TV");}catch(Exception e){problem(e);}
        showingLibrary=true;
        LinearLayout services=line(true);content.addView(services);
        String[] labels={"All shelves","Continue Watching","Favourites","My List","Recently finished"};
        button(services,labels[filter]+"   ▾",()->new AlertDialog.Builder(this).setTitle("Show shelf")
            .setSingleChoiceItems(labels,filter,(d,i)->{d.dismiss();library(i);}).show());
        button(services,"Collections",()->{
            try{Watchlists lists=new Watchlists(this);go(()->library(filter),lists::show);}catch(Exception e){problem(e);}
        });
        button(services,"For You",()->go(()->library(filter),()->new ForYou(this).show()));
        button(services,"Trakt",()->go(()->library(filter),()->new TraktPage(this).show()));
        button(content,"Episode calendar   ·   Next 30 days",()->go(()->library(filter),()->new EpisodeCalendar(this).show()));
        try{
            boolean first=true;
            int index=0;
            for(String shelf:new String[]{Library.WATCH,Library.FAV,Library.LIST,Library.DONE}){
                index++;
                if(filter!=0&&index!=filter)continue;
                boolean watch=shelf.equals(Library.WATCH);
                boolean done=shelf.equals(Library.DONE);
                JSONArray items=Library.rows(this,shelf);
                TextView heading=text(labels[index]+"   ·   "+items.length(),18,GOLD);
                heading.setPadding(dp(6),dp(16),0,dp(6));content.addView(heading);
                if(items.length()==0)content.addView(text(watch?"Play a movie or episode to save your place.":done?"Completed movies and episodes appear here.":"Save titles from a movie or series page.",14,MUTED));
                if((watch||done)&&items.length()>0){
                    String label=watch?"Clear Continue Watching":"Clear finished history";
                    button(content,label,()->new AlertDialog.Builder(this).setTitle(label+"?")
                        .setMessage(watch?"Remove all resume positions for this profile? Downloads are kept.":
                            "Remove finished titles for this profile? Resume positions and downloads are kept.")
                        .setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,which)->{
                            try{Vault.save(this,Profiles.shelf(Profiles.active,shelf),null);library(filter);}
                            catch(Exception e){problem(e);}
                        }).show());
                }
                for(int i=0;i<items.length();i++){
                    JSONObject item=items.getJSONObject(i);
                    String key=item.getString("key"),title=item.getString("title");
                    boolean offline=key.startsWith("offline-");
                    long ms=item.optLong("position"),duration=item.optLong("duration");
                    String prefix=watch?(offline?"Offline  ·  ":"")+"▶  "+Library.clock(ms)+"   ":"";
                    LinearLayout row=line(true);content.addView(row);
                    TextView entry=button(row,prefix+title,()->{
                        if(offline)launchPlayer(new Intent(this,Player.class).putExtra("job",key.substring(8)));
                        else if(watch||done)go(()->library(filter),()->quick(key,title));
                        else go(()->library(filter),()->openTitle(key,item.optString("type","movie"),title));
                    });
                    entry.setMaxLines(2);entry.setEllipsize(TextUtils.TruncateAt.END);
                    entry.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
                    button(row,"Remove",()->{
                        try{Library.update(this,shelf,key,null);library(filter);}catch(Exception e){problem(e);}
                    });
                    if(first){entry.requestFocus();first=false;}
                    if(duration>0){
                        ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
                        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));
                        bar.setProgress((int)(100.0*ms/duration));content.addView(bar,new LinearLayout.LayoutParams(-1,dp(9)));
                    }
                }
            }
            if(first)button(content,"Browse movies",()->root("movie")).requestFocus();
        }catch(Exception e){problem(e);}
    }
    void saveButton(String id,String type,String title){
        shelfButton(id,type,title,Library.LIST,"+   Add to My List","✓   Remove from My List");
        TraktPage account=new TraktPage(this);
        if(account.api.linked())account.watchlist(id,type,title);
        shelfButton(id,type,title,Library.FAV,"☆   Add to favourites","★   Remove from favourites");
        button(content,"Collections   ·   Add or remove",()->{
            try{new Watchlists(this).pick(id,type,title);}catch(Exception e){problem(e);}
        });
    }
    private void shelfButton(String id,String type,String title,String shelf,String addText,String removeText){
        try{
            TextView v=button(content,Library.find(this,shelf,id)==null?addText:removeText,()->{});
            v.setOnClickListener(view->{
                try{
                    boolean add=Library.find(this,shelf,id)==null;
                    Library.update(this,shelf,id,add?new JSONObject().put("title",title).put("type",type):null);
                    v.setText(add?removeText:addText);
                }catch(Exception e){problem(e);}
            });
        }catch(Exception e){problem(e);}
    }
    private static final int PLAY_REQUEST=70,VOICE_REQUEST=71;
    private int voiceScreen;
    private EditText voiceTarget;
    void dictate(EditText target){
        Intent speech=new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT,"Say a title or actor’s name");
        voiceScreen=revision;
        voiceTarget=target;
        try{startActivityForResult(speech,VOICE_REQUEST);}
        catch(ActivityNotFoundException|SecurityException e){
            voiceTarget=null;
            status.setText("Speech recognition unavailable. Type a title or actor instead.");
            target.requestFocus();
        }
    }
    void launchPlayer(Intent intent){
        playing=true;
        startActivityForResult(intent.putExtra("profile",Profiles.active),PLAY_REQUEST);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==VOICE_REQUEST){
            EditText target=voiceTarget;
            voiceTarget=null;
            if(target==null||voiceScreen!=revision||!Profiles.unlocked||result!=RESULT_OK)return;
            String phrase=Discover.phrase(data==null?null:data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS));
            if(phrase==null){status.setText("No usable speech. Try again or type a title.");return;}
            target.setText(phrase);target.setSelection(target.length());target.requestFocus();
            status.setText("Review the words, then choose Search.");
            return;
        }
        if(request!=PLAY_REQUEST)return;
        playing=false;
        if(!Profiles.unlocked){profiles.choose();return;}
        if(result!=RESULT_OK||data==null){
            if(visibleLanding!=null)visibleLanding.restore();
            else if(status!=null&&data!=null&&data.hasExtra("failure"))status.setText(data.getStringExtra("failure"));
            return;
        }
        String job=data.getStringExtra("job"),id=data.getStringExtra("media");
        int streak=data.getIntExtra("streak",0);
        if(job!=null)launchPlayer(new Intent(this,Player.class).putExtra("job",job).putExtra("streak",streak));
        else if(id!=null&&Rules.id(id)&&id.contains(":")){
            String title=data.getStringExtra("title");
            quick(id,title,streak);
        }
    }
    static Intent withBackups(Intent intent,JSONArray list,List<Integer> order,int selected){
        ArrayList<String> urls=new ArrayList<>(),providers=new ArrayList<>();
        String first=list.optJSONObject(selected).optString("url");
        for(int index:order){
            JSONObject item=list.optJSONObject(index);
            String url=item.optString("url");
            if(url.equals(first)||urls.contains(url)||url.length()>8192||!Addons.https(url))continue;
            urls.add(url);
            providers.add(item.optString("provider"));
            if(urls.size()==3)break;
        }
        return intent.putStringArrayListExtra("backups",urls).putStringArrayListExtra("backupProviders",providers);
    }
    void quick(String id,String title){quick(id,title,0);}
    private void quick(String id,String title,int streak){
        screen(title,"Looking for a playable source…");
        button(content,"Choose source manually",()->sources(id,title)).requestFocus();
        button(content,"Retry Quick Play",()->quick(id,title,streak));
        int generation=revision;
        SharedPreferences prefs=getSharedPreferences("prefs",0);
        SourcePolicy normal=new SourcePolicy(prefs);
        SourcePolicy policy=prefs.getBoolean("bandwidthQuick",false)
            ?normal.forBandwidth(PlaybackBandwidth.recent(this)):normal;
        if(policy!=normal)status.setText("Recent streaming speed favours "+policy.preferred+"p. Looking for sources…");
        button(content,"Provider health",()->go(()->sources(id,title),()->Providers.health(this)));
        work(()->{
            JSONArray ranked=Providers.quick(this,id,generation,policy);
            if(policy.preferred==0)return ranked;
            if(prefs.getBoolean("audioDecoderQuick",false))
                ranked=AudioSupport.prioritize(ranked,VideoSupport.scan("audio/"),policy.english);
            if(!prefs.getBoolean("decoderQuick",true))return ranked;
            return VideoSupport.prioritize(ranked,VideoSupport.scan());
        },list->{
            status.setText("Select another source if playback fails.");
            ArrayList<String> backups=new ArrayList<>(),providers=new ArrayList<>();
            if(prefs.getBoolean("fallback",true)){
                for(int i=1;i<Math.min(list.length(),4);i++){
                    backups.add(list.getJSONObject(i).getString("url"));
                    providers.add(list.getJSONObject(i).getString("provider"));
                }
            }
            JSONObject first=list.getJSONObject(0);
            launchPlayer(new Intent(this,Player.class).putExtra("media",id).putExtra("title",title)
                .putExtra("streak",streak).putExtra("url",first.getString("url")).putExtra("provider",first.getString("provider"))
                .putStringArrayListExtra("backups",backups).putStringArrayListExtra("backupProviders",providers));
        });
    }
    void previewRow(String base,String type,String id,Runnable parent){
        posterRow(base+"catalog/"+type+"/"+Uri.encode(id)+".json",type,null,parent);
    }
    void posterRow(String url,String type,JSONObject seed,Runnable parent){
        HorizontalScrollView rail=new HorizontalScrollView(this);
        rail.setFocusable(false);rail.setHorizontalScrollBarEnabled(false);
        LinearLayout strip=line(true);rail.addView(strip);
        content.addView(rail,new LinearLayout.LayoutParams(-1,dp(posterSize(142)+11)));
        TextView hint=text("Loading…",14,MUTED);strip.addView(hint);
        int generation=revision;
        Set<String> excluded;
        try{excluded=seed==null?Collections.emptySet():ForYou.excluded(this,seed.optString("id"));}
        catch(Exception e){hint.setText("Profile unavailable");return;}
        pool.execute(()->{
            JSONArray items;
            try{
                JSONArray rows=Api.get(url).getJSONArray("metas");
                items=seed==null?rows:ForYou.rank(seed,rows,excluded);
            }
            catch(Exception e){ui.post(()->hint.setText("Preview unavailable"));return;}
            ui.post(()->{
                if(generation!=revision)return;
                for(int i=0;i<items.length()&&strip.getChildCount()<=12;i++){
                    JSONObject m=items.optJSONObject(i);if(m==null)continue;
                    String key=m.optString("imdb_id",m.optString("id"));
                    if(!key.matches("tt[0-9]{7,12}"))continue;
                    String name=m.optString("name",key);
                    ImageView tile=new ImageView(this);
                    tile.setContentDescription(name);tile.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    tile.setPadding(dp(3),dp(3),dp(3),dp(3));tile.setFocusable(true);
                    tile.setClipToOutline(true);tile.setBackground(posterBg(PANEL));
                    tile.setOnFocusChangeListener((v,f)->{
                        GradientDrawable ring=posterBg(Color.TRANSPARENT);
                        if(f)focusRing(ring);
                        tile.setForeground(ring);
                        movePoster(tile,f,false);
                        if(f)status.setText(name+"   ·   "+(strip.indexOfChild(tile)+1)+" / "+strip.getChildCount());
                    });
                    tile.setOnClickListener(v->go(parent,()->openTitle(key,type,name)));
                    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(posterSize(95)),dp(posterSize(142)));
                    lp.setMargins(posterGap(4),dp(4),posterGap(4),0);strip.addView(tile,lp);
                    posters.fetch(tile,m.optString("poster",""));
                }
                if(strip.getChildCount()>1)strip.removeView(hint);else hint.setText(seed==null?"No previews":"No new matches for this profile");
            });
        });
    }
    void openTitle(String id,String type,String title){
        if(id.contains(":")){sources(id,title);return;}
        new TitlePage(this,id,type,title).show(new JSONObject());
    }
    void sources(String id,String title){
        screen(title,"Choose a provider for media you are authorised to access.");
        button(content,"▶   Quick Play   ·   Best match",()->go(()->sources(id,title),()->quick(id,title))).requestFocus();
        if(!id.contains(":"))saveButton(id,"movie",title);
        work(()->Addons.installed(this),addons->{
            button(content,"Ekovia   /   Play and download",()->go(()->sources(id,title),()->streams(id,title,null)));
            for(String base:addons)button(content,Uri.parse(base).getHost()+"   /   Play",()->go(()->sources(id,title),()->streams(id,title,base)));
            button(content,"Connect account or install add-on",()->go(()->sources(id,title),this::settings));
        });
    }
    void streams(String id,String title,String base){
        screen(title,"Checking available sources…");
        SourcePolicy policy=new SourcePolicy(getSharedPreferences("prefs",0));
        work(()->{
            JSONArray sources=Providers.choose(Providers.lookup(this,id,base,base==null?-1:Addons.installed(this).indexOf(base)),policy,
            getSharedPreferences("prefs",0).getString("debrid","Automatic"),false);
            SourceDetails details=new SourceDetails(VideoSupport.scan(),VideoSupport.scan("audio/"));
            List<String> descriptions=new ArrayList<>();
            for(int i=0;i<sources.length();i++){
                JSONObject source=sources.getJSONObject(i);
                descriptions.add(details.describe(clean(source.optString("file")+" "+source.optString("label"))));
            }
            return android.util.Pair.create(sources,descriptions);
        },result->{
            String message=listMessage(result.first.length(),policy.cap);
            showSources(title,message,result.first,result.second,0,()->streams(id,title,base),id);
        });
    }
    private String listMessage(int count,long cap){
        if(count>0)return count+" sources   /   Choose a file";
        return cap>0?"No known sizes within your limit. Check Settings.":"No compatible sources. Try another provider.";
    }
    void showSources(String title,String message,JSONArray list,List<String> hints,int selected,Runnable refresh,String id){
        showSources(title,message,list,hints,selected,refresh,id,false,false);
    }
    private void showSources(String title,String message,JSONArray list,List<String> hints,int selected,Runnable refresh,String id,boolean smallest,boolean englishOnly){
        screen(title,message);
        List<Integer> order=new ArrayList<>();
        boolean known=false;
        int tagged=0;
        for(int i=0;i<list.length();i++){
            JSONObject source=list.optJSONObject(i);
            boolean english=SourcePolicy.englishAudio(clean(source.optString("file")+" "+source.optString("label")));
            if(english)tagged++;
            if(englishOnly&&!english)continue;
            order.add(i);
            known|=source.optLong("size")>0;
        }
        if(englishOnly)status.setText(tagged+" of "+list.length()+" sources tagged with English audio");
        if(smallest)Collections.sort(order,(a,b)->{
            long x=list.optJSONObject(a).optLong("size"),y=list.optJSONObject(b).optLong("size");
            return Long.compare(x>0?x:Long.MAX_VALUE,y>0?y:Long.MAX_VALUE);
        });
        if(known&&order.size()>1){
            compactAction(button(content,smallest?"Restore original order":"Smallest first",
                ()->showSources(title,message,list,hints,-1,refresh,id,!smallest,englishOnly)));
        }
        if(tagged>0&&tagged<list.length()){
            compactAction(button(content,englishOnly?"Show all sources":"English audio tags only · "+tagged,
                ()->showSources(title,message,list,hints,-1,refresh,id,smallest,!englishOnly)));
        }
        int position=0;
        for(int index:order){
            int number=++position;
            JSONObject source=list.optJSONObject(index);
            String detail=hints.get(index);
            String provider=clean(Providers.displayName(source.optString("provider")));
            boolean save=Providers.downloadable(source);
            String size=SourceBadge.size(source.optLong("size"));
            String quality;
            int height=SourcePolicy.height(detail);
            quality=height==2160?"4K":height>0?height+"p":"—";
            if(height>0)detail=detail.replaceFirst("^(?:4K|[0-9]+p)(?: · )?","");
            String description=clean(source.optString("label")).replaceAll("\\s+"," ").trim();
            String file=clean(source.optString("file")).trim();
            if(!file.isEmpty()&&description.contains(" • ")&&description.endsWith(file)){
                String[] parts=description.substring(description.indexOf(" • ")+3).split(" · ");
                if(parts.length>=3&&parts[0].matches("[0-9.]+ (GB|MB)")){
                    provider+="  /  "+parts[parts.length-2];
                    description=file.substring(file.lastIndexOf('/')+1);
                }
            }
            if(!provider.isEmpty())detail=provider+(detail.isEmpty()?"":"  ·  "+detail);
            if(save)detail+="  ·  ↓ Download";
            String row=(detail.isEmpty()?"":detail+"\n")+description;
            TextView b=button(content,row,()->go(
                ()->showSources(title,message,list,hints,index,refresh,id,smallest,englishOnly),
                ()->actions(id,title,list,order,index)));
            b.setMaxLines(2);b.setEllipsize(TextUtils.TruncateAt.END);
            b.setIncludeFontPadding(false);b.setLineSpacing(dp(3),1);
            b.setPadding(dp(14),dp(10),dp(14),dp(10));
            if(!detail.isEmpty()){
                SpannableString styled=new SpannableString(row);
                styled.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),0,detail.length(),0);
                styled.setSpan(new android.text.style.RelativeSizeSpan(.86f),detail.length()+1,row.length(),0);
                styled.setSpan(new android.text.style.ForegroundColorSpan(0xffbfcddd),detail.length()+1,row.length(),0);
                b.setText(styled);
            }
            b.setCompoundDrawables(new SourceBadge(this,quality,true),null,new SourceBadge(this,size,false),null);
            b.setCompoundDrawablePadding(dp(14));
            b.setContentDescription(quality+"  "+row+"  "+size);
            b.setTextColor(WHITE);
            b.setBackground(bg(0xff141e2d));
            b.setOnFocusChangeListener((v,focused)->{
                GradientDrawable surface=bg(focused?0xff253449:0xff141e2d);
                surface.setStroke(dp(focused?2:1),focused?posterFocus():0xff243247);
                b.setBackground(surface);
                b.setMaxLines(focused?4:2);
                if(focused){
                    status.setText("Source "+number+" of "+order.size()+(smallest?"   ·   Smallest first":"")
                        +(englishOnly?"   ·   English audio tags":""));
                    b.post(()->{
                        if(b.hasFocus())b.requestRectangleOnScreen(new Rect(0,0,b.getWidth(),b.getHeight()));
                    });
                }else status.setText(englishOnly?order.size()+" sources tagged with English audio":message);
            });
            if(index==(selected<0?order.get(0):selected))b.requestFocus();
        }
        TextView reload=button(content,"Refresh sources",refresh);
        if(list.length()==0)reload.requestFocus();
    }
    void actions(String media,String title,JSONArray list,List<Integer> order,int index){
        JSONObject s=list.optJSONObject(index);
        screen(title,clean(s.optString("label")));
        Intent play=new Intent(this,Player.class).putExtra("media",media).putExtra("title",title)
            .putExtra("provider",s.optString("provider")).putExtra("url",s.optString("url"));
        button(content,"▶   Play now",()->launchPlayer(new Intent(play))).requestFocus();
        Intent fallback=withBackups(new Intent(play),list,order,index);
        int count=fallback.getStringArrayListExtra("backups").size();
        if(count>0)button(content,"Play with "+count+(count==1?" backup":" backups"),()->launchPlayer(new Intent(fallback)));
        if(Providers.downloadable(s)){
            button(content,"↓   Download for offline viewing",()->{
                try{enqueue(Collections.singletonList(new JSONObject(s.toString()).put("title",title)));}
                catch(Exception e){problem(e);}
            });
            content.addView(text("Play or save adds the cached file to TorBox if needed. Storage is set in Settings.",14,MUTED));
        }
    }
    File storage()throws Exception{return SmartDownloads.storage(this);}
    void toggle(String key,String label,boolean initial){
        android.content.SharedPreferences prefs=getSharedPreferences("prefs",0);
        TextView row=button(content,"",()->{});
        Runnable refresh=()->row.setText(label+(prefs.getBoolean(key,initial)?"   ·   On":"   ·   Off"));
        refresh.run();
        row.setOnClickListener(v->{
            prefs.edit().putBoolean(key,!prefs.getBoolean(key,initial)).apply();
            if(key.equals("amoled"))applyAppearance();
            refresh.run();
        });
    }
    final class PosterPreview extends LinearLayout {
        PosterPreview(){
            super(Home.this);
            setGravity(Gravity.CENTER);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            render();
        }
        void render(){
            removeAllViews();
            int[] colors={0xff285965,0xff884533,0xff414378};
            String[] titles={"TIDE","EMBER","ORBIT"};
            for(int i=0;i<titles.length;i++){
                TextView card=text(titles[i],posterTitleSize(),WHITE);
                card.setSingleLine();card.setEllipsize(TextUtils.TruncateAt.END);
                card.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
                card.setPadding(0,0,0,dp(14));
                card.setLetterSpacing(.12f);
                GradientDrawable shape=posterBg(colors[i]);
                shape.setColors(new int[]{colors[i],0xff101522});
                shape.setOrientation(GradientDrawable.Orientation.TL_BR);
                if(i==1)focusRing(shape);
                card.setBackground(shape);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(posterSize(99)),dp(posterSize(148)));
                lp.setMargins(posterGap(5),dp(4),posterGap(5),dp(4));
                addView(card,lp);
            }
        }
    }
    void choice(String key,String label,String[] values){
        choice(key,label,values,()->{});
    }
    void choice(String key,String label,String[] values,Runnable changed){
        SharedPreferences prefs=getSharedPreferences("prefs",0);
        TextView option=button(content,label+"   ·   "+prefs.getString(key,values[0]),()->{});
        option.setOnClickListener(v->new AlertDialog.Builder(this).setTitle(label)
            .setSingleChoiceItems(values,Arrays.asList(values).indexOf(prefs.getString(key,values[0])),(d,index)->{
                prefs.edit().putString(key,values[index]).apply();
                option.setText(label+"   ·   "+values[index]);d.dismiss();changed.run();
            }).show());
    }
    private int openSection=-1;
    private final String[] groups={"Account, profiles & linked browser","Catalogues & stream add-ons",
        "Playback & source quality","Home rows & trailers","Downloads & storage","App updates","Appearance","Live TV","Sports Hub"};
    @Override public boolean onKeyDown(int code,KeyEvent event){
        if(code==KeyEvent.KEYCODE_MENU && Profiles.unlocked && visibleLanding!=null){
            if(event.getRepeatCount()==0)go(visibleLanding::restore,this::shortcuts);
            return true;
        }
        return super.onKeyDown(code,event);
    }
    void shortcuts(){
        sidebar.select(6);
        screen("Quick actions","Press Back to return to your shelf. Hold Select on a catalogue poster to update My List.");
        button(content,"Search movies and series",()->go(this::shortcuts,this::search)).requestFocus();
        button(content,"Downloads   ·   Watch offline",()->go(this::shortcuts,this::downloads));
        button(content,"Set up "+getString(R.string.app_name),()->go(this::shortcuts,this::setupGuide));
        button(content,"Linked browser   ·   Remote installs",()->go(this::shortcuts,linkedTV::manage));
    }
    void setupGuide(){
        screen("Set up "+getString(R.string.app_name),"Catalogues supply titles. Connect a source for playback. Use Back to leave at any time.");
        android.content.SharedPreferences vault=getSharedPreferences("secure",0);
        button(content,vault.contains("account")?"Ekovia connected   ·   Replace link":"Connect Ekovia   ·   Private manifest",
            ()->go(this::setupGuide,()->setup(0))).requestFocus();
        button(content,"Alternative source   ·   Install a stream add-on",()->go(this::setupGuide,()->setup(2)));
        button(content,vault.contains("catalog")?"Custom catalogue installed   ·   Replace":"Optional catalogue   ·   HoneyForge or another add-on",
            ()->go(this::setupGuide,()->setup(1)));
        button(content,"Browse Home",this::landing);
        content.addView(text("For offline viewing, open a title or episode and choose Download on an eligible source. Find saved files in Downloads.",14,MUTED));
    }
    void settings(){settings(-1,0);}
    private void settings(int expanded,int focus){
        sidebar.select(4);
        screen("Settings","Select a section to expand it. Back closes the section. Home rows and settings marked Current profile are personal.");
        openSection=expanded;
        for(int n=0;n<groups.length;n++){
            final int index=n;
            boolean open=n==expanded;
            TextView header=button(content,(open?"▼   ":"▶   ")+groups[n],
                ()->settings(open?-1:index,index));
            header.setContentDescription(groups[n]+(open?", expanded":", collapsed"));
            if(n==focus){
                header.requestFocus();
                header.post(()->{if(header.hasFocus())header.requestRectangleOnScreen(
                    new Rect(0,0,header.getWidth(),header.getHeight()),true);});
            }
            if(!open)continue;
            int first=content.getChildCount();
            settingsRows(index);
            for(int row=first;row<content.getChildCount();row++){
                View child=content.getChildAt(row);
                ((LinearLayout.LayoutParams)child.getLayoutParams()).leftMargin=dp(28);
            }
        }
    }
    private void settingsRows(int group){
        Runnable restore=()->settings(group,group);
        switch(group){
        case 7:
            button(content,"Providers   ·   Playlists and playback compatibility",()->go(restore,new LiveTv(this)::manage));
            button(content,"Programme guide   ·   Auto guides and XMLTV",()->go(restore,new LiveTv(this)::guideSettings));
            toggle("guidePreview","Muted TV guide preview",true);
            toggle("regionalGuide","Fill missing listings from public regional guides",true);
            content.addView(text("Preview starts a live stream when you pause on a channel. It uses your provider’s connection allowance.",14,MUTED));
            break;
        case 8:
            toggle(Profiles.shelf(Profiles.active,"mySportsFirst"),"Open My Sports first   ·   Current profile",false);
            button(content,"Follow competitions and manage followed teams",()->{
                MatchCentre centre=new MatchCentre(this,new LiveTv(this),Collections.emptyList());
                centre.manageSaved();
            });
            button(content,"Open Sports Hub",()->{sidebar.select(9);history.clear();new LiveTv(this).sports();});
            break;
        case 0:
            boolean connected=getSharedPreferences("secure",0).contains("account");
            button(content,connected?"Ekovia connected   /   Replace link":"Connect Ekovia",()->go(restore,()->setup(0)));
            try{
                button(content,"Profiles   ·   "+Profiles.current(this).getString("name"),()->go(restore,profiles::manage));
            }catch(Exception e){problem(e);}
            button(content,"Trakt   ·   Watchlist & history",()->go(restore,()->new TraktPage(this).show()));
            button(content,"Linked browser   ·   Remote installs",()->go(restore,linkedTV::manage));
            button(content,"Setup guide",()->go(restore,this::setupGuide));
            if(connected)button(content,"Disconnect Ekovia on this device",()->forget("account"));
            break;
        case 1:
            button(content,"Import HoneyForge or another catalogue",()->go(restore,()->setup(1)));
            if(getSharedPreferences("secure",0).contains("catalog"))button(content,"Restore default HoneyForge rows",()->forget("catalog"));
            button(content,"Add Stremio stream add-on",()->go(restore,()->setup(2)));
            button(content,"Manage installed stream add-ons",()->go(restore,this::manage));
            break;
        case 2:
            button(content,"Provider health",()->go(restore,()->Providers.health(this)));
            choice("debrid","Preferred debrid",Providers.NAMES);
            toggle("allProviders","Quick Play   ·   Search installed add-ons together",false);
            content.addView(text("When enabled, every installed stream add-on receives the title ID, even if Ekovia finds a match.",14,MUTED));
            String[] languages=PlaybackMenu.audioChoices();
            int language=PlaybackMenu.audioIndex(getSharedPreferences("prefs",0));
            button(content,"Preferred audio   ·   Current profile   ·   "+languages[language],()->
                new AlertDialog.Builder(this).setTitle("Preferred audio for this profile")
                    .setSingleChoiceItems(languages,language,(dialog,index)->{
                        getSharedPreferences("prefs",0).edit().putInt(PlaybackMenu.audioKey(),index).apply();
                        dialog.dismiss();
                        restore.run();
                    }).show());
            String[] subtitles=PlaybackMenu.subtitleChoices();
            int subtitleIndex=PlaybackMenu.subtitleIndex(getSharedPreferences("prefs",0));
            button(content,"Preferred subtitles   ·   Current profile   ·   "+subtitles[subtitleIndex],()->
                new AlertDialog.Builder(this).setTitle("Preferred subtitles for this profile")
                    .setSingleChoiceItems(subtitles,subtitleIndex,(dialog,index)->{
                        getSharedPreferences("prefs",0).edit().putInt(PlaybackMenu.subtitleKey(),PlaybackMenu.subtitleValue(index)).apply();
                        dialog.dismiss();
                        restore.run();
                    }).show());
            choice("resolution","Preferred resolution",SourcePolicy.RES);
            button(content,"Video decoder report",()->work(VideoSupport::report,report->
                new AlertDialog.Builder(this).setTitle("Video decoders on this device")
                    .setMessage(report).setPositiveButton("Done",null).show()));
            button(content,"Audio decoder report",()->work(AudioSupport::report,report->
                new AlertDialog.Builder(this).setTitle("Audio decoders on this device")
                    .setMessage(report).setPositiveButton("Done",null).show()));
            toggle("audioDecoderQuick","Quick Play   ·   Prefer available audio decoders",false);
            toggle("decoderQuick","Quick Play   ·   Prefer available video decoders",true);
            toggle("bandwidthQuick","Quick Play   ·   Adapt to recent streaming speed",false);
            content.addView(text("May favour lower resolutions for 15 minutes on this network. Manual choices and downloads stay unchanged.",14,MUTED));
            choice("sizeCap","Maximum file size",SourcePolicy.CAPS);
            content.addView(text("A size limit hides unknown sizes too. Uses provider-reported bytes.",14,MUTED));
            toggle("fallback","Quick Play   ·   Try up to 3 alternatives",true);
            toggle(TitlePage.spoilerKey(),"Hide episode spoilers   ·   Current profile",false);
            content.addView(text("Hide unfinished episode details in the series browser. Hold Select on an episode to reveal its synopsis.",14,MUTED));
            Timing.STALL.show(this);
            toggle("repeatStalls","Quick Play   ·   Switch after repeated buffering",false);
            content.addView(text("With alternatives enabled, switch after three stalls of at least 3 seconds within a minute. Pausing or seeking resets the count.",14,MUTED));
            toggle(SkipRanges.pref(0),"Auto-skip marked intros   ·   Current profile",false);
            toggle(SkipRanges.pref(1),"Auto-skip marked credits   ·   Current profile",false);
            content.addView(text("Uses labelled ID3 chapters or your saved ranges. Mark boundaries in playback options.",14,MUTED));
            toggle("autoNext","Autoplay next episode",true);
            Timing.NEXT_DELAY.show(this);
            choice("watchLimit","Still watching?   ·   Ask after",NextEpisode.LIMITS);
            Timing.SKIP.show(this);
            Timing.REWIND.show(this);
            break;
        case 3:
            button(content,"For You   ·   Favourite genres",()->HomePicks.edit(this));
            content.addView(text("Add matching movies and series below your Home catalogues for this profile. Only titles with genre tags qualify.",14,MUTED));
            button(content,"Arrange personal rows",()->go(restore,()->HomeRows.edit(this,true)));
            button(content,"Arrange catalogue rows",()->go(restore,()->HomeRows.edit(this,false)));
            toggle("trailers","Autoplay trailers",true);
            Timing.TRAILER.show(this);
            toggle("trailerSound","Trailer sound",false);
            break;
        case 4:
            content.addView(text("Smart Downloads   ·   Current profile",16,GOLD));
            toggle(SmartDownloads.pref("enabled"),"Download next episode when playback starts",false);
            toggle(SmartDownloads.pref("unmetered"),"Start only on unmetered networks",true);
            toggle(SmartDownloads.pref("cleanup"),"Remove finished Smart Downloads on exit",false);
            content.addView(text("Requires Ekovia. Checks Cinemeta for the next episode, including during offline playback when connected. Downloads are shared. Manual saves are kept.",14,MUTED));
            choice(StorageReserve.KEY,"Keep free on download drive",StorageReserve.LABELS);
            content.addView(text("Applies to all profiles. Downloads pause if the remaining file would use this space.",14,MUTED));
            content.addView(text("Download location   /   App files are removed on uninstall",15,MUTED));
            for(File dir:Transfers.locations(this)){
                boolean active=dir.getAbsolutePath().equals(getSharedPreferences("prefs",0).getString("storage",getFilesDir().getAbsolutePath()));
                String label=(dir.equals(getFilesDir())?"Internal":"USB / removable")+"   ·   "+android.text.format.Formatter.formatFileSize(this,dir.getUsableSpace())+" free";
                button(content,(active?"✓   ":"")+label,()->{getSharedPreferences("prefs",0).edit().putString("storage",dir.getAbsolutePath()).apply();restore.run();});
            }
            break;
        case 6:
            PosterPreview preview=new PosterPreview();
            choice("posterSize","Poster size",new String[]{"Standard","Small","Large"},preview::render);
            choice("posterEdge","Poster corners",new String[]{"Rounded","Square","Soft"},preview::render);
            choice("posterFocus","Focus colour",new String[]{"Gold","Ice blue","Mint","Lavender","White"},preview::render);
            content.addView(preview,new LinearLayout.LayoutParams(-1,dp(182)));
            choice("posterTitleSize","Catalogue title size",new String[]{"Standard","Large","Extra large"},preview::render);
            choice("posterStroke","Shelf outline",new String[]{"Standard","Thin","Bold"},preview::render);
            choice("posterGap","Poster spacing",new String[]{"Standard","Compact","Wide"},preview::render);
            toggle("posterTitles","Always show catalogue poster titles",false);
            toggle("stillPosters","Reduce poster motion",false);
            toggle("amoled","AMOLED black background",false);
            button(content,"Restore appearance defaults",()->new AlertDialog.Builder(this)
                .setTitle("Restore appearance defaults?")
                .setMessage("Reset poster titles, size, corners, spacing, motion and focus styling, and turn off AMOLED black for all profiles.")
                .setNegativeButton("Cancel",null).setPositiveButton("Restore",(dialog,which)->{
                    getSharedPreferences("prefs",0).edit().remove("posterSize").remove("posterEdge")
                        .remove("posterGap").remove("posterFocus").remove("posterStroke").remove("posterTitleSize").remove("posterTitles").remove("stillPosters").remove("amoled").apply();
                    applyAppearance();
                    restore.run();
                }).show());
            break;
        case 5:
            try{button(content,"Check for updates   ·   "+Updates.channel(this)+" v"+Updates.installed(this).versionName,()->Updates.check(this,true));}
            catch(Exception e){problem(e);}
            toggle("updates","Check for updates daily",true);
            break;
        }
    }
    void forget(String key){
        try{Vault.save(this,key,null);settings(openSection,openSection);}catch(Exception e){problem(e);}
    }
    void manage(){
        screen("Stream add-ons","Select an add-on to remove it.");
        work(()->Addons.installed(this),list->{
            if(list.isEmpty())status.setText("No extra add-ons installed.");
            for(String base:list)button(content,"Remove  ·  "+Uri.parse(base).getHost(),()->{
                try{list.remove(base);Vault.save(this,"addons",new JSONArray(list).toString());manage();}
                catch(Exception e){problem(e);}
            });
        });
    }
    void pair(EditText field,TextView verify,int mode){
        boolean remote=mode>=0;
        ImageView image=new ImageView(this);
        image.setMinimumHeight(dp(215));
        image.setAdjustViewBounds(true);
        image.setMaxHeight(dp(245));
        AlertDialog dialog=new AlertDialog.Builder(this)
            .setTitle("Scan with your phone   ·   3 minutes")
            .setMessage(remote?"Remote install. Scan privately and send the link. Confirm on this TV.": "Use the same trusted home Wi-Fi. Paste your link on the phone. Keep this code private.")
            .setView(image).setNegativeButton("Cancel",null).create();
        pairingDialog=dialog;
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
        Runnable expire=()->{
            if(dialog.isShowing()){
                dialog.dismiss();
                status.setText("Code expired. Select Paste by QR to try again.");
            }
        };
        ui.postDelayed(expire,Pairing.TTL);
        dialog.setOnDismissListener(d->ui.removeCallbacks(expire));
        pool.execute(()->{
            try(LinkSession session=remote?new RemotePair(mode):new Pairing(this,Pairing.local())){
                Bitmap bitmap=session.qr();
                ui.post(()->{
                    if(!dialog.isShowing()){session.close();return;}
                    dialog.setOnDismissListener(d->{ui.removeCallbacks(expire);session.close();});
                    BitmapDrawable qr=new BitmapDrawable(getResources(),Bitmap.createScaledBitmap(bitmap,dp(230),dp(230),false));
                    qr.setFilterBitmap(false);
                    image.setImageDrawable(qr);
                });
                String paste=session.receive();
                ui.post(()->{
                    if(!dialog.isShowing())return;
                    dialog.dismiss();
                    field.setText(paste);
                    verify.requestFocus();
                    status.setText("Link received. Verify and save only if you sent it.");
                });
            }catch(Exception unavailable){
                ui.post(()->{
                    if(!dialog.isShowing())return;
                    dialog.dismiss();
                    status.setText(remote?"Remote session unavailable. Try again or use local QR.":"Pairing unavailable. Check home Wi-Fi and try again or paste manually.");
                });
            }
        });
    }
    void verifyInstall(int mode,String raw)throws Exception{
        if(mode==0){
            String account;
            try{account=Rules.account(raw);}catch(Exception e){throw new Api.Failure("Use the private link from ekovia.ekoile123.workers.dev");}
            Api.get(Rules.BASE+"/u-"+account+"/manifest.json").getString("id");
            Vault.save(this,"account",account);
        }else{
            String base=Addons.base(raw);
            JSONObject m=Api.get(base+"manifest.json");
            if(mode==1){
                if(m.optJSONArray("catalogs")==null||m.getJSONArray("catalogs").length()==0)throw new Api.Failure("No catalogue rows in this manifest.");
                Vault.save(this,"catalog",base);
            }else{
                if(!Addons.streams(m))throw new Api.Failure("No stream resource. Try importing as a catalogue.");
                List<String> list=Addons.installed(this);
                if(!list.contains(base))list.add(base);
                Vault.save(this,"addons",new JSONArray(list).toString());
            }
        }
    }
    void setup(int mode){
        screen(new String[]{"Connect Ekovia","Catalogue","Stream add-on"}[mode],
            mode==0?"Paste your private Ekovia manifest URL or its 64-character installation token. Do not enter a debrid API key.":
            "Only install trusted HTTPS add-ons. They receive requests directly from this device.");
        EditText field=input("Private manifest link",true);
        TextView verify=button(content,"Verify and save",()->{
            String raw=field.getText().toString().trim();status.setText("Checking manifest…");
            work(()->{
                verifyInstall(mode,raw);
                return true;
            },ok->{field.setText("");onBackPressed();status.setText("Saved securely on this device.");});
        });
        button(content,"Remote install   ·   Scan from any network",()->pair(field,verify,mode));
        button(content,"Paste by QR   ·   Same Wi-Fi",()->pair(field,verify,-1));
        field.requestFocus();
    }
    void enqueue(List<JSONObject> items){
        try{
            File dir=storage();
            StorageReserve.check(this,dir.getUsableSpace(),1);
            boolean start=DownloadQueue.ids(this).isEmpty();
            int count=DownloadQueue.add(this,items,dir);
            if(count==0){status.setText("Already listed in Downloads. Resume or remove the existing entry.");return;}
            if(start&&Transfers.running.isEmpty())Transfers.launch(this);
            history.clear();downloads();
        }catch(Exception e){problem(e);}
    }
    void seasonDownload(String series,String title,JSONArray episodes,int season,String scope){
        try{
            if(Vault.read(this,"account")==null)throw new Api.Failure("Connect Ekovia in Settings first.");
            List<JSONObject> items=DownloadQueue.season(series,title,episodes,season);
            if(items.isEmpty()){status.setText("No episodes to queue.");return;}
            File dir=storage();
            String free=android.text.format.Formatter.formatFileSize(this,dir.getUsableSpace());
            new AlertDialog.Builder(this).setTitle(scope==null?"Download season "+season+"?":"Download "+scope+" episodes from season "+season+"?")
                .setMessage(items.size()+" episodes  ·  "+free+" free  ·  Keep "+StorageReserve.label(this)+" free\n\nSkip existing titles. For each authorised episode, use the best matching Ekovia source. This may add cached files to TorBox. Total size depends on source availability.").setNegativeButton("Cancel",null)
                .setPositiveButton(scope==null?"Queue season":"Queue episodes",(d,w)->enqueue(items)).show();
        }catch(Exception e){problem(e);}
    }
    private static final String[] VIEWS={"All","Queue","Paused or failed","Offline"};
    void downloads(){downloads(0,null);}
    private void arrange(String id,boolean hold,int filter){
        try{
            DownloadQueue.arrange(this,id,hold);
            downloads(filter,hold?null:id);
        }catch(Exception e){problem(e);}
    }
    private String amount(long bytes){return android.text.format.Formatter.formatShortFileSize(this,bytes);}
    private void downloads(int filter,String focus){
        sidebar.select(3);
        screen("Downloads",Transfers.message.isEmpty()?"Movies and episodes saved on this device":Transfers.message);
        int version=revision,change=Transfers.changes;
        List<String> queue;
        try{queue=DownloadQueue.ids(this);}catch(Exception e){problem(e);return;}
        LinkedHashSet<String> all=new LinkedHashSet<>(queue);
        for(String key:getSharedPreferences("secure",0).getAll().keySet())
            if(key.startsWith("job-"))all.add(key.substring(4));
        boolean busy=!Transfers.running.isEmpty();
        List<Runnable> updates=new ArrayList<>();
        LinearLayout dashboard=line(false);dashboard.setBackground(bg(PANEL));
        dashboard.setPadding(dp(12),dp(7),dp(12),dp(10));content.addView(dashboard);
        TextView summary=text("",16,GOLD);dashboard.addView(summary);
        String destination=getSharedPreferences("prefs",0).getString("storage",getFilesDir().getAbsolutePath());
        boolean connected=false;
        for(File dir:Transfers.locations(this)){
            boolean target=destination.equals(dir.getAbsolutePath());
            connected|=target;
            TextView space=text("",14,WHITE);dashboard.addView(space);
            ProgressBar used=bar(dashboard);
            updates.add(()->{
                long capacity=dir.getTotalSpace(),free=dir.getUsableSpace();
                used.setProgress(capacity>0?(int)(100d*(capacity-free)/capacity):0);
                space.setText((dir.equals(getFilesDir())?"Internal":"USB")+(target?"   ·   Download location":"")
                    +"   ·   "+amount(free)+" free of "+amount(capacity)+(target?"   ·   Keep "+StorageReserve.label(this)+" free":""));
            });
        }
        if(!connected)dashboard.addView(text("Download location disconnected. Reconnect storage or change it in Settings.",14,GOLD));
        LinearLayout tabs=line(true);content.addView(tabs);
        for(int i=0;i<VIEWS.length;i++){
            final int tab=i;
            TextView control=button(tabs,(filter==i?"✓  ":"")+VIEWS[i],()->downloads(tab,null));
            if(filter==i)control.requestFocus();
        }
        if(!queue.isEmpty()){
            button(content,(busy?"Pause queue":"Resume queue")+"   ·   "+queue.size()+" remaining",()->{
                try{if(!Transfers.running.isEmpty())Transfers.pause();else Transfers.launch(this);}
                catch(Exception e){problem(e);}
            });
        }
        int offline=0,waiting=0,shown=0,unavailable=0;
        DownloadMeter.Queue forecast=new DownloadMeter.Queue();
        String currentJob=Transfers.running;
        if(!queue.isEmpty()){
            TextView estimate=text("",14,WHITE);
            dashboard.addView(estimate,1);
            updates.add(()->{
                if(currentJob.isEmpty())estimate.setText(forecast.estimate(this,-1,0,false));
                else estimate.setText(forecast.estimate(this,Transfers.total,Transfers.progress,
                    "Downloading".equals(Transfers.message)));
            });
        }
        long savedBytes=0,partials=0;
        for(String id:all){
            try{
                JSONObject job=Transfers.load(this,id);
                File done=Transfers.file(this,job,true),part=Transfers.file(this,job,false);
                long size=job.optLong("size",0);
                boolean saved=Transfers.complete(done,size);
                boolean active=Transfers.running.equals(id),queued=queue.contains(id);
                long partial=part.length();
                if(saved){offline++;savedBytes+=size;}
                else{
                    if(!queued&&!active)waiting++;
                    if(!active)partials+=partial;
                }
                if(queued&&!saved&&!currentJob.equals(id))forecast.add(size,partial);
                int group=saved?3:queued||active?1:2;
                if(filter!=0&&filter!=group)continue;
                shown++;
                String prefix=queued?"#"+(queue.indexOf(id)+1)+"   ":"";
                if(job.has("smartOwner"))prefix+="Smart   ·   ";
                content.addView(text(prefix+job.getString("title"),18,WHITE));
                String location=done.getParentFile().equals(getFilesDir())?"Internal":"USB";
                TextView info=text(saved?"Offline  ·  "+amount(size)+"  ·  "+location:"",14,MUTED);
                content.addView(info);
                LinearLayout row=line(true);content.addView(row);
                TextView primary=null;
                if(saved)primary=button(row,"Play offline",()->launchPlayer(new Intent(this,Player.class).putExtra("job",id)));
                else if(active)primary=button(row,"Pause queue",Transfers::pause);
                else if(queued){
                    if(queue.indexOf(id)>(busy?1:0))primary=button(row,"Download next",()->arrange(id,false,filter));
                    TextView hold=button(row,"Hold",()->arrange(id,true,filter));
                    if(primary==null)primary=hold;
                }else primary=button(row,job.isNull("error")?"Resume":"Retry",()->{
                    try{
                        DownloadQueue.resume(this,id);
                        if(Transfers.running.isEmpty())Transfers.launch(this);
                        downloads(1,id);
                    }catch(Exception e){problem(e);}
                });
                if(!active)button(row,saved?"Delete":"Cancel download",()->new AlertDialog.Builder(this)
                    .setTitle(job.optString("title")).setMessage("Remove this file and download record?")
                    .setNegativeButton("Keep",null).setPositiveButton("Remove",(d,w)->{
                        try{Transfers.remove(this,id);downloads(filter,null);}catch(Exception e){problem(e);}
                    }).show());
                primary.setTag(id);
                if(id.equals(focus))primary.requestFocus();
                if(!saved){
                    ProgressBar progress=bar(content);
                    DownloadMeter meter=new DownloadMeter();
                    updates.add(()->{
                        long bytes=active?Transfers.progress:partial;
                        String state=active?Transfers.message:queued&&busy?"Queued":job.optString("error",queued?"Waiting":"Paused");
                        long total=size>0?size:active?Transfers.total:0;
                        if(total>0)progress.setProgress((int)(100.0*bytes/total));
                        info.setText(state+"  ·  "+location+(total>0?"  ·  "+progress.getProgress()+"%  ·  "+amount(bytes)+" / "+amount(total):"")
                            +(active?meter.details(this,bytes,total):""));
                    });
                }
            }catch(Exception e){
                unavailable++;
                if(queue.contains(id)&&!currentJob.equals(id))forecast.add(0,0);
            }
        }
        String totals=offline+" offline ("+amount(savedBytes)+")   ·   "+queue.size()+" queued   ·   "+waiting+" paused or failed";
        long held=partials;
        if(unavailable>0)content.addView(text(unavailable+" unavailable. Check storage and reconnect USB.",15,GOLD));
        if(shown==0)content.addView(text(all.isEmpty()?"Choose a downloadable source to save a title.":"No available items in this view.",16,MUTED));
        if(all.isEmpty())button(content,"Browse movies",()->root("movie"));
        new Runnable(){
            public void run(){
                if(version!=revision)return;
                if(change!=Transfers.changes){
                    View current=getCurrentFocus();
                    if(sidebar.hasFocus()){ui.postDelayed(this,1000);return;}
                    downloads(filter,current!=null&&current.getTag() instanceof String?(String)current.getTag():null);
                    return;
                }
                summary.setText(totals+"   ·   "+amount(held+(busy?Transfers.progress:0))+" partial");
                for(Runnable update:updates)update.run();
                if(busy||!queue.isEmpty())ui.postDelayed(this,1000);
            }
        }.run();
    }
    private ProgressBar bar(LinearLayout parent){
        ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));
        parent.addView(bar,new LinearLayout.LayoutParams(-1,dp(12)));
        return bar;
    }
}
