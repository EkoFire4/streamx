package app.mediaforge.tv;

import android.app.AlertDialog;
import android.text.InputFilter;
import android.widget.*;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import java.util.*;
import org.json.*;

final class Watchlists {
    final Home h;
    final String key=Profiles.shelf(Profiles.active,"custom-watchlists");
    final JSONObject lists;
    Watchlists(Home home)throws Exception{
        h=home;
        String raw=Vault.read(h,key);
        lists=raw==null?new JSONObject():new JSONObject(raw);
    }
    List<String> names(){
        List<String> names=new ArrayList<>();
        Iterator<String> keys=lists.keys();
        while(keys.hasNext())names.add(keys.next());
        Collections.sort(names,String.CASE_INSENSITIVE_ORDER);
        return names;
    }
    void save()throws Exception{
        if(!key.equals(Profiles.shelf(Profiles.active,"custom-watchlists"))||!Profiles.unlocked)
            throw new Api.Failure("Reopen Library for this profile.");
        Vault.save(h,key,lists.length()==0?null:lists.toString());
    }
    String name(String raw,String previous,JSONObject first)throws Exception{
        String value=raw.trim();
        if(value.length()>40||!Discover.safe(value))throw new Api.Failure("Enter a short list name without links.");
        for(String n:names())if(!n.equals(previous)&&n.equalsIgnoreCase(value))throw new Api.Failure("Choose a different name.");
        if(previous==null&&lists.length()>=30)throw new Api.Failure("You already have 30 collections.");
        JSONObject entries=previous==null?new JSONObject():lists.getJSONObject(previous);
        if(first!=null)entries.put(first.getString("id"),first);
        if(previous!=null)lists.remove(previous);
        lists.put(value,entries);
        save();
        return value;
    }
    void edit(String previous,JSONObject first){
        EditText field=new EditText(h);
        field.setSingleLine();field.setHint("Collection name");
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        if(previous!=null){field.setText(previous);field.selectAll();}
        AlertDialog d=new AlertDialog.Builder(h).setTitle(previous==null?"New collection":"Rename collection")
            .setView(field).setNegativeButton("Cancel",null).setPositiveButton("Save",null).show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                String value=name(field.getText().toString(),previous,first);
                d.dismiss();
                if(first!=null)Toast.makeText(h,"Saved to "+value,Toast.LENGTH_SHORT).show();
                else if(previous==null)show();else open(value);
            }catch(Exception e){field.setError(e instanceof Api.Failure?e.getMessage():"Could not save collection.");}
        });
    }
    void pick(String id,String type,String title)throws Exception{
        JSONObject item=new JSONObject().put("id",id).put("type",type).put("title",title);
        List<String> names=names();
        String[] labels=new String[names.size()+1];labels[0]="+   New collection";
        for(int i=0;i<names.size();i++){
            String n=names.get(i);
            labels[i+1]=(lists.getJSONObject(n).has(id)?"Remove from   ·   ":"Add to   ·   ")+n;
        }
        new AlertDialog.Builder(h).setTitle("Collections").setItems(labels,(d,i)->{
            if(i==0){edit(null,item);return;}
            try{
                String n=names.get(i-1);
                JSONObject entries=lists.getJSONObject(n);
                boolean remove=entries.has(id);
                if(remove){
                    entries.remove(id);
                    if(id.equals(entries.optString("_cover")))entries.remove("_cover");
                }else entries.put(id,item);
                save();
                Toast.makeText(h,(remove?"Removed from ":"Saved to ")+n,Toast.LENGTH_SHORT).show();
            }catch(Exception e){h.problem(e);}
        }).show();
    }
    static List<JSONObject> titles(JSONObject entries){
        List<JSONObject> result=new ArrayList<>();
        Iterator<String> keys=entries.keys();
        while(keys.hasNext()){
            String id=keys.next();
            if(id.matches("tt[0-9]{7,12}")&&entries.optJSONObject(id)!=null)result.add(entries.optJSONObject(id));
        }
        Collections.sort(result,(a,b)->a.optString("title").compareToIgnoreCase(b.optString("title")));
        return result;
    }
    static boolean pinned(JSONObject entries){return entries.optBoolean("_pinned");}
    void pin(String n,boolean enabled)throws Exception{
        JSONObject entries=lists.getJSONObject(n);
        if(enabled&&!pinned(entries)){
            int count=0;
            for(String other:names())if(pinned(lists.getJSONObject(other)))count++;
            if(count>=4)throw new Api.Failure("Unpin a collection first. Home has room for four.");
        }
        entries.put("_pinned",enabled);
        save();
    }
    static String artwork(String id,boolean wide){
        if(!id.matches("tt[0-9]{7,12}"))return "";
        return "https://images.metahub.space/"+(wide?"background/medium/":"poster/small/")+id+"/img";
    }
    static JSONArray shelf(JSONObject entries)throws Exception{
        List<JSONObject> sorted=titles(entries);
        JSONObject cover=entries.optJSONObject(entries.optString("_cover"));
        if(cover!=null&&sorted.remove(cover))sorted.add(0,cover);
        JSONArray result=new JSONArray();
        for(JSONObject item:sorted){
            String id=item.getString("id");
            result.put(new JSONObject(item.toString()).put("key",id).put("poster",artwork(id,false))
                .put("background",artwork(id,true)));
            if(result.length()==16)break;
        }
        return result;
    }
    void home(Landing landing)throws Exception{
        for(String n:names()){
            JSONObject entries=lists.getJSONObject(n);
            if(pinned(entries))landing.row(n,"collection:"+n,shelf(entries),false);
        }
    }
    void cover(String n,List<JSONObject> items){
        String[] choices=new String[items.size()+1];
        choices[0]="Automatic   ·   First title A–Z";
        for(int i=0;i<items.size();i++)choices[i+1]=items.get(i).optString("title");
        new AlertDialog.Builder(h).setTitle("Collection cover").setItems(choices,(d,i)->{
            try{
                JSONObject entries=lists.getJSONObject(n);
                if(i==0)entries.remove("_cover");else entries.put("_cover",items.get(i-1).getString("id"));
                save();open(n);
            }catch(Exception e){h.problem(e);}
        }).show();
    }
    void card(String n,JSONObject entries){
        List<JSONObject> items=titles(entries);
        int count=items.size();
        FrameLayout card=new FrameLayout(h);
        card.setBackground(h.bg(Home.PANEL));card.setClipToOutline(true);
        card.setFocusableInTouchMode(true);card.setClickable(true);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,h.dp(104));
        params.setMargins(h.dp(4),h.dp(5),h.dp(4),h.dp(5));h.content.addView(card,params);
        if(count>0){
            JSONObject cover=entries.optJSONObject(entries.optString("_cover"));
            String id=(cover==null?items.get(0):cover).optString("id");
            ImageView art=new ImageView(h);art.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(art);h.posters.fetch(art,artwork(id,true));
        }
        LinearLayout copy=h.line(false);copy.setGravity(Gravity.CENTER_VERTICAL);
        copy.setPadding(h.dp(16),0,h.dp(16),0);
        copy.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{0xff101725,0xe0101725,0x25101725}));
        card.addView(copy);
        String label=(pinned(entries)?"ON HOME   ·   ":"")+count+(count==1?" TITLE":" TITLES");
        copy.addView(h.text(label,12,Home.GOLD));
        TextView title=h.text(n,21,Home.WHITE);title.setSingleLine();copy.addView(title);
        card.setContentDescription(n+"   "+label);
        card.setOnFocusChangeListener((v,f)->{
            GradientDrawable ring=h.bg(0);if(f)ring.setStroke(h.dp(3),Home.GOLD);
            card.setForeground(ring);
        });
        card.setOnClickListener(v->h.go(()->{try{new Watchlists(h).show();}catch(Exception e){h.problem(e);}},()->open(n)));
    }
    void show(){
        h.screen("Collections","Private to this profile. Add a movie or series from its title page.");
        TextView create=h.button(h.content,"+   New collection",()->edit(null,null));
        create.requestFocus();
        for(String n:names())card(n,lists.optJSONObject(n));
    }
    void open(String n){
        try{
            // A title page may have changed membership since this screen was last shown.
            Watchlists fresh=new Watchlists(h);
            fresh.render(n);
        }catch(Exception e){h.problem(e);}
    }
    void render(String n)throws Exception{
        JSONObject entries=lists.getJSONObject(n);
        List<JSONObject> titles=titles(entries);
        h.screen(n,titles.isEmpty()?"Choose Collections on a title page to add it here.":titles.size()+" saved   ·   A–Z");
        LinearLayout tools=h.line(true);h.content.addView(tools);
        h.button(tools,"Rename",()->edit(n,null)).requestFocus();
        h.button(tools,pinned(entries)?"Unpin from Home":"Pin to Home",()->{
            try{pin(n,!pinned(entries));open(n);}catch(Exception e){h.problem(e);}
        });
        if(!titles.isEmpty())h.button(tools,"Cover",()->cover(n,titles));
        h.button(tools,"Delete collection",()->new AlertDialog.Builder(h).setTitle("Delete "+n+"?")
            .setMessage("Other lists and downloads will be kept.").setNegativeButton("Cancel",null)
            .setPositiveButton("Delete",(d,i)->{
                try{lists.remove(n);save();h.onBackPressed();}catch(Exception e){h.problem(e);}
            }).show());
        for(JSONObject item:titles){
            String id=item.getString("id"),title=item.getString("title"),type=item.getString("type");
            TextView entry=h.button(h.content,("series".equals(type)?"SERIES":"MOVIE")+"   ·   "+title,
                ()->h.go(()->open(n),()->h.openTitle(id,type,title)));
            if(item==titles.get(0))entry.requestFocus();
        }
    }
}
