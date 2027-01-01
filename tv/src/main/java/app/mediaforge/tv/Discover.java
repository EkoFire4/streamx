package app.mediaforge.tv;

import android.app.AlertDialog;
import android.content.Context;
import android.net.Uri;
import android.view.View;
import android.widget.*;
import java.util.*;
import org.json.*;
import static app.mediaforge.tv.Home.*;

/** Browse rich catalogue pages or filter lightweight title-search results. */
final class Discover {
    static final String[] GENRES={"Any genre","Action","Adventure","Animation","Biography","Comedy",
        "Crime","Documentary","Drama","Family","Fantasy","History","Horror","Mystery","Romance",
        "Sci-Fi","Sport","Thriller","War","Western","Reality-TV","Talk-Show","Game-Show"};
    static final String[] ORDER={"Catalogue order","Newest first","Oldest first","Title A–Z","Highest rated"};
    final Home h;
    final boolean browse;
    String query="",type="movie";
    int genre,year,rating,sort;
    EditText input;

    Discover(Home h,boolean browse){this.h=h;this.browse=browse;if(!browse)type="both";}
    static String historyKey(){return Profiles.shelf(Profiles.active,"recent-searches");}
    static JSONArray recent(Context c)throws Exception{
        String data=Vault.read(c,historyKey());
        return data==null?new JSONArray():new JSONArray(data);
    }
    static void remember(Context c,String type,String q,boolean remove)throws Exception{
        JSONArray old=recent(c),next=new JSONArray();
        if(!remove)next.put(new JSONObject().put("type",type).put("q",q));
        for(int i=0;i<old.length()&&next.length()<10;i++){
            JSONObject row=old.getJSONObject(i);
            if(!q.equalsIgnoreCase(row.getString("q"))||!type.equals(row.getString("type")))next.put(row);
        }
        Vault.save(c,historyKey(),next.length()==0?null:next.toString());
    }
    static boolean safe(String text){
        return !text.isEmpty()&&text.length()<=120&&!text.matches("(?is).*(://|manifest\\.json|[?&][^ ]+=|token=|api[_-]?key=|[a-z0-9_-]{32,}).*");
    }
    static String phrase(List<String> words){
        if(words==null||words.isEmpty()||words.get(0)==null)return null;
        String text=words.get(0).trim();
        return safe(text)?text:null;
    }
    static int genreIndex(String label,String type){
        for(int i=1;i<("movie".equals(type)?20:GENRES.length);i++)
            if(GENRES[i].equalsIgnoreCase(label))return i;
        return 0;
    }
    boolean fromDetails;
    void fromTitle(String kind,String value){
        fromDetails=true;type=kind;
        if(browse)genre=genreIndex(value,type);
        else query=value;
        request(0);
    }
    interface Choice {void accept(int index);}
    private void pick(String title,String[] options,int selected,Choice change){
        View focus=h.getCurrentFocus();
        int index=h.content.indexOfChild(focus);
        if(input!=null)query=input.getText().toString();
        new AlertDialog.Builder(h).setTitle(title).setSingleChoiceItems(options,selected,(d,i)->{
            d.dismiss();change.accept(i);show();
            if(index>=0&&index<h.content.getChildCount())h.content.getChildAt(index).requestFocus();
        }).show();
    }
    static String label(String category){
        return category.equals("both")?"Movies & Series":category.equals("movie")?"Movies":"Series";
    }
    String kind(){return label(type);}
    void show(){
        h.sidebar.select(browse?7:2);
        h.screen(browse?"Discover":"Search",browse?"Browse Cinemeta by genre, premiere year and IMDb rating.":
            "Enter a title, actor, IMDb ID or episode ID. The last 10 searches are saved for this profile.");
        if(!browse){
            input=h.input("Movie, series, actor or IMDb ID",false);
            h.button(h.content,"Voice input   ·   Use device speech service",()->h.dictate(input));
            input.setText(query);input.setSelection(query.length());
            input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
            input.setOnEditorActionListener((v,action,event)->{
                if(action!=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH)return false;
                submit();return true;
            });
        }
        String[] types=browse?new String[]{"movie","series"}:new String[]{"both","movie","series"};
        String[] labels=new String[types.length];
        for(int i=0;i<types.length;i++)labels[i]=label(types[i]);
        TextView media=h.button(h.content,"Type   ·   "+kind(),()->pick("Type",labels,
            Arrays.asList(types).indexOf(type),i->{
                type=types[i];
                if(type.equals("movie")&&genre>19)genre=0;
                if(browse&&type.equals("series")&&year<1960)year=0;
            }));
        if(browse)h.button(h.content,"Genre   ·   "+GENRES[genre],()->pick("Genre",
            type.equals("movie")?Arrays.copyOf(GENRES,20):GENRES,genre,i->genre=i));
        h.button(h.content,"Release year   ·   "+(year==0?"Any year":year),()->{
            int current=Calendar.getInstance().get(Calendar.YEAR);
            int oldest=browse?(type.equals("movie")?1920:1960):1899;
            String[] years=new String[current-oldest+2];years[0]="Any year";
            for(int i=1;i<years.length;i++)years[i]=String.valueOf(current-i+1);
            pick("Release year",years,year==0?0:current-year+1,i->year=i==0?0:current-i+1);
        });
        if(browse)h.button(h.content,"IMDb rating   ·   "+(rating==0?"Any rating":(rating+4)+"+"),()->
            pick("Minimum IMDb rating",new String[]{"Any rating","5+","6+","7+","8+","9+"},rating,i->rating=i));
        h.button(h.content,"Sort   ·   "+ORDER[sort],()->pick("Sort results",browse?ORDER:Arrays.copyOf(ORDER,4),sort,i->sort=i));
        h.button(h.content,browse?"Show titles":"Search "+kind(),this::submit);
        h.button(h.content,"Reset filters",()->{genre=year=rating=sort=0;if(!browse)query=input.getText().toString();show();});
        if(browse)media.requestFocus();
        else{history();input.requestFocus();}
    }
    private void history(){
        try{
            JSONArray entries=recent(h);
            if(entries.length()==0)return;
            h.content.addView(h.text("Recent searches",18,GOLD));
            for(int i=0;i<entries.length();i++){
                JSONObject entry=entries.getJSONObject(i);
                String text=entry.getString("q"),category=entry.getString("type");
                LinearLayout row=h.line(true);h.content.addView(row);
                TextView item=h.button(row,text+"   ·   "+label(category),()->{
                    type=category;query=text;input.setText(text);submit();
                });
                item.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
                h.button(row,"Remove",()->{
                    try{remember(h,category,text,true);show();}catch(Exception e){h.problem(e);}
                });
            }
            h.button(h.content,"Clear searches",()->new AlertDialog.Builder(h).setTitle("Clear searches for this profile?")
                .setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,i)->{
                    try{Vault.save(h,historyKey(),null);query="";show();}catch(Exception e){h.problem(e);}
                }).show());
        }catch(Exception e){h.problem(e);}
    }
    void submit(){
        if(!browse){
            query=input.getText().toString().trim();
            if(!safe(query)){h.status.setText("Enter a title or IMDb ID. Keep private links and keys out of search.");return;}
            if(Rules.id(query)&&query.contains(":"))type="series";
            if(Rules.id(query)&&type.equals("both")){
                new AlertDialog.Builder(h).setTitle("Open IMDb ID as").setItems(new String[]{"Movie","Series"},
                    (dialog,index)->{type=index==0?"movie":"series";submit();}).show();
                return;
            }
            try{remember(h,type,query,false);}catch(Exception e){h.problem(e);return;}
            if(Rules.id(query)){h.go(this::show,()->h.openTitle(query,type,query));return;}
        }
        h.go(this::show,()->request(0));
    }
    String url(int skip){
        String base=Api.META+"/catalog/"+type+"/";
        if(!browse)return base+"top/search="+Uri.encode(query)+".json";
        String path=year!=0?"year/genre="+year:(sort==4?"imdbRating":"top")+(genre==0?"":"/genre="+Uri.encode(GENRES[genre]));
        if(skip>0)path+=(path.contains("/")?"&":"/")+"skip="+skip;
        return base+path+".json";
    }
    static int released(JSONObject item){
        String label=item.optString("releaseInfo",item.optString("year",""));
        return label.matches("[0-9]{4}.*")?Integer.parseInt(label.substring(0,4)):0;
    }
    JSONArray filter(JSONArray rows){
        List<JSONObject> out=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);if(row==null)continue;
            String id=row.optString("imdb_id",row.optString("id"));
            if(!id.matches("tt[0-9]{7,12}")||year!=0&&released(row)!=year)continue;
            if(rating>0&&!(row.optDouble("imdbRating",0)>=rating+4))continue;
            if(genre!=0){
                JSONArray tags=row.optJSONArray("genres");if(tags==null)tags=row.optJSONArray("genre");
                boolean found=false;
                if(tags!=null)for(int j=0;j<tags.length();j++)if(GENRES[genre].equalsIgnoreCase(tags.optString(j)))found=true;
                if(!found)continue;
            }
            if(seen.add(id))out.add(row);
        }
        if(sort!=0)Collections.sort(out,(a,b)->{
            if(sort==3)return a.optString("name").compareToIgnoreCase(b.optString("name"));
            if(sort==4)return Double.compare(b.optDouble("imdbRating",0),a.optDouble("imdbRating",0));
            int x=released(a),y=released(b);
            if(x==0||y==0)return x==y?0:x==0?1:-1;
            return sort==1?y-x:x-y;
        });
        return new JSONArray(out);
    }
    static JSONArray combined(JSONArray movies,JSONArray series)throws JSONException{
        JSONArray result=new JSONArray();
        for(int i=0;i<Math.max(movies.length(),series.length());i++){
            JSONObject movie=movies.optJSONObject(i),show=series.optJSONObject(i);
            if(movie!=null)result.put(movie.put("type","movie"));
            if(show!=null)result.put(show.put("type","series"));
        }
        return result;
    }
    String warning="";
    private void searchBoth(){
        // Both callbacks run on the UI thread. Home ignores stale results after Back.
        JSONArray[] rows=new JSONArray[2];
        String text=query;
        for(int i=0;i<2;i++){
            int slot=i;
            h.work(()->{
                try{return Api.search(slot==0?"movie":"series",text);}
                catch(Exception e){return null;}
            },matches->{
                if(matches==null)warning=!warning.isEmpty()?"Movie and series search unavailable":
                    slot==0?"Movie search unavailable":"Series search unavailable";
                rows[slot]=matches==null?new JSONArray():matches;
                if(rows[1-slot]==null)return;
                if(!warning.isEmpty()&&rows[0].length()+rows[1].length()==0){
                    h.status.setText("No results available. "+warning+". Edit filters to retry.");
                    return;
                }
                JSONArray all=combined(rows[0],rows[1]);
                display(filter(all),0,all.length(),null);
            });
        }
    }
    void request(int skip){
        warning="";
        h.screen(kind(),"Checking Cinemeta…");
        h.button(h.content,fromDetails?"Back to title":"Edit filters",h::onBackPressed).requestFocus();
        if(type.equals("both")){searchBoth();return;}
        String path=url(skip);
        h.work(()->Api.get(path).getJSONArray("metas"),rows->display(filter(rows),skip,rows.length(),null));
    }
    void display(JSONArray list,int skip,int count,String focus)throws Exception{
        display(list,skip,count,focus,type);
    }
    private void display(JSONArray list,int skip,int count,String focus,String scope)throws Exception{
        h.screen((browse?GENRES[genre]:query)+"   ·   "+kind()+(year==0?"":"   ·   "+year)+(browse?"   ·   Page "+(skip/50+1):""),
            fromDetails&&!browse?"Related results may include titles about this person.":"Select a title");
        JSONArray visible=list;
        LinearLayout tools=h.content;
        if(type.equals("both")&&list.length()>0){
            JSONArray movies=new JSONArray(),series=new JSONArray();
            for(int i=0;i<list.length();i++){
                JSONObject row=list.getJSONObject(i);
                ("series".equals(row.optString("type"))?series:movies).put(row);
            }
            if(movies.length()>0&&series.length()>0){
                tools=h.line(true);
                h.content.addView(tools);
                String[] scopes={"both","movie","series"};
                JSONArray[] groups={list,movies,series};
                for(int i=0;i<scopes.length;i++){
                    String target=scopes[i];
                    boolean active=scope.equals(target);
                    if(active)visible=groups[i];
                    String name=target.equals("both")?"All":label(target);
                    TextView choice=h.button(tools,(active?"✓  ":"")+name+"  "+groups[i].length(),()->{
                        try{display(list,skip,count,null,target);}catch(Exception e){h.problem(e);}
                    });
                    choice.setSelected(active);
                    choice.setTextSize(13);
                    choice.setSingleLine(true);
                    if(active)choice.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                }
            }
        }
        TextView edit=h.button(tools,fromDetails?"Back to title":"Edit filters",h::onBackPressed);
        if(!warning.isEmpty())h.content.addView(h.text(warning,14,GOLD));
        if(skip>0)h.button(h.content,"←  Previous page",()->request(Math.max(0,skip-50)));
        h.titles(visible,type,selected->{
            try{display(list,skip,count,selected,scope);}catch(Exception e){h.problem(e);}
        },focus);
        if(browse&&count>=50){
            TextView next=h.button(h.content,"Next page  →",()->request(skip+count));
            if(list.length()==0)next.requestFocus();
        }else if(list.length()==0)edit.requestFocus();
        if(list.length()==0)h.status.setText(browse?"No matches on this page. Try another page or broaden your filters.":"No matches. Try another title or release year.");
    }
}
