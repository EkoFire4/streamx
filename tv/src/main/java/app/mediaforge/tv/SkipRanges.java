package app.mediaforge.tv;

import android.widget.Toast;
import androidx.media3.common.Metadata;
import androidx.media3.common.Tracks;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.extractor.metadata.id3.*;
import org.json.JSONObject;
import java.util.Locale;

/** Exact title and duration only. Never infer a segment from runtime alone. */
final class SkipRanges implements Runnable {
    static final String[] LABEL={"Intro","Credits"};
    static String pref(int kind){return Profiles.shelf(Profiles.active,"autoSkip"+kind);}
    static String key(){return Profiles.shelf(Profiles.active,"skip-ranges");}
    final Player host;
    final ExoPlayer player;
    final long[] start={-1,-1},end={-1,-1};
    final boolean[] used=new boolean[2];
    final boolean[] enabled=new boolean[2];
    long pending=-1,duration=-1;
    int marking=-1;
    boolean closed;
    SkipRanges(Player host,ExoPlayer player){
        this.host=host;this.player=player;
        for(int i=0;i<2;i++)enabled[i]=host.getSharedPreferences("prefs",0).getBoolean(pref(i),false);
    }
    static int kind(ChapterFrame chapter){
        for(int j=0;j<chapter.getSubFrameCount();j++){
            Id3Frame frame=chapter.getSubFrame(j);
            if(!(frame instanceof TextInformationFrame)||!"TIT2".equals(frame.id))continue;
            String title=((TextInformationFrame)frame).values.get(0).trim().toLowerCase(Locale.ROOT);
            if(title.equals("intro")||title.equals("opening credits"))return 0;
            if(title.equals("credits")||title.equals("end credits")||title.equals("closing credits"))return 1;
        }
        return -1;
    }
    static boolean valid(long from,long to,long length){
        return from>=0&&to>from&&to<=length&&to-from>=1000&&to-from<length;
    }
    void chapters(Tracks tracks){
        if(!enabled[0]&&!enabled[1])return;
        for(Tracks.Group group:tracks.getGroups())for(int i=0;i<group.length;i++){
            if(!group.isTrackSelected(i))continue;
            Metadata data=group.getTrackFormat(i).metadata;
            if(data==null)continue;
            for(int n=0;n<data.length();n++){
                if(!(data.get(n) instanceof ChapterFrame))continue;
                ChapterFrame c=(ChapterFrame)data.get(n);
                int k=kind(c);
                if(k>=0&&start[k]<0&&c.startTimeMs>=0&&c.endTimeMs>c.startTimeMs){
                    start[k]=c.startTimeMs;end[k]=c.endTimeMs;
                }
            }
        }
    }
    private JSONObject all()throws Exception{
        String raw=Vault.read(host,key());
        return raw==null?new JSONObject():new JSONObject(raw);
    }
    private String slot(int k){return host.media+"/"+duration+"/"+k;}
    void ready(){
        if(duration>0||player.getDuration()<=0)return;
        duration=player.getDuration();
        if(host.media!=null&&Rules.id(host.media))try{
            JSONObject data=all();
            for(int i=0;i<2;i++){
                JSONObject row=data.optJSONObject(slot(i));
                if(row==null)continue;
                start[i]=row.optLong("start",-1);end[i]=row.optLong("end",-1);
            }
        }catch(Exception ignored){}
        if(enabled[0]||enabled[1])host.view.post(this);
    }
    void reset(){
        host.view.removeCallbacks(this);
        duration=-1;marking=-1;
        for(int i=0;i<2;i++){start[i]=end[i]=-1;used[i]=false;}
    }
    void close(){closed=true;reset();}
    void mark(int k,long at)throws Exception{
        if(duration<=0||duration!=player.getDuration()||host.media==null||!Rules.id(host.media)||!player.isCurrentMediaItemSeekable())
            throw new Exception();
        if(k>=0&&marking!=k){
            pending=at;marking=k;
            Toast.makeText(host,"Start marked. Return here at the end of the segment.",Toast.LENGTH_LONG).show();
            return;
        }
        JSONObject data=all();
        if(k<0){
            for(int i=0;i<2;i++)data.remove(slot(i));
        }else{
            if(!valid(pending,at,duration))throw new Exception();
            data.put(slot(k),new JSONObject().put("start",pending).put("end",at));
        }
        Vault.save(host,key(),data.length()==0?null:data.toString());
        marking=-1;
        if(k<0){
            for(int i=0;i<2;i++){start[i]=end[i]=-1;used[i]=true;}
        }else{start[k]=pending;end[k]=at;used[k]=true;}
        Toast.makeText(host,k<0?"Saved ranges cleared":"Range saved for future playback",Toast.LENGTH_SHORT).show();
    }
    public void run(){
        if(closed)return;
        if(player.isPlaying()&&host.hasWindowFocus()&&marking<0&&player.isCurrentMediaItemSeekable()
            &&!player.isPlayingAd()&&duration==player.getDuration()){
            long at=player.getCurrentPosition();
            for(int i=0;i<2;i++)if(enabled[i]&&!used[i]&&valid(start[i],end[i],duration)
                    &&at>=start[i]&&at<end[i]){
                used[i]=true;
                player.seekTo(end[i]);
                Toast.makeText(host,LABEL[i]+" skipped",Toast.LENGTH_SHORT).show();
                break;
            }
        }
        host.view.postDelayed(this,400);
    }
}
