package app.mediaforge.tv;

import android.app.Activity;
import android.os.Bundle;
import android.view.*;
import android.widget.Toast;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import androidx.media3.ui.CaptionStyleCompat;
import androidx.media3.ui.SubtitleView;
import android.net.Uri;
import org.json.JSONObject;

public final class Player extends Activity {
    private ExoPlayer engine;
    Recovery recovery;
    SubtitleTiming timing;
    ExternalCaptions external;
    PlayerView view;
    private SeekPreview preview;
    private static final int[] MODES={
        androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT,
        androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
        androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL
    };
    int preference(String option,int count){
        int value=getSharedPreferences("prefs",0).getInt(Profiles.shelf(Profiles.active,option),0);
        return value>=0&&value<count?value:0;
    }
    void remember(String option,int value){
        getSharedPreferences("prefs",0).edit().putInt(Profiles.shelf(Profiles.active,option),value).apply();
    }
    static final int[] HEIGHTS={8,16,25,35,4,6,10,12,14,18,20,22,28,30,40,45,50,60,70,80};
    void applyCaptions(){
        style(view.getSubtitleView());
        if(external!=null)style(external.overlay);
    }
    private void style(SubtitleView subtitles){
        if(subtitles==null)return;
        subtitles.setBottomPaddingFraction(HEIGHTS[preference("captionHeight",HEIGHTS.length)]/100f);
        int size=preference("captionSize",4),style=preference("captionStyle",5);
        subtitles.setApplyEmbeddedStyles(style==0);
        subtitles.setApplyEmbeddedFontSizes(size==0&&style==0);
        if(size==0)subtitles.setUserDefaultTextSize();
        else subtitles.setFractionalTextSize(new float[]{0f,.042f,.065f,.08f}[size]);
        if(style==0)subtitles.setUserDefaultStyle();
        else subtitles.setStyle(new CaptionStyleCompat(
            style==2||style==4?0xffffdf56:0xffffffff,style==4?0xff000000:style==3?0xe6000000:0,0,
            style==3?CaptionStyleCompat.EDGE_TYPE_NONE:CaptionStyleCompat.EDGE_TYPE_OUTLINE,
            0xff000000,null));
    }
    void applyPicture(){
        view.setResizeMode(MODES[preference("picture",MODES.length)]);
    }
    private long position;
    private double importedPercent;
    private String key,title;
    String playbackTitle(){return title==null?getString(R.string.app_name):title;}
    private boolean rendered,ended,smartChecked;
    String media;
    SkipRanges skips;
    PlaybackMenu menu;
    private PlaybackBar playbackBar;
    android.app.AlertDialog countdown;
    private android.os.CountDownTimer timer;
    private int generation;

    private int capturedKey=KeyEvent.KEYCODE_UNKNOWN;
    private boolean controlsVisible(){
        View transport=view.findViewById(androidx.media3.ui.R.id.exo_controller);
        return transport!=null&&transport.getVisibility()==View.VISIBLE;
    }
    private void showTransport(){
        view.setControllerAutoShow(true);
        view.showController();
        View play=view.findViewById(androidx.media3.ui.R.id.exo_play_pause);
        if(play!=null)play.requestFocus();
    }
    void togglePlayback(){
        if(engine==null)return;
        if(ended)engine.seekTo(0);
        else if(engine.getPlayWhenReady()){
            engine.pause();
            showTransport();
            return;
        }
        engine.play();
        view.hideController();
    }
    private Toast skipFeedback;
    private void skip(boolean forward){
        if(engine==null)return;
        if(skipFeedback!=null)skipFeedback.cancel();
        String message="Seeking unavailable for this source";
        if(engine.isCurrentMediaItemSeekable()){
            if(forward)engine.seekForward();
            else engine.seekBack();
            message=(forward?"Forward  ·  ":"Back  ·  ")+Library.clock(engine.getCurrentPosition());
        }
        skipFeedback=Toast.makeText(this,message,Toast.LENGTH_SHORT);
        skipFeedback.show();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        int key=event.getKeyCode();
        if(capturedKey!=KeyEvent.KEYCODE_UNKNOWN&&key==capturedKey&&event.getAction()==KeyEvent.ACTION_UP){
            capturedKey=KeyEvent.KEYCODE_UNKNOWN;
            if(!event.isCanceled()&&menu!=null&&hasWindowFocus()){
                if(key==KeyEvent.KEYCODE_DPAD_DOWN)menu.show();
                else if(key==KeyEvent.KEYCODE_DPAD_UP)showTransport();
                else if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT)
                    skip(key==KeyEvent.KEYCODE_DPAD_RIGHT);
                else togglePlayback();
            }
            return true;
        }
        if(event.getAction()==KeyEvent.ACTION_DOWN&&menu!=null&&hasWindowFocus()){
            if(event.getRepeatCount()>0&&key==capturedKey)return true;
            if(event.getRepeatCount()==0){
                capturedKey=KeyEvent.KEYCODE_UNKNOWN;
                boolean ok=key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_NUMPAD_ENTER;
                boolean horizontal=key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT;
                if((horizontal||ok||key==KeyEvent.KEYCODE_DPAD_DOWN||key==KeyEvent.KEYCODE_DPAD_UP)&&!controlsVisible()){
                    capturedKey=key;
                    return true;
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }
    @Override public void onBackPressed(){
        if(menu==null||engine==null){super.onBackPressed();return;}
        if(controlsVisible()){
            // A pending seek can finish while paused. Do not let READY reopen
            // dismissed controls and consume the next Back intended for exit.
            view.setControllerAutoShow(false);
            view.hideController();
            return;
        }
        boolean resume=engine.getPlayWhenReady()&&!ended;
        engine.pause();
        Runnable stay=()->{if(resume&&engine!=null&&!isFinishing())engine.play();};
        menu.dialog=new android.app.AlertDialog.Builder(this)
            .setTitle("Leave playback?")
            .setNegativeButton("Keep watching",(d,i)->stay.run())
            .setPositiveButton("Exit",(d,i)->finish())
            .setOnCancelListener(d->stay.run()).show();
        ((android.app.AlertDialog)menu.dialog).getButton(android.content.DialogInterface.BUTTON_NEGATIVE).requestFocus();
    }
    @Override public boolean onKeyDown(int code,KeyEvent event){
        if(code==KeyEvent.KEYCODE_MENU&&menu!=null){
            if(event.getRepeatCount()==0)menu.show();
            return true;
        }
        return super.onKeyDown(code,event);
    }
    private void cancelNext(){
        generation++;
        if(timer!=null)timer.cancel();
        if(countdown!=null)countdown.dismiss();
    }
    boolean stopAtEnd;
    private long sleepUntil;
    private final Runnable sleep=()->{
        if(engine!=null)engine.pause();
        finish();
    };
    void sleepAfter(long ms){
        stopAtEnd=ms<0;
        if(stopAtEnd)cancelNext();
        view.removeCallbacks(sleep);
        sleepUntil=ms>0?android.os.SystemClock.uptimeMillis()+ms:0;
        if(ms>0){
            cancelNext();
            view.postDelayed(sleep,ms);
        }
    }
    long sleepMinutes(){
        return Math.max(0,(sleepUntil-android.os.SystemClock.uptimeMillis()+59999)/60000);
    }
    private void checkNext(){
        if(stopAtEnd||sleepUntil!=0){finish();return;}
        if(media==null||!Rules.id(media)||!media.contains(":")||!hasWindowFocus()
            ||!getSharedPreferences("prefs",0).getBoolean("autoNext",true))return;
        int request=++generation;
        new Thread(()->{
            try{
                NextEpisode next=NextEpisode.lookup(getApplicationContext(),media,title,key.startsWith("offline-"));
                if(next!=null)runOnUiThread(()->{
                    if(request==generation&&ended&&hasWindowFocus()&&!isFinishing())offer(next);
                });
            }catch(Exception ignored){/* Keep the finished episode available for replay. */}
        },"episode-lookup").start();
    }
    private void advance(NextEpisode next,int streak){
        cancelNext();
        setResult(RESULT_OK,next.result().putExtra("streak",streak));
        finish();
    }
    void offer(NextEpisode next){
        cancelNext();
        int completed=getIntent().getIntExtra("streak",0)+1;
        String limit=getSharedPreferences("prefs",0).getString("watchLimit","Never");
        boolean ask=NextEpisode.needsConfirmation(limit,completed);
        long delay=Timing.NEXT_DELAY.millis(this);
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this)
            .setTitle(ask?"Still watching?":"Up next")
            .setMessage(ask?next.title+"\nSelect Play now to continue.":next.title+"\nStarting in "+delay/1000+" seconds")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Play now",(d,i)->advance(next,0)).create();
        countdown=dialog;
        dialog.show();
        dialog.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).requestFocus();
        if(ask)return;
        android.os.CountDownTimer clock=new android.os.CountDownTimer(delay,250){
            public void onTick(long ms){
                long seconds=(ms+999)/1000;
                dialog.setMessage(next.title+"\nStarting in "+seconds+(seconds==1?" second":" seconds"));
            }
            public void onFinish(){
                if(dialog==countdown&&dialog.isShowing()&&!isFinishing())advance(next,completed);
            }
        };
        timer=clock;
        dialog.setOnDismissListener(d->clock.cancel());
        clock.start();
    }
    @Override protected void onPause(){
        cancelNext();
        if(external!=null)external.pause();
        if(menu!=null)menu.close();
        if(skipFeedback!=null)skipFeedback.cancel();
        super.onPause();
    }
    private void checkpoint(){
        if(!rendered||engine==null)return;
        try{Library.progress(this,key,title,engine.getCurrentPosition(),engine.getDuration(),ended);}
        catch(Exception e){Toast.makeText(this,"Could not save progress",Toast.LENGTH_SHORT).show();}
    }
    private final Runnable tick=new Runnable(){
        public void run(){
            if(engine==null)return;
            if(engine.isPlaying())checkpoint();
            view.postDelayed(this,15000);
        }
    };
    public void onCreate(Bundle b){
        super.onCreate(b);
        String profile=getIntent().getStringExtra("profile");
        if(profile!=null&&(!Profiles.unlocked||!profile.equals(Profiles.active))){finish();return;}
        String job=getIntent().getStringExtra("job");
        key=job==null?getIntent().getStringExtra("media"):"offline-"+job;
        media=getIntent().getStringExtra("media");
        title=getIntent().getStringExtra("title");
        try{
            if(job!=null){
                JSONObject record=Transfers.load(this,job);
                title=record.optString("title","Offline");
                media=record.optString("media","");
            }
            JSONObject row=key==null?null:Library.find(this,Library.WATCH,key);
            if(row!=null&&b==null)importedPercent=row.optDouble("traktPercent",0);
            if(row!=null)position=Math.max(0,row.optLong("position")-Timing.REWIND.millis(this));
        }catch(Exception ignored){}
        if(b!=null)position=b.getLong("position");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        view=new PlayerView(this);
        view.setControllerAnimationEnabled(false);
        external=new ExternalCaptions(this,media);
        applyPicture();
        applyCaptions();
        setContentView(view);
        playbackBar=new PlaybackBar(this);
        view.setShowSubtitleButton(true);
        view.setShowNextButton(false);view.setShowPreviousButton(false);
        View controls=view.findViewById(androidx.media3.ui.R.id.exo_controls_background);
        if(controls!=null)controls.setBackground(new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xff090d15,0x85090d15,0,0}));
        view.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);
        android.widget.ProgressBar spinner=view.findViewById(androidx.media3.ui.R.id.exo_buffering);
        if(spinner!=null)spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Home.GOLD));
        View timeline=view.findViewById(androidx.media3.ui.R.id.exo_progress);
        if(timeline instanceof androidx.media3.ui.DefaultTimeBar){
            androidx.media3.ui.DefaultTimeBar bar=(androidx.media3.ui.DefaultTimeBar)timeline;
            bar.setBufferedColor(0x99fafafa);bar.setUnplayedColor(0x55fafafa);
            bar.setAdMarkerColor(0xff55e1cd);
            bar.setPlayedColor(Home.GOLD);
            bar.setScrubberColor(Home.GOLD);
        }
    }
    protected void onStart(){
        super.onStart();
        if(view==null){finish();return;}
        try{
            String id=getIntent().getStringExtra("job");
            Uri uri;
            if(id!=null)uri=Uri.fromFile(Transfers.file(this,Transfers.load(this,id),true));
            else{
                String url=getIntent().getStringExtra("url");
                if(!Addons.https(url))throw new IllegalArgumentException();
                uri=Uri.parse(url);
            }
            long skip=Timing.SKIP.millis(this);
            timing=new SubtitleTiming(this);
            engine=new ExoPlayer.Builder(this,timing).setMediaSourceFactory(SecureMedia.factory(this)).setSeekBackIncrementMs(skip).setSeekForwardIncrementMs(skip).build();
            if(id==null&&getSharedPreferences("prefs",0).getBoolean("bandwidthQuick",false))
                engine.addAnalyticsListener(new PlaybackBandwidth(this));
            skips=new SkipRanges(this,engine);
            menu=new PlaybackMenu(this,engine);
            menu.applyAudioPreference();
            menu.applySubtitlePreference();
            view.setPlayer(engine);view.requestFocus();
            menu.markers();
            playbackBar.start();
            View progress=view.findViewById(androidx.media3.ui.R.id.exo_progress);
            if(progress instanceof androidx.media3.ui.DefaultTimeBar)
                preview=new SeekPreview(this,(androidx.media3.ui.DefaultTimeBar)progress,id==null?null:uri.getPath());
            java.util.ArrayList<String> urls=getIntent().getStringArrayListExtra("backups");
            if(id==null&&urls!=null&&!urls.isEmpty()){
                java.util.ArrayList<MediaItem> alternatives=new java.util.ArrayList<>();
                for(String url:urls)if(Addons.https(url))alternatives.add(MediaItem.fromUri(url));
                recovery=new Recovery(engine,alternatives,new Recovery.Callback(){
                    public void switching(MediaItem next,long ms){
                        checkpoint();
                        if(preview!=null)preview.reset();
                        skips.reset();
                        rendered=false;position=ms;timing.set(0);timing.audio(0);
                        menu.close();
                        String current=next.localConfiguration.uri.toString();
                        if(!recovery.manual)Providers.failed(getIntent().getStringExtra("provider"),engine.getPlayerError());
                        int index=urls.indexOf(current);
                        java.util.ArrayList<String> providers=getIntent().getStringArrayListExtra("backupProviders");
                        String nextName=providers!=null&&index>=0&&index<providers.size()?providers.remove(index):"";
                        getIntent().putExtra("provider",nextName).putStringArrayListExtra("backupProviders",providers);
                        urls.remove(current);
                        getIntent().putExtra("url",current).putStringArrayListExtra("backups",urls);
                        Toast.makeText(Player.this,"Trying another source at "+Library.clock(ms),Toast.LENGTH_SHORT).show();
                    }
                    public void exhausted(){playbackFailed(engine.getPlayerError());}
                },Timing.STALL.millis(this),getSharedPreferences("prefs",0).getBoolean("repeatStalls",false));
            }
            engine.addListener(new androidx.media3.common.Player.Listener(){
                public void onPlayWhenReadyChanged(boolean play,int reason){
                    if(play)view.setControllerAutoShow(true);
                }
                public void onRenderedFirstFrame(){
                    rendered=true;
                    if(!smartChecked){
                        smartChecked=true;
                        SmartDownloads.start(Player.this,media,title);
                    }
                    Providers.playback(getIntent().getStringExtra("provider"),true);}
                public void onTracksChanged(androidx.media3.common.Tracks tracks){skips.chapters(tracks);}
                public void onPlaybackStateChanged(int state){
                    if(state==androidx.media3.common.Player.STATE_READY){
                        skips.ready();
                        if(TraktProgress.valid(importedPercent)&&engine.isCurrentMediaItemSeekable()&&engine.getDuration()>0){
                            long target=TraktProgress.position(importedPercent,engine.getDuration());
                            importedPercent=0;
                            engine.seekTo(Math.max(0,target-Timing.REWIND.millis(Player.this)));
                        }
                    }
                    ended=state==androidx.media3.common.Player.STATE_ENDED;
                    if(ended){checkpoint();checkNext();}else cancelNext();
                }
                public void onPlayerError(PlaybackException error){
                    if(recovery==null)playbackFailed(error);
                }
            });
            rendered=false;view.postDelayed(tick,15000);
            engine.setMediaItem(MediaItem.fromUri(uri));engine.seekTo(position);engine.prepare();engine.play();
            external.start();
        }catch(Exception e){finish();}
    }
    private void playbackFailed(PlaybackException error){
        Providers.failed(getIntent().getStringExtra("provider"),error);
        String reason=PlaybackFailure.describe(error);
        setResult(RESULT_CANCELED,new android.content.Intent().putExtra("failure",reason));
        Toast.makeText(this,reason,Toast.LENGTH_LONG).show();
        finish();
    }
    protected void onSaveInstanceState(Bundle b){b.putLong("position",engine==null?position:engine.getCurrentPosition());super.onSaveInstanceState(b);}
    @Override protected void onActivityResult(int code,int result,android.content.Intent data){
        super.onActivityResult(code,result,data);
        if(code==ExternalCaptions.PICK&&result==RESULT_OK&&data!=null&&data.getData()!=null&&external!=null)
            external.load(data.getData(),null,"Local file");
    }
    @Override protected void onDestroy(){
        if(external!=null)external.close();
        super.onDestroy();
    }
    protected void onStop(){
        if(external!=null)external.stop();
        if(recovery!=null){recovery.close();recovery=null;}
        if(view==null){super.onStop();return;}
        if(preview!=null){preview.close();preview=null;}
        if(skips!=null)skips.close();
        playbackBar.stop();
        sleepAfter(0);menu=null;view.removeCallbacks(tick);checkpoint();
        boolean finishedOffline=engine!=null&&rendered&&ended&&isFinishing();
        if(engine!=null){position=engine.getCurrentPosition();view.setPlayer(null);engine.release();engine=null;}
        if(finishedOffline){
            try{SmartDownloads.cleanup(this,getIntent().getStringExtra("job"));}
            catch(Exception e){Transfers.message="Smart cleanup failed. Check Downloads.";}
        }
        if(!isFinishing()&&getIntent().hasExtra("profile")){
            try{if(Profiles.current(this).has("pin")){Profiles.unlocked=false;finish();}}
            catch(Exception e){Profiles.unlocked=false;finish();}
        }
        super.onStop();
    }
}
