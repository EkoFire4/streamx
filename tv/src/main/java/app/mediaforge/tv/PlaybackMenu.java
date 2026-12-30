package app.mediaforge.tv;

import android.app.AlertDialog;
import android.widget.Toast;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;
import androidx.media3.exoplayer.ExoPlayer;
import java.util.*;

final class PlaybackMenu {
    final Player host;
    final ExoPlayer player;
    AlertDialog dialog;
    PlaybackMenu(Player host,ExoPlayer player){this.host=host;this.player=player;}
    void close(){if(dialog!=null)dialog.dismiss();}
    void show(){
        int backups=host.recovery==null?0:host.recovery.available();
        dialog=new AlertDialog.Builder(host).setTitle("Playback")
            .setItems(new String[]{"Audio track","Subtitles","Playback speed","Start over","Picture size","Subtitle size","Subtitle style",
                "Sleep timer   ·   "+(host.stopAtEnd?"End of title":host.sleepMinutes()>0?host.sleepMinutes()+" min left":"Off"),
                "Subtitle timing   ·   "+offset(),"Preferred audio language","Playback statistics",
                "Next source   ·   "+backups+" available","External subtitles","Preferred subtitle language","Subtitle height",
                "Audio sync   ·   "+audioLabel(),"Jump to percentage"},(d,i)->{
                if(i==15)audioSync();
                if(i==16)jump();
                if(i==12)host.external.menu();
                if(i==13)subtitlePreference();
                if(i==14)captionHeight();
                if(i==8)sync();
                if(i==9)audioPreference();
                if(i==10)statistics();
                if(i==11){
                    if(host.recovery!=null&&host.recovery.available()>0)host.recovery.next();
                    else Toast.makeText(host,"No Quick Play backups left. Choose a source from the title page.",Toast.LENGTH_LONG).show();
                }
                if(i==0)tracks(C.TRACK_TYPE_AUDIO);
                if(i==1)tracks(C.TRACK_TYPE_TEXT);
                if(i==2)speed();
                if(i==7)sleepTimer();
                if(i==5||i==6)captions(i==5);
                if(i==4)picture();
                if(i==3){player.seekTo(0);player.play();}
            }).show();
    }
    private static final String[] AUDIO={"","en","fr","es","de","it","pt","nl","ar","hi","ja","ko","zh","tr","pl","sv","ru","ta","te","yo","ha","ig"};
    String subtitleLanguage(){return AUDIO[host.preference("subtitleLanguage",AUDIO.length)];}
    void applySubtitlePreference(){
        String tag=subtitleLanguage();
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT,false)
            .setPreferredTextLanguage(tag.isEmpty()?null:tag).build());
    }
    void subtitlePreference(){
        String[] labels=new String[AUDIO.length];labels[0]="Automatic";
        for(int i=1;i<labels.length;i++)labels[i]=Locale.forLanguageTag(AUDIO[i]).getDisplayLanguage();
        dialog=new AlertDialog.Builder(host).setTitle("Subtitle language for this profile")
            .setSingleChoiceItems(labels,host.preference("subtitleLanguage",labels.length),(d,i)->{
                host.remember("subtitleLanguage",i);applySubtitlePreference();d.dismiss();
            }).show();
    }
    void captionHeight(){
        int[] sorted=Player.HEIGHTS.clone();
        Arrays.sort(sorted);
        String[] labels=new String[sorted.length];
        for(int i=0;i<sorted.length;i++)labels[i]=sorted[i]+"%"+(sorted[i]==8?"   ·   Default":"");
        int current=Player.HEIGHTS[host.preference("captionHeight",sorted.length)];
        dialog=new AlertDialog.Builder(host).setTitle("Subtitle height above bottom")
            .setSingleChoiceItems(labels,Arrays.binarySearch(sorted,current),(d,i)->{
                for(int k=0;k<sorted.length;k++)if(Player.HEIGHTS[k]==sorted[i])host.remember("captionHeight",k);
                host.applyCaptions();d.dismiss();
            }).show();
    }
    String audioLabel(){
        int ms=host.timing.audio();
        return ms==0?"Original":Math.abs(ms)+" ms "+(ms>0?"later":"earlier");
    }
    void audioSync(){
        int[] changes={-25,25,-100,100,0};
        dialog=new AlertDialog.Builder(host).setTitle("Audio sync · "+audioLabel())
            .setItems(new String[]{"25 ms earlier","25 ms later","100 ms earlier","100 ms later","Reset"},null)
            .setPositiveButton("Done",null).show();
        AlertDialog panel=dialog;
        panel.getListView().setOnItemClickListener((list,v,i,id)->{
            host.timing.audio(i==4?0:host.timing.audio()+changes[i]);
            panel.setTitle("Audio sync · "+audioLabel());
        });
    }
    void jump(){
        long duration=player.getDuration();
        if(duration<=0||!player.isCurrentMediaItemSeekable()){
            Toast.makeText(host,"Seeking unavailable for this source",Toast.LENGTH_SHORT).show();return;
        }
        String[] labels=new String[20];
        for(int i=0;i<labels.length;i++)labels[i]=(5*i)+"%   ·   "+Library.clock(duration*i/20);
        dialog=new AlertDialog.Builder(host).setTitle("Jump to")
            .setSingleChoiceItems(labels,(int)Math.min(19,player.getCurrentPosition()*20/duration),
                (d,i)->{player.seekTo(duration*i/20);d.dismiss();}).show();
    }
    void applyAudioPreference(){
        int index=host.preference("audioLanguage",AUDIO.length);
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .setPreferredAudioLanguage(index==0?null:AUDIO[index]).build());
    }
    void audioPreference(){
        String[] labels=new String[AUDIO.length];
        labels[0]="Automatic";
        for(int i=1;i<labels.length;i++)labels[i]=Locale.forLanguageTag(AUDIO[i]).getDisplayLanguage();
        dialog=new AlertDialog.Builder(host).setTitle("Preferred audio for this profile")
            .setSingleChoiceItems(labels,host.preference("audioLanguage",AUDIO.length),(d,i)->{
                host.remember("audioLanguage",i);
                applyAudioPreference();
                d.dismiss();
            }).show();
    }
    String offset(){
        int ms=host.timing.delay();
        return ms==0?"Original":Math.abs(ms)+" ms "+(ms>0?"later":"earlier");
    }
    void sync(){
        int[] changes={-100,100,-500,500,0};
        dialog=new AlertDialog.Builder(host).setTitle("Subtitle timing · "+offset())
            .setItems(new String[]{"100 ms earlier","100 ms later","500 ms earlier","500 ms later","Reset for this source"},null)
            .setPositiveButton("Done",null).show();
        AlertDialog panel=dialog;
        panel.getListView().setOnItemClickListener((list,v,i,id)->{
            host.timing.set(changes[i]==0?0:host.timing.delay()+changes[i]);
            panel.setTitle("Subtitle timing · "+offset());
        });
    }
    String report(){
        Format video=player.getVideoFormat(),audio=player.getAudioFormat();
        StringBuilder s=new StringBuilder();
        if(video!=null){
            s.append("Video   ").append(video.sampleMimeType);
            if(video.width>0&&video.height>0)s.append("   ").append(video.width).append(" × ").append(video.height);
            if(video.frameRate>0)s.append(String.format(Locale.ROOT,"   %.2f fps",video.frameRate));
            if(video.bitrate>0)s.append(String.format(Locale.ROOT,"   %.1f Mbps",video.bitrate/1000000f));
        }
        if(audio!=null){
            s.append("\nAudio   ").append(audio.sampleMimeType);
            if(audio.channelCount>0)s.append("   ").append(audio.channelCount).append(" ch");
            if(audio.language!=null)s.append("   ").append(Locale.forLanguageTag(audio.language).getDisplayLanguage());
        }
        s.append("\nBuffered ahead   ").append(Library.clock(player.getTotalBufferedDuration()));
        var counters=player.getVideoDecoderCounters();
        if(counters!=null){
            counters.ensureUpdated();
            s.append("\nFrames rendered   ").append(counters.renderedOutputBufferCount)
                .append("     Dropped   ").append(counters.droppedBufferCount);
        }
        return s.toString();
    }
    void statistics(){
        AlertDialog panel=new AlertDialog.Builder(host).setTitle("Playback statistics")
            .setMessage(report()).setPositiveButton("Close",null).show();
        dialog=panel;
        Runnable refresh=new Runnable(){
            public void run(){
                if(!panel.isShowing()||host.menu!=PlaybackMenu.this)return;
                panel.setMessage(report());
                host.view.postDelayed(this,1000);
            }
        };
        panel.setOnDismissListener(d->host.view.removeCallbacks(refresh));
        host.view.postDelayed(refresh,1000);
    }
    void sleepTimer(){
        int[] minutes={0,15,30,45,60,90,-1};
        String[] labels=new String[minutes.length];
        labels[0]="Off";
        for(int i=1;i<labels.length;i++)labels[i]=minutes[i]<0?"Stop after this title":minutes[i]+" minutes";
        dialog=new AlertDialog.Builder(host).setTitle("Sleep timer · Current title only")
            .setItems(labels,(d,i)->{
                host.sleepAfter(minutes[i]*60000L);
                Toast.makeText(host,i==0?"Sleep timer off":host.stopAtEnd?"Stops after this title":"Stops in "+labels[i]+" or at the end of this title. Auto-next off.",Toast.LENGTH_LONG).show();
            }).show();
    }
    void captions(boolean size){
        String option=size?"captionSize":"captionStyle";
        String[] choices=size?new String[]{"Default","Small","Large","Extra large"}:
            new String[]{"Default","White with outline","Yellow with outline","White on black","High contrast · Yellow on black"};
        dialog=new AlertDialog.Builder(host).setTitle(size?"Subtitle size":"Subtitle style")
            .setSingleChoiceItems(choices,host.preference(option,choices.length),(d,i)->{
                host.remember(option,i);
                host.applyCaptions();
                d.dismiss();
            }).show();
    }
    void picture(){
        String[] options={"Fit   ·   Original proportions","Zoom   ·   Crop edges","Stretch   ·   Fill screen"};
        dialog=new AlertDialog.Builder(host).setTitle("Picture size")
            .setSingleChoiceItems(options,host.preference("picture",options.length),(d,i)->{
                host.remember("picture",i);
                host.applyPicture();
                d.dismiss();
            }).show();
    }
    void speed(){
        float[] speeds={.5f,.75f,1f,1.25f,1.5f,1.75f,2f};
        String[] labels=new String[speeds.length];
        int selected=-1;
        for(int i=0;i<speeds.length;i++){
            labels[i]=speeds[i]+"×";
            if(speeds[i]==player.getPlaybackParameters().speed)selected=i;
        }
        dialog=new AlertDialog.Builder(host).setTitle("Playback speed")
            .setSingleChoiceItems(labels,selected,(d,i)->{player.setPlaybackSpeed(speeds[i]);d.dismiss();}).show();
    }
    void tracks(int type){
        boolean text=type==C.TRACK_TYPE_TEXT;
        List<String> names=new ArrayList<>();
        List<TrackSelectionOverride> options=new ArrayList<>();
        names.add(text?"Off":"Automatic");
        int selected=0;
        for(Tracks.Group group:player.getCurrentTracks().getGroups()){
            if(group.getType()!=type)continue;
            for(int i=0;i<group.length;i++){
                if(!group.isTrackSupported(i))continue;
                Format f=group.getTrackFormat(i);
                String language=f.language==null?"":Locale.forLanguageTag(f.language).getDisplayLanguage();
                String label=language.isEmpty()?"Track "+names.size():language;
                if(f.label!=null&&!f.label.equalsIgnoreCase(label))label+="   ·   "+f.label;
                if(!text&&f.channelCount>0)label+="   ·   "+f.channelCount+" ch";
                if((f.selectionFlags&C.SELECTION_FLAG_FORCED)!=0)label+="   ·   Forced";
                if(group.isTrackSelected(i))selected=names.size();
                names.add(label);
                options.add(new TrackSelectionOverride(group.getMediaTrackGroup(),i));
            }
        }
        if(options.isEmpty()){
            Toast.makeText(host,text?"No supported embedded subtitles":"No supported audio tracks",Toast.LENGTH_SHORT).show();
            return;
        }
        dialog=new AlertDialog.Builder(host).setTitle(text?"Subtitles":"Audio track")
            .setSingleChoiceItems(names.toArray(new String[0]),selected,(d,i)->{
                if(text)host.external.off();
                var builder=player.getTrackSelectionParameters().buildUpon().clearOverridesOfType(type)
                    .setTrackTypeDisabled(type,text&&i==0);
                if(i>0)builder.setOverrideForType(options.get(i-1));
                player.setTrackSelectionParameters(builder.build());
                d.dismiss();
            }).show();
    }
}
