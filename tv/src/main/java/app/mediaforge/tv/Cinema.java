package app.mediaforge.tv;

import android.graphics.*;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import static app.mediaforge.tv.Home.*;

/** One collection, with a backdrop that follows the focused poster. */
final class Cinema {
    private final Home h;
    private final String type,name;
    private final ArrayList<JSONObject> films=new ArrayList<>();
    private final ArrayList<TextView> tiles=new ArrayList<>();
    private final Runnable restore,collections;
    private TextView title,meta,summary,position,primary,save;
    private final Set<String> saved=new HashSet<>();
    private ImageView art;
    private int current;
    private final int generation;

    Cinema(Home home,String type,String name,Runnable restore,Runnable collections){
        this.h=home;this.type=type;this.name=name;this.restore=restore;this.collections=collections;generation=h.revision;
    }
    private TextView label(String s,int sp,int color,int lines){
        TextView t=h.text(s,sp,color);t.setIncludeFontPadding(false);t.setMaxLines(lines);
        t.setEllipsize(TextUtils.TruncateAt.END);t.setPadding(0,0,0,0);return t;
    }
    private void shade(FrameLayout frame,GradientDrawable.Orientation dir,int... colors){
        View veil=new View(h);veil.setBackground(new GradientDrawable(dir,colors));frame.addView(veil,new FrameLayout.LayoutParams(-1,-1));
    }
    private void show(int index){
        current=index;
        updateSaveButton();
        JSONObject m=films.get(index);
        String text=m.optString("name","Untitled");
        title.setText(text);title.setTextSize(text.length()>32?26:34);
        ArrayList<String> bits=new ArrayList<>();
        String score=m.optString("imdbRating","");
        if(score.matches("[0-9]+(\\.[0-9]+)?"))bits.add("★ "+score);
        String year=m.optString("releaseInfo",m.optString("year",""));
        if(!year.isEmpty())bits.add(year);
        String runtime=m.optString("runtime","");
        if(!runtime.isEmpty())bits.add(runtime);
        JSONArray genres=m.optJSONArray("genres");
        if(genres==null)genres=m.optJSONArray("genre");
        if(genres!=null)for(int j=0;j<Math.min(2,genres.length());j++)bits.add(genres.optString(j));
        meta.setText(TextUtils.join("    ·    ",bits));
        summary.setText(m.optString("description",""));
        position.setText((index+1)+"   /   "+films.size());
        h.posters.backdrop(art,m.optString("background",m.optString("poster","")));
    }
    private String id(JSONObject m){return m.optString("imdb_id",m.optString("id",""));}
    private void updateSaveButton(){
        boolean listed=saved.contains(id(films.get(current)));
        save.setText(listed?"✓":"+");
        save.setContentDescription(listed?"Remove from My List":"Add to My List");
    }
    private void toggleSave(){
        JSONObject film=films.get(current);
        String key=id(film);
        try{
            boolean add=Library.find(h,Library.LIST,key)==null;
            Library.update(h,Library.LIST,key,add?new JSONObject().put("type",type)
                .put("title",film.optString("name",key)):null);
            if(add)saved.add(key);else saved.remove(key);
            updateSaveButton();
            Toast.makeText(h,add?"Added to My List":"Removed from My List",Toast.LENGTH_SHORT).show();
        }catch(Exception ex){Toast.makeText(h,"Unable to update My List",Toast.LENGTH_SHORT).show();}
    }
    private void open(){
        JSONObject m=films.get(current);
        int selected=current;
        h.go(()->{h.returnIndex=selected;restore.run();},()->h.openTitle(id(m),type,m.optString("name",id(m))));
    }
    private View.OnFocusChangeListener wrap(View.OnFocusChangeListener previous,Trailer preview){
        return (view,focused)->{
            if(previous!=null)previous.onFocusChange(view,focused);
            if(focused)preview.schedule(films.get(current),view);
            else preview.stop();
        };
    }
    void render(JSONArray list,Runnable more)throws Exception{
        for(int i=0;i<list.length()&&films.size()<80;i++){
            JSONObject m=list.optJSONObject(i);
            if(m!=null&&id(m).matches("tt[0-9]{7,12}"))films.add(m);
        }
        if(films.isEmpty()){h.status.setText("No IMDb titles here. Choose another collection.");return;}
        boolean inMenu=h.sidebar.hasFocus();
        LinearLayout stage=h.stage;stage.removeAllViews();stage.setVisibility(View.VISIBLE);h.scroll.setVisibility(View.GONE);
        int height=h.getResources().getConfiguration().screenHeightDp;
        int maxHeight=Math.max(110,height-315);
        int railHeight=Math.min(maxHeight,h.posterSize(148));
        FrameLayout frame=new FrameLayout(h);
        stage.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
        frame.setBackground(new GradientDrawable(GradientDrawable.Orientation.BL_TR,new int[]{BG,0xff273549,0xff765842}));
        art=new ImageView(h);art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        FrameLayout media=new FrameLayout(h);frame.addView(media);
        media.addView(art,new FrameLayout.LayoutParams(-1,-1));
        shade(frame,GradientDrawable.Orientation.LEFT_RIGHT,h.surface(),0xf5090d15,0xb8090d15,0x40090d15,0x08090d15);
        shade(frame,GradientDrawable.Orientation.BOTTOM_TOP,h.surface(),0x95090d15,0x09090d15,0x00090d15,0x28090d15);
        View dim=new View(h);
        dim.setBackgroundColor(Color.BLACK);
        dim.setAlpha(0f);
        frame.addView(dim,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout details=h.line(false);
        details.setPadding(h.dp(30),h.dp(15),0,h.dp(6));
        details.setGravity(Gravity.CENTER_VERTICAL);
        int width=h.getResources().getConfiguration().screenWidthDp;
        frame.addView(details,new FrameLayout.LayoutParams(h.dp((int)(width*.48f)),-1));
        TextView tag=label(type.equals("movie")?"M O V I E S":"T V   S E R I E S",11,GOLD,1);
        tag.setTypeface(Typeface.DEFAULT_BOLD);details.addView(tag);
        title=label("",34,WHITE,2);title.setTypeface(Typeface.create("sans-serif-black",Typeface.NORMAL));
        title.setLetterSpacing(-.035f);title.setPadding(0,h.dp(7),0,h.dp(6));details.addView(title);
        meta=label("",13,GOLD,1);meta.setTypeface(Typeface.create("sans-serif-medium",0));details.addView(meta);
        summary=label("",14,0xffd5d9e2,height<500?2:3);summary.setLineSpacing(h.dp(2),1);
        summary.setPadding(0,h.dp(10),0,h.dp(8));details.addView(summary);
        LinearLayout actions=h.line(true);actions.setTranslationX(-h.dp(4));details.addView(actions);
        primary=h.button(actions,type.equals("movie")?"▶   View sources":"▶   Episodes",this::open);
        TextView all=h.button(actions,"Collections",collections);
        save=h.button(actions,"+",this::toggleSave);
        save.setMinHeight(h.dp(38));
        save.setMinWidth(h.dp(38));
        save.setGravity(Gravity.CENTER);
        try{
            JSONArray rows=Library.rows(h,Library.LIST);
            for(int i=0;i<rows.length();i++)saved.add(rows.getJSONObject(i).getString("key"));
        }catch(Exception ex){save.setVisibility(View.GONE);}
        for(TextView action:new TextView[]{primary,all,save}){
            action.setSingleLine();
            action.setPadding(h.dp(10),h.dp(8),h.dp(10),h.dp(8));
        }
        primary.setMinHeight(h.dp(38));all.setMinHeight(h.dp(38));
        LinearLayout caption=h.line(true);caption.setPadding(h.dp(30),0,h.dp(28),0);
        TextView heading=label(name,18,WHITE,1);heading.setTypeface(Typeface.DEFAULT_BOLD);
        caption.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        position=label("",12,MUTED,1);caption.addView(position);
        stage.addView(caption,new LinearLayout.LayoutParams(-1,h.dp(30)));
        HorizontalScrollView rail=new HorizontalScrollView(h);rail.setHorizontalScrollBarEnabled(false);
        rail.setClipToPadding(false);rail.setPadding(h.dp(22),0,h.dp(18),0);
        rail.setFocusable(false);
        LinearLayout strip=h.line(true);strip.setClipChildren(false);rail.addView(strip);
        stage.addView(rail,new LinearLayout.LayoutParams(-1,h.dp(railHeight+19)));
        for(int i=0;i<films.size();i++){
            final int idx=i;JSONObject m=films.get(i);
            FrameLayout card=new FrameLayout(h);card.setClipToOutline(true);
            strip.addView(card,h.posterLayout(maxHeight,8,11));
            card.setBackground(h.posterBg(PANEL));
            TextView fallback=label(m.optString("name"),13,WHITE,4);fallback.setGravity(Gravity.CENTER);
            card.addView(fallback,new FrameLayout.LayoutParams(-1,-1));
            ImageView image=new ImageView(h);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(image,new FrameLayout.LayoutParams(-1,-1));h.posters.fetch(image,m.optString("poster",""));
            if(h.posterTitles()){
                card.removeView(fallback);
                h.addPosterTitle(card,m.optString("name"));
            }
            TextView tile=label("",12,WHITE,1);tiles.add(tile);tile.setContentDescription(m.optString("name"));
            tile.setFocusableInTouchMode(true);tile.setClickable(true);
            tile.setOnLongClickListener(v->{
                if(idx!=current)return false;
                toggleSave();return true;
            });
            tile.setOnClickListener(v->{current=idx;open();});
            tile.setOnFocusChangeListener((view,focus)->{
                GradientDrawable outline=h.posterBg(focus?Color.TRANSPARENT:0x26000000);
                if(focus)h.focusRing(outline);
                view.setBackground(outline);
                h.movePoster(card,focus,true);
                if(focus)show(idx);
            });
            tile.setOnKeyListener((v,key,e)->{
                if(e.getAction()!=KeyEvent.ACTION_DOWN)return false;
                if(type.equals("movie")&&(key==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE||key==KeyEvent.KEYCODE_MEDIA_PLAY)){
                    h.go(()->{h.returnIndex=idx;restore.run();},()->h.quick(id(m),m.optString("name",id(m))));
                    return true;
                }
                if(key==KeyEvent.KEYCODE_DPAD_UP)return primary.requestFocus();
                if(key==KeyEvent.KEYCODE_DPAD_LEFT&&idx==0){h.sidebar.focusActive();return true;}
                int next=idx+(key==KeyEvent.KEYCODE_DPAD_RIGHT?1:key==KeyEvent.KEYCODE_DPAD_LEFT?-1:0);
                return next!=idx&&next>=0&&next<tiles.size()&&tiles.get(next).requestFocus();
            });
            card.addView(tile,new FrameLayout.LayoutParams(-1,-1));
        }
        if(more!=null&&films.size()>=20)h.button(strip,"Next page  →",more);
        View.OnKeyListener down=(v,k,e)->k==KeyEvent.KEYCODE_DPAD_DOWN&&e.getAction()==KeyEvent.ACTION_DOWN&&tiles.get(current).requestFocus();
        primary.setOnKeyListener(down);all.setOnKeyListener(down);save.setOnKeyListener(down);
        int originalWidth=details.getLayoutParams().width;
        Trailer preview=new Trailer(h,frame,fit->{
            boolean playing=fit!=null;
            ViewGroup.LayoutParams params=details.getLayoutParams();
            params.width=playing?fit.details:originalWidth;
            details.setLayoutParams(params);
            title.setTextSize(playing?25:title.getText().length()>32?26:34);
            summary.setMaxLines(playing||height<500?2:3);
            dim.animate().alpha(playing?1f:0f).setDuration(240).start();
        });
        preview.background(media);
        h.trailer=preview;
        for(TextView tile:tiles)tile.setOnFocusChangeListener(wrap(tile.getOnFocusChangeListener(),preview));
        primary.setOnFocusChangeListener(wrap(primary.getOnFocusChangeListener(),preview));
        int selected=Math.min(Math.max(0,h.returnIndex),films.size()-1);
        boolean returning=h.returnIndex>=0;h.returnIndex=-1;
        show(selected);
        if(returning)tiles.get(selected).requestFocus();
        else if(!inMenu)primary.requestFocus();
    }
}
