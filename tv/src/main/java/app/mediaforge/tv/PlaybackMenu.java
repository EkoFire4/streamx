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
        dialog=new AlertDialog.Builder(host).setTitle("Playback")
            .setItems(new String[]{"Audio track","Subtitles","Playback speed","Start over","Picture size","Subtitle size","Subtitle style",
                "Sleep timer   ·   "+(host.sleepMinutes()>0?host.sleepMinutes()+" min left":"Off")},(d,i)->{
                if(i==0)tracks(C.TRACK_TYPE_AUDIO);
                if(i==1)tracks(C.TRACK_TYPE_TEXT);
                if(i==2)speed();
                if(i==7)sleepTimer();
                if(i==5||i==6)captions(i==5);
                if(i==4)picture();
                if(i==3){player.seekTo(0);player.play();}
            }).show();
    }
    void sleepTimer(){
        int[] minutes={0,15,30,45,60,90};
        String[] labels=new String[minutes.length];
        labels[0]="Off";
        for(int i=1;i<labels.length;i++)labels[i]=minutes[i]+" minutes";
        dialog=new AlertDialog.Builder(host).setTitle("Sleep timer · Current title only")
            .setItems(labels,(d,i)->{
                host.sleepAfter(minutes[i]*60000L);
                Toast.makeText(host,i==0?"Sleep timer off":"Stops in "+labels[i]+" or at the end of this title. Auto-next off.",Toast.LENGTH_LONG).show();
            }).show();
    }
    void captions(boolean size){
        String option=size?"captionSize":"captionStyle";
        String[] choices=size?new String[]{"Default","Small","Large","Extra large"}:
            new String[]{"Default","White with outline","Yellow with outline","White on black"};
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
                var builder=player.getTrackSelectionParameters().buildUpon().clearOverridesOfType(type)
                    .setTrackTypeDisabled(type,text&&i==0);
                if(i>0)builder.setOverrideForType(options.get(i-1));
                player.setTrackSelectionParameters(builder.build());
                d.dismiss();
            }).show();
    }
}
