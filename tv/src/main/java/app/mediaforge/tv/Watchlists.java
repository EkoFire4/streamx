package app.mediaforge.tv;

import android.app.AlertDialog;
import android.text.InputFilter;
import android.widget.*;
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
                if(remove)entries.remove(id);else entries.put(id,item);
                save();
                Toast.makeText(h,(remove?"Removed from ":"Saved to ")+n,Toast.LENGTH_SHORT).show();
            }catch(Exception e){h.problem(e);}
        }).show();
    }
    void show(){
        h.screen("Collections","Private to this profile. Add a movie or series from its title page.");
        TextView create=h.button(h.content,"+   New collection",()->edit(null,null));
        create.requestFocus();
        for(String n:names()){
            int count=lists.optJSONObject(n).length();
            h.button(h.content,n+"   ·   "+count+(count==1?" title":" titles"),()->h.go(()->{try{new Watchlists(h).show();}catch(Exception e){h.problem(e);}},()->open(n)));
        }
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
        h.screen(n,entries.length()==0?"Choose Collections on a title page to add it here.":entries.length()+" saved   ·   A–Z");
        LinearLayout tools=h.line(true);h.content.addView(tools);
        h.button(tools,"Rename",()->edit(n,null)).requestFocus();
        h.button(tools,"Delete collection",()->new AlertDialog.Builder(h).setTitle("Delete "+n+"?")
            .setMessage("Other lists and downloads will be kept.").setNegativeButton("Cancel",null)
            .setPositiveButton("Delete",(d,i)->{
                try{lists.remove(n);save();h.onBackPressed();}catch(Exception e){h.problem(e);}
            }).show());
        List<JSONObject> titles=new ArrayList<>();
        Iterator<String> keys=entries.keys();
        while(keys.hasNext())titles.add(entries.getJSONObject(keys.next()));
        Collections.sort(titles,(a,b)->a.optString("title").compareToIgnoreCase(b.optString("title")));
        for(JSONObject item:titles){
            String id=item.getString("id"),title=item.getString("title"),type=item.getString("type");
            TextView entry=h.button(h.content,("series".equals(type)?"SERIES":"MOVIE")+"   ·   "+title,
                ()->h.go(()->open(n),()->h.openTitle(id,type,title)));
            if(item==titles.get(0))entry.requestFocus();
        }
    }
}
