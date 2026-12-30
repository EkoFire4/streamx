package app.mediaforge.tv;

import android.content.Context;
import android.content.Intent;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;

final class NextEpisode {
    static final String[] LIMITS={"Never","1 episode","2 episodes","3 episodes","4 episodes"};
    static boolean needsConfirmation(String setting,int completed){
        int limit=java.util.Arrays.asList(LIMITS).indexOf(setting);
        return limit>0&&completed>=limit;
    }
    final String id,title,job;
    NextEpisode(String id,String title,String job){this.id=id;this.title=title;this.job=job;}
    Intent result(){return new Intent().putExtra("media",id).putExtra("title",title).putExtra("job",job);}

    static NextEpisode select(String current,String title,JSONArray episodes){
        if(current==null||!Rules.id(current)||!current.contains(":"))return null;
        String[] parts=current.split(":");
        int season=Integer.parseInt(parts[1]),episode=Integer.parseInt(parts[2]);
        int last=0;
        JSONObject same=null,next=null;
        for(int i=0;i<episodes.length();i++){
            JSONObject item=episodes.optJSONObject(i);
            if(item==null)continue;
            int s=item.optInt("season",-1),e=Api.episodeNumber(item);
            if(s==season){
                last=Math.max(last,e);
                if(e==episode+1)same=item;
            }else if(season>0&&s==season+1&&e==1)next=item;
        }
        JSONObject row=same!=null?same:last==episode?next:null;
        if(row==null)return null;
        int s=row.optInt("season"),e=Api.episodeNumber(row);
        String series=title==null?parts[0]:title.split(" · S[0-9]+ E[0-9]+",2)[0];
        return new NextEpisode(parts[0]+":"+s+":"+e,series+" · S"+s+" E"+e+"  "+Api.episodeName(row),null);
    }
    static NextEpisode lookup(Context c,String current,String title,boolean offline)throws Exception{
        if(!offline)return select(current,title,Api.episodes(current.split(":")[0]));
        String[] parts=current.split(":");
        String wanted=parts[0]+":"+parts[1]+":"+(Integer.parseInt(parts[2])+1);
        for(String name:c.getSharedPreferences("secure",0).getAll().keySet()){
            if(!name.startsWith("job-"))continue;
            String job=name.substring(4);
            JSONObject record=Transfers.load(c,job);
            if(!wanted.equals(record.optString("media")))continue;
            File file=Transfers.file(c,record,true);
            if(file.isFile()&&file.length()>0&&file.length()==record.optLong("size"))
                return new NextEpisode(wanted,record.optString("title",wanted),job);
        }
        return null;
    }
}
