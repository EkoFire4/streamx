package app.mediaforge.tv;

import java.util.*;
import org.json.*;

/** Search supplies candidates only. Check cast metadata before displaying a credit. */
final class CastCredits {
    private final Home h;
    private final String actor;
    private final Map<String,Page> pages=new HashMap<>();
    private static final class Page {
        List<String> ids;
        final JSONArray credits=new JSONArray();
        int checked,failed;
    }
    CastCredits(Home home,String actor){h=home;this.actor=actor;}

    static List<String> candidates(JSONArray rows){
        Set<String> ids=new LinkedHashSet<>();
        for(int i=0;i<rows.length();i++){
            JSONObject item=rows.optJSONObject(i);
            if(item==null)continue;
            String id=item.optString("imdb_id",item.optString("id"));
            if(id.matches("tt[0-9]{7,12}"))ids.add(id);
        }
        return new ArrayList<>(ids);
    }
    static boolean credited(JSONObject meta,String actor,String id){
        return id.equals(meta.optString("imdb_id",meta.optString("id")))
            &&ForYou.people(meta,"cast").contains(actor.trim().toLowerCase(Locale.ROOT));
    }
    void show(String type){
        Page page=pages.get(type);
        if(page==null){page=new Page();pages.put(type,page);}
        if(page.ids==null)load(type,page);else render(type,page,null);
    }
    private void load(String type,Page page){
        h.screen(actor,"Checking "+("movie".equals(type)?"movie":"series")+" cast lists…");
        int version=h.revision;
        h.work(()->{
            List<String> ids=page.ids==null?candidates(Api.search(type,actor)):page.ids;
            List<JSONObject> matches=new ArrayList<>();
            int limit=Math.min(ids.size(),page.checked+8);
            int failures=0;
            for(int i=page.checked;i<limit;i++){
                if(version!=h.revision)return (Runnable)()->{};
                String id=ids.get(i);
                try{
                    JSONObject meta=Api.get(Api.META+"/meta/"+type+"/"+id+".json").getJSONObject("meta");
                    if(credited(meta,actor,id))matches.add(new JSONObject().put("id",id)
                        .put("name",meta.optString("name",id)).put("poster",meta.optString("poster"))
                        .put("releaseInfo",meta.optString("releaseInfo",meta.optString("year"))));
                }catch(Exception unavailable){failures++;}
            }
            int errors=failures;
            return (Runnable)()->{
                page.ids=ids;page.checked=limit;page.failed+=errors;
                for(JSONObject item:matches)page.credits.put(item);
                render(type,page,null);
            };
        },Runnable::run);
    }
    private void render(String type,Page page,String focus){
        String other="movie".equals(type)?"series":"movie";
        h.screen(actor,"Cast credits");
        android.widget.LinearLayout buttons=h.line(true);
        h.content.addView(buttons);
        h.button(buttons,"movie".equals(other)?"Show movies":"Show series",()->show(other)).requestFocus();
        if(page.checked<page.ids.size())h.button(buttons,"Check more",()->load(type,page));
        h.button(buttons,"Search by name",()->h.go(()->show(type),()->new Discover(h,false).fromTitle(type,actor)));
        h.content.addView(h.text(("movie".equals(type)?"Movies":"Series")+"   ·   "+page.credits.length()
            +" cast matches   ·   "+page.checked+"/"+page.ids.size()+" checked"
            +(page.failed==0?"":"   ·   "+page.failed+" lookups failed"),16,Home.GOLD));
        try{
            if(page.credits.length()>0)h.titles(page.credits,type,id->render(type,page,id),focus);
            else h.status.setText("No matching cast credits yet. Cinemeta credits may be incomplete.");
        }catch(Exception e){h.problem(e);}
    }
}
