package app.mediaforge.tv;

import android.net.Uri;
import android.os.SystemClock;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;

/** Session observations contain only provider names, timings and counts. */
final class Providers {
    static final String[] NAMES={"Automatic","TorBox","Real-Debrid","EasyDebrid","AllDebrid","Premiumize","Debrid-Link"};
    private static final Map<String,String> observations=new LinkedHashMap<>();
    // Keep only sanitised text, never the exception or its request data.
    private static final Map<String,String> lastErrors=new HashMap<>();
    private static final Map<String,Long> failures=new HashMap<>();
    private static final ExecutorService workers=Executors.newFixedThreadPool(4);

    static String provider(String name){
        for(int i=1;i<NAMES.length;i++){
            String tag=NAMES[i];
            if(name.matches("(?i)^(?:MediaForge|StreamX)\\s*·\\s*"+tag+"(?:\\s.*)?$"))return tag;
        }
        return "MediaForge";
    }
    static boolean downloadable(JSONObject item){
        return "TorBox".equals(item.optString("provider"))&&item.optLong("size")>0&&Rules.ticket(item.optString("url"));
    }
    static String addon(String base,int index){
        return "Add-on "+(index+1)+" · "+Uri.parse(base).getHost();
    }
    static synchronized void note(String name,String status){
        if(name==null||name.isEmpty())return;
        observations.put(name,status);
        if(observations.size()>50){
            String oldest=observations.keySet().iterator().next();
            observations.remove(oldest);
            lastErrors.remove(oldest);
        }
    }
    static synchronized void failed(String name,androidx.media3.common.PlaybackException error){
        if(name==null||name.isEmpty())return;
        playback(name,false);
        String time=android.text.format.DateFormat.format("HH:mm",System.currentTimeMillis()).toString();
        lastErrors.put(name,"Last failure at "+time+" · "+PlaybackFailure.describe(error));
    }
    static synchronized String lastFailure(String name){
        return lastErrors.get(name);
    }
    static synchronized void playback(String name,boolean rendered){
        if(name==null||name.isEmpty())return;
        if(rendered)failures.remove(name);
        else failures.put(name,SystemClock.elapsedRealtime()+120000);
        note(name,rendered?"First frame rendered":"Playback failed · lower priority for 2 min");
    }
    static synchronized boolean degraded(String name){
        Long until=failures.get(name);
        if(until==null)return false;
        if(until>SystemClock.elapsedRealtime())return true;
        failures.remove(name);
        return false;
    }
    static synchronized void clear(){observations.clear();failures.clear();lastErrors.clear();}
    static String displayName(String name){return name.replaceFirst("^MediaForge\\b","Ekovia");}
    static void health(Home h){
        h.screen("Provider health","Latest observations on this TV. A source count confirms discovery only.");
        synchronized(Providers.class){
            if(observations.isEmpty())h.content.addView(h.text("Play or check a title to see results here.",16,Home.WHITE));
            for(String name:observations.keySet()){
                h.content.addView(h.text(displayName(name),16,Home.GOLD));
                h.content.addView(h.text(observations.get(name),15,Home.WHITE));
                String error=lastFailure(name);
                if(error!=null)h.content.addView(h.text(error,14,Home.MUTED));
            }
        }
        h.button(h.content,"Clear observations and reset priorities",()->{clear();health(h);}).requestFocus();
    }
    static JSONArray lookup(Home h,String id,String base,int index)throws Exception{
        String name=base==null?"MediaForge":addon(base,index);
        long start=SystemClock.elapsedRealtime();
        try{
            JSONArray result=base==null?Api.sources(h,id):Addons.direct(base,id);
            Map<String,Integer> counts=new LinkedHashMap<>();
            for(int i=0;i<result.length();i++){
                JSONObject row=result.getJSONObject(i);
                if(base!=null)row.put("provider",name);
                String provider=row.optString("provider",name);
                counts.put(provider,counts.containsKey(provider)?counts.get(provider)+1:1);
            }
            note(name,result.length()+" sources · "+(SystemClock.elapsedRealtime()-start)+" ms");
            if(base==null)for(String key:counts.keySet())if(!key.equals(name))note(key,counts.get(key)+" sources");
            return result;
        }catch(Exception error){
            note(name,error instanceof Api.Failure?error.getMessage():"Connection or response error");
            throw error;
        }
    }
    static JSONArray choose(JSONArray raw,SourcePolicy policy,String preferred,boolean diverse)throws Exception{
        JSONArray ranked=policy.rank(raw);
        List<JSONObject> sorted=new ArrayList<>();
        for(int i=0;i<ranked.length();i++)sorted.add(ranked.getJSONObject(i));
        // Stable partition keeps quality, codec and size ordering within each group.
        Map<String,Integer> priority=new HashMap<>();
        for(JSONObject row:sorted){
            String name=row.optString("provider");
            priority.put(name,degraded(name)?2:name.equals(preferred)?0:1);
        }
        Collections.sort(sorted,(a,b)->Integer.compare(priority.get(a.optString("provider")),priority.get(b.optString("provider"))));
        if(!diverse)return new JSONArray(sorted);
        JSONArray result=new JSONArray();
        Set<String> used=new HashSet<>();
        List<JSONObject> repeats=new ArrayList<>();
        for(JSONObject row:sorted){
            String name=row.optString("provider");
            if(used.add(name)&&priority.get(name)!=2)result.put(row);else repeats.add(row);
        }
        for(JSONObject row:repeats)result.put(row);
        return result;
    }
    static JSONArray quick(Home h,String id,int generation,SourcePolicy policy)throws Exception{
        var prefs=h.getSharedPreferences("prefs",0);
        boolean parallel=prefs.getBoolean("allProviders",false);
        String preferred=prefs.getString("debrid",NAMES[0]);
        List<String> bases=new ArrayList<>();
        if(h.getSharedPreferences("secure",0).contains("account"))bases.add(null);
        bases.addAll(Addons.installed(h));
        if(bases.isEmpty())throw new Api.Failure("Connect Ekovia or install a stream add-on in Settings.");
        JSONArray raw=new JSONArray();
        if(!parallel){
            for(String base:bases){
                if(generation!=h.revision)throw new Api.Failure("Cancelled");
                try{
                    JSONArray list=choose(lookup(h,id,base,bases.indexOf(base)-(bases.get(0)==null?1:0)),policy,preferred,true);
                    if(list.length()>0)return list;
                }catch(Exception ignored){}
            }
        }else{
            CompletionService<JSONArray> jobs=new ExecutorCompletionService<>(workers);
            List<Future<JSONArray>> tasks=new ArrayList<>();
            try{
                for(int i=0;i<bases.size();i++){
                    String base=bases.get(i);
                    int index=i-(bases.get(0)==null?1:0);
                    tasks.add(jobs.submit(()->lookup(h,id,base,index)));
                }
                long end=SystemClock.elapsedRealtime()+40000;
                int left=tasks.size();
                while(left>0&&generation==h.revision){
                    long ms=end-SystemClock.elapsedRealtime();
                    if(ms<=0)break;
                    Future<JSONArray> task=jobs.poll(Math.min(250,ms),TimeUnit.MILLISECONDS);
                    if(task==null)continue;
                    left--;
                    try{
                        JSONArray rows=policy.rank(task.get());
                        for(int i=0;i<rows.length();i++)raw.put(rows.get(i));
                        if(rows.length()>0)end=Math.min(end,SystemClock.elapsedRealtime()+1500);
                    }catch(ExecutionException ignored){}
                }
            }finally{for(Future<?> task:tasks)task.cancel(true);}
        }
        if(raw.length()>0)return choose(raw,policy,preferred,true);
        throw new Api.Failure((policy.cap>0?"No matches within the file size limit. ":"No compatible sources. ")+"Check Provider health.");
    }
}
