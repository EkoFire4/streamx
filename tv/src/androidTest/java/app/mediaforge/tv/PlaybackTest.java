package app.mediaforge.tv;

import android.content.*;
import android.view.KeyEvent;
import android.widget.ListView;
import androidx.media3.common.C;
import androidx.media3.common.Tracks;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.util.UUID;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlaybackTest {
    @Test public void offlinePreviewDecodesRealFrame()throws Exception{
        android.app.Instrumentation inst=InstrumentationRegistry.getInstrumentation();
        File file=File.createTempFile("preview",".mp4",inst.getTargetContext().getCacheDir());
        try{
            try(InputStream in=inst.getContext().getAssets().open("tracks.mp4");FileOutputStream out=new FileOutputStream(file)){
                byte[] bytes=new byte[8192];int n;
                while((n=in.read(bytes))!=-1)out.write(bytes,0,n);
            }
            android.graphics.Bitmap frame=SeekPreview.decode(file.getAbsolutePath(),500);
            assertNotNull(frame);
            assertTrue(frame.getWidth()<=320&&frame.getHeight()<=180);
        }finally{file.delete();}
    }
    @Test public void videoClockBounds(){
        SubtitleTiming t=new SubtitleTiming(InstrumentationRegistry.getInstrumentation().getTargetContext());
        t.set(200);
        t.audio(800);
        assertEquals(1500000L,t.videoPosition(1000000L));
        t.audio(-800);
        assertEquals(500000L,t.videoPosition(1000000L));
        assertEquals(200,t.delay());
        t.audio(0);
        assertEquals(1000000L,t.videoPosition(1000000L));
    }
    @Test public void episodeLimits(){
        assertFalse(NextEpisode.needsConfirmation("Never",25));
        assertFalse(NextEpisode.needsConfirmation("3 episodes",2));
        assertTrue(NextEpisode.needsConfirmation("3 episodes",3));
        assertTrue(NextEpisode.needsConfirmation("1 episode",1));
        assertTrue(NextEpisode.needsConfirmation("4 episodes",5));
    }
    @Test public void decodedSubtitleDelay()throws Exception{
        android.app.Instrumentation inst=InstrumentationRegistry.getInstrumentation();
        Context c=inst.getTargetContext();
        File file=File.createTempFile("timing",".mp4",c.getCacheDir());
        try(InputStream in=inst.getContext().getAssets().open("tracks.mp4");FileOutputStream out=new FileOutputStream(file)){
            byte[] bytes=new byte[8192];int n;
            while((n=in.read(bytes))!=-1)out.write(bytes,0,n);
        }
        androidx.media3.exoplayer.ExoPlayer[] engine=new androidx.media3.exoplayer.ExoPlayer[1];
        java.util.concurrent.CountDownLatch cue=new java.util.concurrent.CountDownLatch(1);
        long[] shown={-1};
        try{
            inst.runOnMainSync(()->{
                SubtitleTiming timing=new SubtitleTiming(c);
                timing.set(1200);
                var player=new androidx.media3.exoplayer.ExoPlayer.Builder(c,timing).build();
                engine[0]=player;
                player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                    .setPreferredTextLanguage("en").build());
                player.addListener(new androidx.media3.common.Player.Listener(){
                    @Override public void onCues(androidx.media3.common.text.CueGroup group){
                        if(shown[0]<0&&!group.cues.isEmpty()){
                            shown[0]=player.getCurrentPosition();cue.countDown();
                        }
                    }
                });
                player.setMediaItem(androidx.media3.common.MediaItem.fromUri(android.net.Uri.fromFile(file)));
                player.prepare();player.play();
            });
            assertTrue(cue.await(15,java.util.concurrent.TimeUnit.SECONDS));
            assertTrue("First cue at "+shown[0],shown[0]>=1100&&shown[0]<2600);
        }finally{
            inst.runOnMainSync(()->engine[0].release());
            file.delete();
        }
    }
    @Test public void homeOfflinePlayback()throws Exception{
        android.app.Instrumentation inst=InstrumentationRegistry.getInstrumentation();
        Context c=inst.getTargetContext();
        String id=UUID.randomUUID().toString();
        JSONObject job=new JSONObject().put("dir",c.getFilesDir().getAbsolutePath()).put("job",id)
            .put("title","Home clip").put("media","tt1234567").put("url","private-test-value");
        File file=Transfers.file(c,job,true);
        try(InputStream in=inst.getContext().getAssets().open("tracks.mp4");FileOutputStream out=new FileOutputStream(file)){
            byte[] bytes=new byte[8192];int n;
            while((n=in.read(bytes))!=-1)out.write(bytes,0,n);
        }
        android.app.Instrumentation.ActivityMonitor monitor=inst.addMonitor(Player.class.getName(),null,false);
        try{
            Vault.save(c,"job-"+id,job.put("size",file.length()+1).toString());
            assertFalse(Transfers.offlineShelf(c).toString().contains(id));
            Vault.save(c,"job-"+id,job.put("size",file.length()).toString());
            JSONArray items=Transfers.offlineShelf(c);
            assertTrue(items.toString().contains(id));
            assertFalse(items.toString().contains("private-test-value"));
            try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
                screen.onActivity(a->{
                    a.screen("Home","");a.sidebar.focusActive();
                    Landing landing=new Landing(a);landing.draw();landing.offlineRow(items);
                    android.view.View tile=a.stage.findViewWithTag("offline-"+id);
                    assertTrue(tile.requestFocus());tile.performClick();
                });
                Player player=(Player)inst.waitForMonitorWithTimeout(monitor,8000);
                assertNotNull(player);
                try{
                    assertEquals(id,player.getIntent().getStringExtra("job"));
                    assertFalse(player.getIntent().hasExtra("url"));
                    boolean[] playing={false};
                    for(int i=0;i<100&&!playing[0];i++){
                        Thread.sleep(100);
                        inst.runOnMainSync(()->playing[0]=player.menu!=null&&player.menu.player!=null
                            &&player.menu.player.getCurrentPosition()>200&&player.menu.player.getVideoSize().width>0);
                    }
                    assertTrue("Local video did not advance",playing[0]);
                }finally{inst.runOnMainSync(player::finish);inst.waitForIdleSync();}
            }
        }finally{
            inst.removeMonitor(monitor);Transfers.remove(c,id);
        }
    }

    @Test public void orderedEpisodes()throws Exception{
        JSONArray rows=new JSONArray("[{season:2,episode:1},{season:1,episode:2},{season:1,episode:1}]");
        assertEquals("tt1234567:1:2",NextEpisode.select("tt1234567:1:1","Series",rows).id);
        assertEquals("tt1234567:2:1",NextEpisode.select("tt1234567:1:2","Series",rows).id);
        assertNull(NextEpisode.select("tt1234567:2:1","Series",rows));
        assertNull(NextEpisode.select("tt1234567","Movie",rows));
        assertNull(NextEpisode.select("tt1234567:1:1","Series",new JSONArray("[{season:1,episode:3}]")));
    }
    private void choose(Player a,int index){
        ListView list=a.menu.dialog instanceof android.app.AlertDialog?((android.app.AlertDialog)a.menu.dialog).getListView():a.menu.dialog.findViewById(android.R.id.list);
        list.performItemClick(list.getChildAt(index),index,index);
    }
    private boolean selected(Player a,int type,String language){
        for(Tracks.Group g:a.menu.player.getCurrentTracks().getGroups())
            if(g.getType()==type)for(int i=0;i<g.length;i++)
                if(g.isTrackSelected(i)&&language.equals(g.getTrackFormat(i).language))return true;
        return false;
    }
    @Test public void subtitlePreferenceRoundTrip(){
        SharedPreferences prefs=InstrumentationRegistry.getInstrumentation().getTargetContext().getSharedPreferences("prefs",0);
        String key=PlaybackMenu.subtitleKey();
        boolean exists=prefs.contains(key);
        int previous=prefs.getInt(key,0);
        try{
            String[] choices=PlaybackMenu.subtitleChoices();
            for(int i=0;i<choices.length;i++){
                prefs.edit().putInt(key,PlaybackMenu.subtitleValue(i)).apply();
                assertEquals(i,PlaybackMenu.subtitleIndex(prefs));
            }
            assertEquals("Off",choices[PlaybackMenu.subtitleIndex(prefs)]);
        }finally{
            if(exists)prefs.edit().putInt(key,previous).apply();
            else prefs.edit().remove(key).apply();
        }
    }
    @Test public void subtitleStatusDistinguishesExternalAndOff(){
        assertEquals("Subtitles · Off",PlaybackBar.subtitleLabel(Tracks.EMPTY,false,true));
        assertEquals("Subtitles · EXT",PlaybackBar.subtitleLabel(Tracks.EMPTY,true,true));
        assertEquals("Subtitles · External",PlaybackBar.subtitleLabel(Tracks.EMPTY,true,false));
    }
    @Test public void audioBadgeHandlesLanguageTags(){
        assertEquals("en",PlaybackBar.languageCode("en-US"));
        assertEquals("en",PlaybackBar.languageCode("eng"));
        assertEquals("pt",PlaybackBar.languageCode("pt_BR"));
        assertEquals("",PlaybackBar.languageCode(null));
        assertEquals("",PlaybackBar.languageCode("und"));
        assertEquals("",PlaybackBar.languageCode("mul"));
        assertEquals("Audio",PlaybackBar.audioLabel(Tracks.EMPTY,true));
    }
    @Test public void barOmitsUnknownVideoDetails(){
        assertEquals("1.0×",PlaybackBar.details(-1,1f,-1));
        assertEquals("1080p   ·   1.5×   ·   2 min left",PlaybackBar.details(1080,1.5f,60001));
    }
    @Test public void playbackEstimateRespectsSpeed(){
        assertEquals(30000,PlaybackMenu.remaining(75000,15000,2f));
        assertEquals(120000,PlaybackMenu.remaining(75000,15000,.5f));
        assertEquals(-1,PlaybackMenu.remaining(C.TIME_UNSET,0,1f));
        assertEquals(0,PlaybackMenu.remaining(60000,61000,1f));
    }
    @Test public void remoteTracksAndCountdown()throws Exception{
        android.app.Instrumentation inst=InstrumentationRegistry.getInstrumentation();
        Context c=inst.getTargetContext();
        String id=UUID.randomUUID().toString();
        JSONObject job=new JSONObject().put("dir",c.getFilesDir().getAbsolutePath()).put("job",id)
            .put("title","A Long Movie Title With Several Words").put("media","tt1234567:1:2");
        File file=Transfers.file(c,job,true);
        try(InputStream in=inst.getContext().getAssets().open("tracks.mp4");FileOutputStream out=new FileOutputStream(file)){
            byte[] bytes=new byte[8192];int n;
            while((n=in.read(bytes))!=-1)out.write(bytes,0,n);
        }
        Vault.save(c,"job-"+id,job.put("size",file.length()).toString());
        SharedPreferences prefs=c.getSharedPreferences("prefs",0);
        String audioKey=PlaybackMenu.audioKey();
        String previousSkip=prefs.getString("SKIP",null);
        prefs.edit().putString("SKIP","5 s").commit();
        int previousAudio=prefs.getInt(audioKey,-1);
        prefs.edit().remove(audioKey).commit();
        try(ActivityScenario<Player> screen=ActivityScenario.launch(new Intent(c,Player.class).putExtra("job",id))){
            NextEpisode next=NextEpisode.lookup(c,"tt1234567:1:1","Test",true);
            assertEquals(id,next.job);
            assertNull(NextEpisode.lookup(c,"tt1234567:1:2","Test",true));
            java.util.concurrent.CountDownLatch ready=new java.util.concurrent.CountDownLatch(1);
            screen.onActivity(a->{
                var p=a.menu.player;
                if(p.getPlaybackState()==androidx.media3.common.Player.STATE_READY)ready.countDown();
                p.addListener(new androidx.media3.common.Player.Listener(){
                    public void onPlaybackStateChanged(int state){if(state==androidx.media3.common.Player.STATE_READY)ready.countDown();}
                });
            });
            assertTrue(ready.await(15,java.util.concurrent.TimeUnit.SECONDS));
            screen.onActivity(a->{
                a.menu.player.pause();
                assertTrue(a.menu.report().contains("video/avc"));
                assertFalse(a.menu.report().contains(id));
                assertEquals("en",a.menu.player.getTrackSelectionParameters().preferredAudioLanguages.get(0));
                assertTrue("English soundtrack selected",selected(a,C.TRACK_TYPE_AUDIO,"en"));
                assertEquals("Audio · EN",PlaybackBar.audioLabel(a.menu.player.getCurrentTracks(),true));
                a.menu.audioPreference();
                choose(a,2);
                assertEquals("fr",a.menu.player.getTrackSelectionParameters().preferredAudioLanguages.get(0));
                a.remember("audioLanguage",0);a.menu.applyAudioPreference();
                assertTrue(a.menu.player.getTrackSelectionParameters().preferredAudioLanguages.isEmpty());
                a.menu.sync();
                choose(a,3);choose(a,0);
                assertEquals(400,a.timing.delay());
                choose(a,4);
                assertEquals(0,a.timing.delay());
                a.menu.close();
                a.menu.audioSync();
                choose(a,3);choose(a,0);
                assertEquals(75,a.timing.audio());
                choose(a,4);assertEquals(0,a.timing.audio());
                a.menu.close();
                a.menu.captionHeight();
                choose(a,0);
                assertEquals(4,Player.HEIGHTS[a.preference("captionHeight",Player.HEIGHTS.length)]);
                a.remember("captionHeight",0);a.applyCaptions();
                a.menu.picture();
            });
            inst.waitForIdleSync();
            screen.onActivity(a->{
                choose(a,1);
                assertEquals(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM,a.view.getResizeMode());
                assertEquals(1,a.preference("picture",3));
                a.remember("picture",0);a.applyPicture();
                assertEquals(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT,a.view.getResizeMode());
            });
            // The picture dialog dismisses asynchronously. Sending MENU while
            // its window still owns focus can swallow the remote key.
            boolean[] focused={false};
            for(int i=0;i<100&&!focused[0];i++){
                inst.waitForIdleSync();
                screen.onActivity(a->focused[0]=a.hasWindowFocus()&&!a.menu.dialog.isShowing());
                if(!focused[0])Thread.sleep(50);
            }
            assertTrue("Player did not regain focus",focused[0]);
            screen.onActivity(a->a.view.hideController());
            boolean[] hidden={false};
            for(int i=0;i<60&&!hidden[0];i++){
                screen.onActivity(a->hidden[0]=a.view.findViewById(androidx.media3.ui.R.id.exo_controller)
                    .getVisibility()!=android.view.View.VISIBLE);
                if(!hidden[0])Thread.sleep(50);
            }
            assertTrue("Transport did not hide",hidden[0]);
            screen.onActivity(a->{
                var player=a.menu.player;
                player.seekTo(0);
                for(int key:new int[]{KeyEvent.KEYCODE_DPAD_RIGHT,KeyEvent.KEYCODE_DPAD_LEFT}){
                    a.view.hideController();
                    a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,key));
                    a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,key));
                    assertEquals(key==KeyEvent.KEYCODE_DPAD_RIGHT?5000L:0L,player.getCurrentPosition());
                    assertFalse(player.getPlayWhenReady());
                }
                a.view.hideController();
            });
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP);inst.waitForIdleSync();
            screen.onActivity(a->{
                assertTrue(a.view.isControllerFullyVisible());
                assertTrue(a.view.findViewById(androidx.media3.ui.R.id.exo_play_pause).hasFocus());
                assertFalse(a.menu.player.getPlayWhenReady());
            });
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);inst.waitForIdleSync();
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);inst.waitForIdleSync();
            screen.onActivity(a->assertTrue("OK resumes",a.menu.player.getPlayWhenReady()));
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER);inst.waitForIdleSync();
            screen.onActivity(a->{
                assertFalse("Enter pauses",a.menu.player.getPlayWhenReady());
                assertTrue(a.view.isControllerFullyVisible());
            });
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);inst.waitForIdleSync();
            screen.onActivity(a->{
                assertFalse(a.isFinishing());
                assertFalse(a.view.isControllerFullyVisible());
                assertFalse("Back must suppress auto-show while paused",a.view.getControllerAutoShow());
            });
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);inst.waitForIdleSync();
            screen.onActivity(a->{
                assertFalse(a.isFinishing());
                assertTrue("Second Back opens exit confirmation",a.menu.dialog.isShowing());
                a.menu.dialog.cancel();
            });
            inst.waitForIdleSync();
            focused[0]=false;
            for(int i=0;i<100&&!focused[0];i++){
                screen.onActivity(a->focused[0]=a.hasWindowFocus()&&!a.menu.dialog.isShowing());
                if(!focused[0])Thread.sleep(50);
            }
            assertTrue("Exit prompt did not return focus to the player",focused[0]);
            screen.onActivity(a->{assertFalse(a.menu.player.getPlayWhenReady());a.view.hideController();});
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);inst.waitForIdleSync();
            screen.onActivity(a->assertTrue("Down must open controls",a.menu.dialog.isShowing()));
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP);inst.waitForIdleSync();
            screen.onActivity(a->{
                ListView list=a.menu.dialog.findViewById(android.R.id.list);
                assertEquals("TV remote guide",list.getSelectedItem());
                android.widget.TextView counter=a.menu.dialog.getWindow().getDecorView().findViewWithTag("panel-position");
                assertEquals(list.getCount()+" / "+list.getCount(),counter.getText().toString());
                a.menu.dialog.dispatchKeyEvent(new KeyEvent(0,0,KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_DOWN,1));
                assertEquals("TV remote guide",list.getSelectedItem());
            });
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);inst.waitForIdleSync();
            screen.onActivity(a->assertTrue(a.menu.dialog instanceof android.app.AlertDialog));
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);inst.waitForIdleSync();
            screen.onActivity(a->{
                ListView restored=a.menu.dialog.findViewById(android.R.id.list);
                assertEquals("TV remote guide",restored.getSelectedItem());
                assertFalse(a.menu.player.getPlayWhenReady());
            });
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);inst.waitForIdleSync();
            screen.onActivity(a->{
                ListView list=a.menu.dialog.findViewById(android.R.id.list);
                assertEquals("Resume",list.getSelectedItem());
            });
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);inst.waitForIdleSync();
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT);inst.waitForIdleSync();
            screen.onActivity(a->{
                ListView list=a.menu.dialog.findViewById(android.R.id.list);
                assertEquals(1,list.getSelectedItemPosition());
                assertEquals(1,a.preference("panelSide",2));
                assertFalse(a.menu.player.getPlayWhenReady());
            });
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);inst.waitForIdleSync();
            focused[0]=false;
            for(int i=0;i<100&&!focused[0];i++){
                screen.onActivity(a->focused[0]=a.hasWindowFocus()&&!a.menu.dialog.isShowing());
                if(!focused[0])Thread.sleep(50);
            }
            assertTrue("Back must return to the player",focused[0]);
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_MENU);inst.waitForIdleSync();
            screen.onActivity(a->assertEquals(android.view.Gravity.LEFT,
                a.menu.dialog.getWindow().getAttributes().gravity&android.view.Gravity.HORIZONTAL_GRAVITY_MASK));
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT);inst.waitForIdleSync();
            // Moving the panel can schedule a later layout even after the input queue idles.
            boolean[] laidOut={false};
            for(int i=0;i<100&&!laidOut[0];i++){
                screen.onActivity(a->{
                    var decor=a.menu.dialog.getWindow().getDecorView();
                    laidOut[0]=decor.hasWindowFocus()&&decor.isLaidOut()&&!decor.isLayoutRequested();
                });
                if(!laidOut[0])Thread.sleep(50);
            }
            assertTrue("Playback panel did not finish layout after moving right",laidOut[0]);
            screen.onActivity(a->{
                assertTrue("Playback menu did not open",a.menu.dialog.isShowing());
                ListView panel=a.menu.dialog.findViewById(android.R.id.list);
                assertEquals("Resume",panel.getItemAtPosition(0));
                assertEquals("Replay last 15 seconds",panel.getItemAtPosition(3));
                var decor=a.menu.dialog.getWindow().getDecorView();
                var metrics=a.getResources().getDisplayMetrics();
                assertTrue(decor.getWidth()<=metrics.widthPixels*.23);
                assertTrue(decor.getHeight()<=metrics.heightPixels*.69);
                android.widget.TextView heading=decor.findViewWithTag("panel-title");
                android.graphics.Rect visible=new android.graphics.Rect();
                assertTrue(heading.getLocalVisibleRect(visible));
                assertEquals(0,visible.left);
                assertEquals(heading.getWidth(),visible.width());
                assertEquals(2,heading.getLineCount());
                assertFalse(a.view.getUseController());
                assertTrue(panel.canScrollVertically(1));
                assertEquals(android.view.Gravity.RIGHT,a.menu.dialog.getWindow().getAttributes().gravity&android.view.Gravity.HORIZONTAL_GRAVITY_MASK);
                choose(a,1);
            });
            inst.waitForIdleSync();
            screen.onActivity(a->{assertEquals(3,((android.app.AlertDialog)a.menu.dialog).getListView().getCount());choose(a,2);});
            inst.waitForIdleSync();
            screen.onActivity(a->{
                a.view.showController();
                assertTrue(a.view.findViewWithTag("bar-Controls").requestFocus());
            });
            inst.waitForIdleSync();
            for(String label:new String[]{"Replay 15s","Audio","Subtitles"}){
                inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT);
                inst.waitForIdleSync();
                screen.onActivity(a->assertTrue(label,a.view.findViewWithTag("bar-"+label).hasFocus()));
            }
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
            inst.waitForIdleSync();
            screen.onActivity(a->choose(a,1));
            boolean[] tracksReady={false};
            for(int i=0;i<100&&!tracksReady[0];i++){
                screen.onActivity(a->tracksReady[0]=selected(a,C.TRACK_TYPE_AUDIO,"fr")&&selected(a,C.TRACK_TYPE_TEXT,"en"));
                if(!tracksReady[0])Thread.sleep(50);
            }
            screen.onActivity(a->{
                assertEquals("Audio · FR",PlaybackBar.audioLabel(a.menu.player.getCurrentTracks(),true));
                assertTrue("French audio",selected(a,C.TRACK_TYPE_AUDIO,"fr"));
                assertEquals("Subtitles · EN",PlaybackBar.subtitleLabel(a.menu.player.getCurrentTracks(),false,true));
                assertEquals("Subtitles · EXT",PlaybackBar.subtitleLabel(a.menu.player.getCurrentTracks(),true,true));
                assertTrue("English subtitles",selected(a,C.TRACK_TYPE_TEXT,"en"));
                a.menu.captions(true);
            });
            inst.waitForIdleSync();
            screen.onActivity(a->{
                choose(a,3);
                assertEquals(3,a.preference("captionSize",4));
                a.menu.captions(false);
            });
            inst.waitForIdleSync();
            screen.onActivity(a->{
                choose(a,2);
                assertEquals(2,a.preference("captionStyle",4));
                assertEquals(3,a.preference("captionSize",4));
                assertTrue("Subtitle selection lost",selected(a,C.TRACK_TYPE_TEXT,"en"));
                a.remember("captionSize",0);a.remember("captionStyle",0);a.applyCaptions();
                a.menu.speed();
            });
            inst.waitForIdleSync();
            screen.onActivity(a->{choose(a,4);assertEquals(1.5f,a.menu.player.getPlaybackParameters().speed,0f);a.offer(next);});
            inst.waitForIdleSync();
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);inst.waitForIdleSync();
            screen.onActivity(a->{assertFalse(a.countdown.isShowing());assertFalse(a.isFinishing());
                a.menu.sleepTimer();
                choose(a,6);
                assertTrue(a.stopAtEnd);
                a.menu.sleepTimer();
                choose(a,2);
                assertFalse(a.stopAtEnd);
                assertEquals(30,a.sleepMinutes());
                a.sleepAfter(0);
                assertEquals(0,a.sleepMinutes());
                a.sleepAfter(100);
            });
            for(int i=0;i<50&&screen.getState()!=androidx.lifecycle.Lifecycle.State.DESTROYED;i++)Thread.sleep(100);
            assertEquals(androidx.lifecycle.Lifecycle.State.DESTROYED,screen.getState());
        }finally{
            prefs.edit().putString("SKIP",previousSkip).commit();
            if(previousAudio<0)prefs.edit().remove(audioKey).apply();
            else prefs.edit().putInt(audioKey,previousAudio).apply();
            Transfers.remove(c,id);
        }
    }
}
