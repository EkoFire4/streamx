package app.mediaforge.tv;

import android.app.AlertDialog;
import android.widget.*;
import android.view.*;
import android.graphics.drawable.*;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;
import androidx.media3.exoplayer.ExoPlayer;
import java.util.*;

final class PlaybackMenu {
    final Player host;
    final ExoPlayer player;
    android.app.Dialog dialog;
    PlaybackMenu(Player host,ExoPlayer player){this.host=host;this.player=player;}
    void close(){if(dialog!=null)dialog.dismiss();}
    static long remaining(long duration,long position,float speed){
        if(duration<=0||speed<=0)return -1;
        return Math.round(Math.max(0,duration-Math.max(0,position))/(double)speed);
    }
    void replay(){
        if(!player.isCurrentMediaItemSeekable()){notice("Replay unavailable for this source");return;}
        player.seekTo(Math.max(0,player.getCurrentPosition()-15000));
        player.play();
    }
    // Only cancellation walks back. A selection or lifecycle dismissal must not reopen UI.
    private void openChild(Runnable action,Runnable back){
        android.app.Dialog parent=dialog;
        action.run();
        android.app.Dialog child=dialog;
        if(child==parent||child==null||!child.isShowing())return;
        child.setOnCancelListener(d->{
            if(dialog==child&&host.menu==this&&!host.isFinishing()&&!host.isDestroyed())back.run();
        });
    }
    private void options(String title,String[] labels,Runnable... actions){
        dialog=new AlertDialog.Builder(host).setTitle(title)
            .setItems(labels,(d,i)->openChild(actions[i],()->{
                dialog=(AlertDialog)d;
                dialog.show();
                ((AlertDialog)dialog).getListView().setSelection(i);
            })).show();
    }
    private int dp(int value){return Math.round(value*host.getResources().getDisplayMetrics().density);}
    private TextView line(String text,int size,int color){
        TextView v=new TextView(host);
        v.setText(text);v.setTextColor(color);v.setTextSize(size);
        v.setSingleLine();v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return v;
    }
    private void update(TextView status,ProgressBar progress){
        long duration=player.getDuration(),position=player.getCurrentPosition();
        float speed=player.getPlaybackParameters().speed;
        long left=remaining(duration,position,speed);
        progress.setVisibility(left<0?View.GONE:View.VISIBLE);
        if(left>=0)progress.setProgress((int)(1000d*position/duration));
        String state=player.getPlaybackState()==androidx.media3.common.Player.STATE_ENDED?"Ended":
            !player.getPlayWhenReady()?"Paused":player.isPlaying()?"Playing":"Loading";
        if(left>0&&player.isPlaying()){
            state="Ends around "+android.text.format.DateFormat.getTimeFormat(host)
                .format(new Date(System.currentTimeMillis()+left));
        }
        status.setText(state+(left>0?"   ·   "+Library.clock(left)+" left":"")+"   ·   "+speed+"×");
    }
    void show(){show(0);}
    private void show(int selectedRow){
        if(host.isFinishing()||dialog!=null&&dialog.isShowing())return;
        int backups=host.recovery==null?0:host.recovery.available();
        LinkedHashMap<String,Runnable> actions=new LinkedHashMap<>();
        actions.put(player.getPlaybackState()==androidx.media3.common.Player.STATE_ENDED?"Play again":
            player.getPlayWhenReady()?"Pause":"Resume",host::togglePlayback);
        actions.put(PlaybackBar.audioLabel(player.getCurrentTracks(),false),()->tracks(C.TRACK_TYPE_AUDIO));
        actions.put(PlaybackBar.subtitleLabel(player.getCurrentTracks(),host.external.isActive(),false),()->tracks(C.TRACK_TYPE_TEXT));
        actions.put("Replay last 15 seconds",this::replay);
        actions.put("Scene bookmarks",this::scenes);
        actions.put("Intro & credits   ›",()->{
            SkipRanges skips=host.skips;
            long at=player.getCurrentPosition();
            String[] labels={skips.marking==0?"Mark intro end":"Mark intro start",
                skips.marking==1?"Mark credits end":"Mark credits start","Cancel marking","Clear both saved ranges"};
            dialog=new AlertDialog.Builder(host).setTitle("Intro & credits   ·   "+Library.clock(at))
                .setItems(labels,(d,i)->{
                    if(i==2){skips.marking=-1;return;}
                    try{skips.mark(i==3?-1:i,at);}
                    catch(Exception error){notice("Check the title and mark an end at least one second after the start.");}
                }).show();
        });
        actions.put("Playback speed   ·   "+player.getPlaybackParameters().speed+"×",this::speed);
        if(backups>0)actions.put("Next source   ·   "+backups+" available",()->{
            if(host.recovery!=null&&host.recovery.available()>0)host.recovery.next();
            else notice("No backups left");
        });
        actions.put("Seek & restart   ›",()->options("Seek & restart",
            new String[]{"Jump to percentage","Start over"},this::jump,()->{player.seekTo(0);player.play();}));
        actions.put("Picture size",this::picture);
        actions.put("Audio & sync   ›",()->options("Audio & sync",
            new String[]{"Audio sync   ·   "+audioLabel(),"Preferred audio language"},this::audioSync,this::audioPreference));
        actions.put("Subtitle settings   ›",()->options("Subtitle settings",
            new String[]{"External subtitles","Timing   ·   "+offset(),"Size","Style","Height","Preferred subtitle language"},
            ()->host.external.menu(),this::sync,()->captions(true),()->captions(false),this::captionHeight,this::subtitlePreference));
        actions.put("Sleep timer   ·   "+(host.stopAtEnd?"End of title":host.sleepMinutes()>0?host.sleepMinutes()+" min left":"Off"),this::sleepTimer);
        actions.put("Playback statistics",this::statistics);
        actions.put("TV remote guide",()->dialog=new AlertDialog.Builder(host)
            .setTitle("TV remote guide")
            .setMessage("When the controls are hidden\n\nOK    Pause or resume\nUp    Show the playback bar\nDown    Open playback options\nLeft / Right    Skip back or forward "+player.getSeekForwardIncrement()/1000+" seconds\n\nWith playback options open, Left and Right move the panel. Up and Down select a row. Tap Up at the top or Down at the bottom to wrap around. Press OK to choose. Back closes controls or asks before leaving fullscreen.")
            .setPositiveButton("Done",null).show());

        LinearLayout header=new LinearLayout(host);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(14),dp(10),dp(14),0);
        TextView name=line(host.playbackTitle(),16,Home.WHITE);
        name.setTag("panel-title");
        name.setSingleLine(false);
        name.setMaxLines(2);
        name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        name.setPadding(0,dp(5),0,dp(4));header.addView(name);
        TextView status=line("",12,Home.MUTED);status.setSingleLine(false);status.setMaxLines(2);header.addView(status);
        ProgressBar progress=new ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(Home.GOLD));
        header.addView(progress,-1,dp(16));
        update(status,progress);
        ArrayList<Runnable> commands=new ArrayList<>(actions.values());
        ArrayAdapter<String> adapter=new ArrayAdapter<String>(host,android.R.layout.simple_list_item_1,new ArrayList<>(actions.keySet())){
            @Override public View getView(int index,View recycled,ViewGroup parent){
                TextView row=line(getItem(index),14,Home.WHITE);
                row.setSingleLine(false);row.setMaxLines(2);row.setMinHeight(dp(38));row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(10),0,dp(8),0);
                int[] selected={android.R.attr.state_selected};
                int[] normal={};
                StateListDrawable bg=new StateListDrawable();
                GradientDrawable active=new GradientDrawable();
                active.setCornerRadius(dp(9));active.setColor(Home.GOLD);
                bg.addState(selected,active);bg.addState(normal,new ColorDrawable(0));
                row.setBackground(bg);
                row.setTextColor(new android.content.res.ColorStateList(new int[][]{selected,normal},new int[]{Home.BG,Home.WHITE}));
                return row;
            }
        };
        // A TV alert theme can impose a minimum content width larger than the window.
        android.app.Dialog panel=new android.app.Dialog(host);
        panel.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog=panel;
        Window window=panel.getWindow();
        window.setGravity((host.preference("panelSide",2)==1?Gravity.LEFT:Gravity.RIGHT)|Gravity.CENTER_VERTICAL);
        window.setBackgroundDrawable(new ColorDrawable(0));
        window.setDimAmount(0);
        LinearLayout card=new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable surface=new GradientDrawable();
        surface.setColor(0xf2101825);
        surface.setCornerRadius(dp(16));
        card.setBackground(surface);
        card.addView(header,-1,-2);
        ListView list=new ListView(host);
        list.setId(android.R.id.list);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent,row,index,id)->{
            host.view.setUseController(true);
            panel.dismiss();
            openChild(commands.get(index),()->show(index));
        });
        card.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        TextView position=line("1 / "+adapter.getCount(),12,Home.MUTED);
        position.setTag("panel-position");
        position.setGravity(Gravity.CENTER);
        position.setPadding(0,dp(2),0,dp(7));
        card.addView(position,-1,-2);
        list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> parent,View row,int index,long id){
                position.setText((index+1)+" / "+adapter.getCount());
            }
            public void onNothingSelected(AdapterView<?> parent){position.setText("");}
        });
        panel.setContentView(card);
        android.util.DisplayMetrics screen=host.getResources().getDisplayMetrics();
        WindowManager.LayoutParams bounds=window.getAttributes();
        bounds.x=screen.widthPixels/40;
        bounds.width=Math.min(dp(226),screen.widthPixels*22/100);
        bounds.height=Math.min(dp(410),screen.heightPixels*68/100);
        window.setAttributes(bounds);
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        panel.setOnKeyListener((d,key,event)->{
            if(event.getAction()==KeyEvent.ACTION_DOWN&&list.hasFocus()){
                int index=list.getSelectedItemPosition(),last=adapter.getCount()-1;
                boolean up=key==KeyEvent.KEYCODE_DPAD_UP;
                if((up&&index==0)||(key==KeyEvent.KEYCODE_DPAD_DOWN&&index==last)){
                    if(event.getRepeatCount()==0)list.setSelection(up?last:0);
                    return true;
                }
            }
            if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT){
                if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0){
                    boolean left=key==KeyEvent.KEYCODE_DPAD_LEFT;
                    window.setGravity((left?Gravity.LEFT:Gravity.RIGHT)|Gravity.CENTER_VERTICAL);
                    host.remember("panelSide",left?1:0);
                }
                return true;
            }
            if(key!=KeyEvent.KEYCODE_MENU)return false;
            if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)d.dismiss();
            return true;
        });
        host.view.setUseController(false);
        panel.show();
        list.setPadding(dp(7),0,dp(7),dp(8));
        list.setSelector(new ColorDrawable(0));list.setDivider(null);
        list.requestFocus();list.setSelection(Math.min(selectedRow,adapter.getCount()-1));
        Runnable refresh=new Runnable(){
            public void run(){
                if(!panel.isShowing()||dialog!=panel)return;
                update(status,progress);
                status.postDelayed(this,1000);
            }
        };
        panel.setOnDismissListener(d->{
            status.removeCallbacks(refresh);
            host.view.setUseController(true);
        });
        status.postDelayed(refresh,1000);
    }
    void markers(){
        if(host.media==null||!Rules.id(host.media))return;
        try{
            long[] times=Scenes.read(host,host.media);
            host.view.setExtraAdGroupMarkers(times,new boolean[times.length]);
        }catch(Exception e){notice("Could not load scene bookmarks.");}
    }
    private void notice(String message){Toast.makeText(host,message,Toast.LENGTH_SHORT).show();}
    private void changeScene(long at,boolean add){
        try{
            boolean changed=Scenes.change(host,host.media,at,add);
            markers();
            notice(changed?(add?"Saved scene at "+Library.clock(at):"Scene removed"):"No change to bookmarks");
        }catch(Exception e){notice(e instanceof Api.Failure?e.getMessage():"Could not update bookmarks.");}
    }
    void scenes(){
        if(host.media==null||!Rules.id(host.media)){notice("This source has no title ID.");return;}
        long[] times;
        try{times=Scenes.read(host,host.media);}catch(Exception e){notice("Could not load bookmarks.");return;}
        long at=player.getCurrentPosition();
        String[] labels=new String[times.length+1];
        labels[0]="Save scene   ·   "+Library.clock(at);
        for(int i=0;i<times.length;i++)labels[i+1]="Scene "+(i+1)+"   ·   "+Library.clock(times[i]);
        dialog=new AlertDialog.Builder(host).setTitle("Scene bookmarks   ·   "+times.length+"/50")
            .setItems(labels,(d,i)->{
                if(i==0){changeScene(at,true);return;}
                long target=times[i-1];
                dialog=new AlertDialog.Builder(host).setTitle("Scene at "+Library.clock(target))
                    .setItems(new String[]{"Jump to scene","Remove bookmark"},(panel,action)->{
                        if(action==1)changeScene(target,false);
                        else if(!player.isCurrentMediaItemSeekable()||
                            (player.getDuration()>0&&target>=player.getDuration()))notice("Scene unavailable in this version.");
                        else player.seekTo(target);
                    }).show();
            }).show();
    }
    private static final String[] AUDIO={"","en","fr","es","de","it","pt","nl","ar","hi","ja","ko","zh","tr","pl","sv","ru","ta","te","yo","ha","ig"};
    static String subtitleKey(){return Profiles.shelf(Profiles.active,"subtitleLanguage");}
    static int subtitleIndex(android.content.SharedPreferences prefs){
        int index=prefs.getInt(subtitleKey(),0);
        return index==-1?AUDIO.length:index>=0&&index<AUDIO.length?index:0;
    }
    static String[] subtitleChoices(){
        String[] choices=Arrays.copyOf(audioChoices(),AUDIO.length+1);
        choices[AUDIO.length]="Off";
        return choices;
    }
    static int subtitleValue(int index){return index==AUDIO.length?-1:index;}
    boolean subtitlesOff(){return subtitleIndex(host.getSharedPreferences("prefs",0))==AUDIO.length;}
    String subtitleLanguage(){return AUDIO[host.preference("subtitleLanguage",AUDIO.length)];}
    void applySubtitlePreference(){
        String tag=subtitleLanguage();
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT,subtitlesOff())
            .setPreferredTextLanguage(tag.isEmpty()?null:tag).build());
    }
    void subtitlePreference(){
        String[] labels=subtitleChoices();
        dialog=new AlertDialog.Builder(host).setTitle("Subtitle language for this profile")
            .setSingleChoiceItems(labels,host.preference("subtitleLanguage",labels.length),(d,i)->{
                host.remember("subtitleLanguage",subtitleValue(i));host.external.off();applySubtitlePreference();d.dismiss();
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
        AlertDialog panel=(AlertDialog)dialog;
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
    static String audioKey(){return Profiles.shelf(Profiles.active,"audioLanguage");}
    static int audioIndex(android.content.SharedPreferences prefs){
        int index=prefs.getInt(audioKey(),1);
        return index>=0&&index<AUDIO.length?index:1;
    }
    static String[] audioChoices(){
        String[] labels=new String[AUDIO.length];
        labels[0]="Automatic";
        for(int i=1;i<labels.length;i++)labels[i]=Locale.forLanguageTag(AUDIO[i]).getDisplayLanguage();
        return labels;
    }
    void applyAudioPreference(){
        int index=audioIndex(host.getSharedPreferences("prefs",0));
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .setPreferredAudioLanguage(index==0?null:AUDIO[index]).build());
    }
    void audioPreference(){
        String[] labels=audioChoices();
        dialog=new AlertDialog.Builder(host).setTitle("Preferred audio for this profile")
            .setSingleChoiceItems(labels,audioIndex(host.getSharedPreferences("prefs",0)),(d,i)->{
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
        AlertDialog panel=(AlertDialog)dialog;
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
        if(text){
            if(host.external.isActive())selected=names.size();
            names.add(host.external.isActive()?"External subtitles · Active":"External subtitles…");
        }else if(options.isEmpty()){
            Toast.makeText(host,"No supported audio tracks",Toast.LENGTH_SHORT).show();
            return;
        }
        dialog=new AlertDialog.Builder(host).setTitle(text?"Subtitles":"Audio track")
            .setSingleChoiceItems(names.toArray(new String[0]),selected,(d,i)->{
                if(text&&i==names.size()-1){
                    d.dismiss();
                    host.external.menu();
                    return;
                }
                if(text)host.external.off();
                var builder=player.getTrackSelectionParameters().buildUpon().clearOverridesOfType(type)
                    .setTrackTypeDisabled(type,text&&i==0);
                if(i>0)builder.setOverrideForType(options.get(i-1));
                player.setTrackSelectionParameters(builder.build());
                d.dismiss();
            }).show();
    }
}
