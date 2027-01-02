package app.mediaforge.tv;

import androidx.media3.common.Player;
import androidx.media3.datasource.FileDataSource;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.ResolvingDataSource;
import androidx.media3.datasource.HttpDataSource.HttpDataSourceException;
import androidx.media3.common.PlaybackException;
import android.view.KeyEvent;
import java.util.concurrent.atomic.AtomicBoolean;
import androidx.media3.ui.PlayerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.util.concurrent.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class LivePlaybackTest {
    @Test public void rightTogglesAndPersistsFavourite(){
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                String key=Profiles.shelf(Profiles.active,"live-playlist-stars");
                try{
                    String previous=Vault.read(h,key);
                    try{
                        Vault.save(h,key,null);
                        var rows=java.util.Collections.singletonList(new LiveList.Channel("News","UK","https://example.org/news"));
                        for(boolean expected:new boolean[]{true,false}){
                            new LiveTv(h).browse(rows,0);
                            h.content.getChildAt(3).dispatchKeyEvent(new android.view.KeyEvent(0,android.view.KeyEvent.KEYCODE_DPAD_RIGHT));
                            new LiveTv(h).browse(rows,0);
                            String label=((android.widget.TextView)h.content.getChildAt(3)).getText().toString();
                            assertEquals(expected,label.startsWith("★"));
                        }
                    }finally{Vault.save(h,key,previous);}
                }catch(Exception e){throw new AssertionError(e);}
            });
        }
    }
    @Test public void searchNarrowsAndBackRestores(){
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                LiveTv live=new LiveTv(h);
                live.browse(java.util.Arrays.asList(new LiveList.Channel("First","News","https://example.org/a"),
                    new LiveList.Channel("Second","Sport","https://example.org/b")),1);
                ((android.widget.LinearLayout)h.content.getChildAt(2)).getChildAt(2).performClick();
                ((android.widget.EditText)h.content.getChildAt(2)).setText("sport");
                h.content.getChildAt(3).performClick();
                assertEquals(4,h.content.getChildCount());
                assertTrue(((android.widget.TextView)h.content.getChildAt(3)).getText().toString().contains("Second"));
                h.onBackPressed();
                assertSame(h.content.getChildAt(4),h.content.findFocus());
            });
        }
    }
    @Test public void decodeGeneratedHls()throws Exception{decode(false,false,false);}
    @Test public void previewUsesDirectFormatForExtensionlessTransport()throws Exception{decode(false,false,false,"previewDirect");}
    @Test public void mutedGuidePreviewRenders()throws Exception{decode(false,false,false,"preview");}
    @Test public void returnToGuideAfterSwitch()throws Exception{decode(true,false,false);}
    @Test public void recallAndQuickPicker()throws Exception{decode(false,true,false);}
    @Test public void reconnectAfterNetworkFailure()throws Exception{decode(false,false,true);}
    @Test public void noRetriesForUnsupportedFormats(){
        assertFalse(LiveTv.retryable(new PlaybackException("test",null,PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED)));
        assertTrue(LiveTv.retryable(new PlaybackException("test",null,PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW)));
    }
    @Test public void remoteFormatMenuAndFrameMemory()throws Exception{decode(false,false,false,"remote");}
    @Test public void xtreamAlternateRendersFrame()throws Exception{decode(false,false,false,"alternate");}
    @Test public void upgradedHlsSegmentsRender()throws Exception{decode(false,false,false,"redirectMixed");}
    @Test public void redirectFailureKeepsStagePrivate()throws Exception{
        DataSource source=new LiveRedirect(new ResolvingDataSource(new FileDataSource.Factory().createDataSource(),spec->{
            if(spec.uri.getHost().equals("example.org"))
                throw new androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException(
                    302,"Found",null,java.util.Collections.singletonMap("Location",
                    java.util.Collections.singletonList("http://cdn.example.org:8080/private")),spec,new byte[0]);
            if(spec.uri.getPort()==8080)throw new javax.net.ssl.SSLProtocolException("secret");
            throw new java.net.ConnectException("private");
        }));
        try{
            source.open(new androidx.media3.datasource.DataSpec(android.net.Uri.parse("https://example.org/secret")));
            fail();
        }catch(IOException e){
            String report=LiveTv.diagnostic(new PlaybackException("private",e,PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED),true);
            assertTrue(report.contains("TLS failed"));
            assertTrue(report.contains("Connection refused"));
            assertFalse(report.contains("secret"));
            assertFalse(report.contains("private"));
            assertFalse(report.contains("example.org"));
        }finally{source.close();}
    }
    @Test public void redirectTlsFallbackRendersFrame()throws Exception{decode(false,false,false,"redirectTls");}
    @Test public void redirectRendersFrame()throws Exception{decode(false,false,false,"redirect");}
    @Test public void redirectAndUpdateBoundaries()throws Exception{
        String base="https://example.org/private/start";
        assertEquals("https://example.org/live",LiveRedirect.target(base,"../live"));
        assertEquals("https://cdn.example.org/live?x=1",LiveRedirect.target(base,"http://cdn.example.org:80/live?x=1"));
        for(String bad:new String[]{"file:///tmp/video","https://a:b@example.org/video","http://user@example.org:80/x",""}){
            try{LiveRedirect.target(base,bad);fail();}catch(IOException expected){}
        }
        assertTrue(Updates.feed(true).endsWith("/ekovia-beta/"));
        assertTrue(Updates.feed(false).endsWith("/tv-apk/"));
    }
    @Test public void directTransportStream()throws Exception{decode(false,false,false,"sample0.ts");}
    @Test public void extensionlessTransportStream()throws Exception{decode(false,false,false,"channel");}
    @Test public void liveLandsInGuideWithAllProviderGroups(){
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                LiveTv live=new LiveTv(h);
                live.all=new java.util.ArrayList<>();
                for(int i=0;i<85;i++)live.all.add(new LiveList.Channel("Channel "+i,"Group "+i,"https://example.org/a"));
                live.openGuide();
                assertNotNull(h.guidePreview);
                assertEquals(android.view.View.VISIBLE,h.stage.getVisibility());
                android.widget.ListView groups=findGroups(h.stage);
                assertNotNull(groups);
                assertEquals(85,groups.getCount());
                assertEquals("Group 84",groups.getItemAtPosition(84));
                h.stopGuidePreview();
            });
        }
    }
    private android.widget.ListView findGroups(android.view.View v){
        if(v instanceof android.widget.ListView)return (android.widget.ListView)v;
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup parent=(android.view.ViewGroup)v;
            for(int i=0;i<parent.getChildCount();i++){
                var result=findGroups(parent.getChildAt(i));
                if(result!=null)return result;
            }
        }
        return null;
    }
    @Test public void sportsWithoutGuide(){
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                LiveTv live=new LiveTv(h);
                live.browse(java.util.Arrays.asList(new LiveList.Channel("News","General","https://example.org/a"),
                    new LiveList.Channel("Arena","Sports","https://example.org/b")),0);
                var bar=(android.widget.LinearLayout)h.content.getChildAt(2);
                assertEquals(4,bar.getChildCount());
                assertEquals("Recent",((android.widget.TextView)bar.getChildAt(3)).getText().toString());
                new SportsHub(h,live.all,live).channels(0,()->{});
                assertEquals("Sports Hub",((android.widget.TextView)h.content.getChildAt(0)).getText().toString());
                assertEquals("Arena",((android.widget.TextView)h.content.getChildAt(3)).getText().toString());
                assertTrue(h.content.getChildAt(3).hasFocus());
            });
        }
    }
    private void decode(boolean guide,boolean picker,boolean interrupt)throws Exception{
        decode(guide,picker,interrupt,"sample.m3u8");
    }
    private void decode(boolean guide,boolean picker,boolean interrupt,String filename)throws Exception{
        AtomicBoolean offline=new AtomicBoolean(interrupt);
        AtomicBoolean failed=new AtomicBoolean();
        var inst=InstrumentationRegistry.getInstrumentation();
        var assets=inst.getContext().getAssets();
        File dir=new File(inst.getTargetContext().getCacheDir(),"live-test");
        assertTrue(dir.isDirectory()||dir.mkdirs());
        for(String file:assets.list("live")){
            try(InputStream in=assets.open("live/"+file);OutputStream out=new FileOutputStream(new File(dir,file))){
                byte[] bytes=new byte[4096];
                for(int n;(n=in.read(bytes))!=-1;)out.write(bytes,0,n);
            }
        }
        String recentKey=Profiles.shelf(Profiles.active,"live-playlist-recent");
        String previous=Vault.read(inst.getTargetContext(),recentKey);
        Vault.save(inst.getTargetContext(),recentKey,null);
        CountDownLatch frame=new CountDownLatch(1);
        CountDownLatch replay=new CountDownLatch(1);
        LiveTv[] instance=new LiveTv[1];

        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            try{
                screen.onActivity(h->{
                    String url=filename.equals("redirectMixed")?"https://example.org/mixed.m3u8":filename.equals("alternate")?"https://example.org/live/a/b/12.m3u8":filename.startsWith("redirect")?"https://example.org/start.ts":new File(dir,(filename.equals("remote")||filename.equals("preview"))?"sample.m3u8":filename).toURI().toString();
                    DataSource.Factory factory=new ResolvingDataSource.Factory(new FileDataSource.Factory(),spec->{
                        if(offline.get())throw HttpDataSourceException.createForIOException(
                            new java.net.SocketTimeoutException(),spec,HttpDataSourceException.TYPE_OPEN);
                        if(filename.equals("alternate")){
                            if(spec.uri.toString().endsWith(".m3u8"))
                                throw new androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException(
                                    302,"Found",null,java.util.Collections.emptyMap(),spec,new byte[0]);
                            if(!spec.uri.toString().equals("https://example.org/live/a/b/12.ts"))throw new IOException();
                            return spec.withUri(android.net.Uri.fromFile(new File(dir,"sample0.ts")));
                        }
                        if(filename.equals("redirectMixed")){
                            if(!"https".equals(spec.uri.getScheme()))throw new IOException();
                            return spec.withUri(android.net.Uri.fromFile(new File(dir,spec.uri.getLastPathSegment())));
                        }
                        if(filename.startsWith("redirect")){
                            if(spec.uri.getHost().equals("example.org"))
                                throw new androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException(
                                    302,"Found",null,java.util.Collections.singletonMap("location",
                                    java.util.Collections.singletonList(filename.equals("redirectTls")?"http://cdn.example.org:8080/live.ts":"http://cdn.example.org/live.ts")),spec,new byte[0]);
                            if("https://cdn.example.org:8080/live.ts".equals(spec.uri.toString()))
                                throw new IOException(new javax.net.ssl.SSLProtocolException("test"));
                            if(!"https://cdn.example.org/live.ts".equals(spec.uri.toString()))throw new IOException();
                            return spec.withUri(android.net.Uri.fromFile(new File(dir,"sample0.ts")));
                        }
                        if(filename.equals("channel")||filename.equals("previewDirect"))return spec.withUri(android.net.Uri.fromFile(new File(dir,"sample0.ts")));
                        return spec;
                    });
                    LiveTv live=new LiveTv(h,filename.startsWith("redirect")?()->new LiveRedirect(factory.createDataSource()):factory);instance[0]=live;
                    live.browse(java.util.Arrays.asList(new LiveList.Channel("One","Test",url),
                        new LiveList.Channel("Two","Test",url)),0);
                    if(filename.startsWith("preview")){
                        h.getSharedPreferences("prefs",0).edit().remove("guidePreview").apply();
                        LiveList.Channel first=live.all.get(0);
                        GuidePreview preview=new GuidePreview(h,live);
                        h.guidePreview=preview;h.content.addView(preview,h.dp(205),h.dp(116));
                        preview.select(first);
                        h.ui.postDelayed(new Runnable(){
                            public void run(){
                                if(h.guidePreview!=preview)return;
                                if(live.renderedFormats.containsKey(first)){
                                    PlayerView view=(PlayerView)preview.getChildAt(0);
                                    if(view.getPlayer()!=null&&view.getPlayer().getVolume()==0)frame.countDown();
                                }else h.ui.postDelayed(this,100);
                            }
                        },900);
                        return;
                    }
                    if(guide){
                        live.guide=new XmlGuide();
                        ((android.widget.LinearLayout)h.content.getChildAt(2)).getChildAt(0).performClick();
                    }
                    h.content.getChildAt(guide?4:3).performClick();
                    android.view.ViewGroup root=h.liveDialog.findViewById(android.R.id.content);
                    PlayerView view=(PlayerView)root.getChildAt(0);
                    view.getPlayer().addListener(new Player.Listener(){
                        @Override public void onPlayerError(PlaybackException error){
                            if(offline.compareAndSet(true,false))failed.set(true);
                        }
                        @Override public void onRenderedFirstFrame(){if(frame.getCount()==0)replay.countDown();else frame.countDown();}
                    });
                });
                assertTrue("No rendered HLS frame",frame.await(25,TimeUnit.SECONDS));
                if(filename.startsWith("preview")){
                    screen.onActivity(h->{h.stopGuidePreview();assertNull(h.guidePreview);});
                    return;
                }
                if(filename.equals("remote")){
                    inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT);
                    inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
                    inst.waitForIdleSync();
                    screen.onActivity(h->{
                        LiveTv live=instance[0];
                        assertEquals(Boolean.TRUE,live.renderedFormats.get(live.all.get(0)));
                        assertTrue(live.formatDialog.isShowing());
                        var list=live.formatDialog.getListView();
                        list.performItemClick(list.getChildAt(1),1,1);
                    });
                    assertTrue("Manual HLS did not render",replay.await(15,TimeUnit.SECONDS));
                    // A frame can render before Android transfers key focus back from the menu.
                    var focused=new java.util.concurrent.atomic.AtomicBoolean();
                    for(int i=0;i<100&&!focused.get();i++){
                        screen.onActivity(h->focused.set(h.liveDialog.getWindow().getDecorView().hasWindowFocus()));
                        if(!focused.get())Thread.sleep(30);
                    }
                    assertTrue("Player did not regain remote focus",focused.get());
                }
                if(interrupt)assertTrue("Player never reported the outage",failed.get());
                String saved=Vault.read(inst.getTargetContext(),recentKey);
                assertNotNull(saved);
                assertFalse(saved.contains(filename));
                if(picker){
                    inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT);
                    inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT);
                    inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
                    screen.onActivity(h->assertTrue(h.liveDialog.isShowing()));
                    inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT);
                    inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT);
                    inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
                    screen.onActivity(h->{
                        android.view.ViewGroup root=h.liveDialog.findViewById(android.R.id.content);
                        PlayerView view=(PlayerView)root.getChildAt(0);
                        assertTrue(view.getChildAt(view.getChildCount()-1).getContentDescription().toString().contains("Two"));
                    });
                    inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT);
                }else inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP);
                inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
                inst.waitForIdleSync();
                screen.onActivity(h->assertSame(h.content.getChildAt(guide?5:picker?3:4),h.content.findFocus()));
            }finally{screen.onActivity(h->{if(h.liveDialog!=null)h.liveDialog.dismiss();});}
        }finally{Vault.save(inst.getTargetContext(),recentKey,previous);}
    }
    @Test public void realHttpRedirectToVideo()throws Exception{
        var inst=InstrumentationRegistry.getInstrumentation();
        try(var server=new java.net.ServerSocket(0,4,java.net.InetAddress.getByName("127.0.0.1"));
            ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            server.setSoTimeout(15000);
            String base="http://127.0.0.1:"+server.getLocalPort();
            FutureTask<Void> responder=new FutureTask<>(()->{
                for(int i=0;i<2;i++){
                    try(var socket=server.accept()){
                        socket.setSoTimeout(5000);
                        var in=new BufferedReader(new InputStreamReader(socket.getInputStream()));
                        String request=in.readLine();
                        assertTrue(request.startsWith(i==0?"GET /start.ts ":"GET /video.ts "));
                        while(!in.readLine().isEmpty()){}
                        var out=socket.getOutputStream();
                        if(i==0)out.write(("HTTP/1.1 302 Found\r\nLocation: "+base+"/video.ts\r\nContent-Length: 0\r\nConnection: close\r\n\r\n").getBytes());
                        else{
                            out.write("HTTP/1.1 200 OK\r\nContent-Type: video/mp2t\r\nConnection: close\r\n\r\n".getBytes());
                            try(var sample=inst.getContext().getAssets().open("live/sample0.ts")){
                                byte[] b=new byte[4096];
                                for(int n;(n=sample.read(b))!=-1;)out.write(b,0,n);
                            }
                        }
                    }
                }
                return null;
            });
            new Thread(responder).start();
            CountDownLatch frame=new CountDownLatch(1);
            screen.onActivity(h->{
                LiveTv live=new LiveTv(h,LiveTv.playbackSource(true));
                live.browse(java.util.Collections.singletonList(new LiveList.Channel("Test","Test",base+"/start.ts")),0);
                h.content.getChildAt(3).performClick();
                android.view.ViewGroup root=h.liveDialog.findViewById(android.R.id.content);
                ((PlayerView)root.getChildAt(0)).getPlayer().addListener(new Player.Listener(){
                    @Override public void onRenderedFirstFrame(){frame.countDown();}
                });
            });
            try{
                responder.get(20,TimeUnit.SECONDS);
                assertTrue(frame.await(15,TimeUnit.SECONDS));
            }finally{screen.onActivity(h->{if(h.liveDialog!=null)h.liveDialog.dismiss();});}
        }
    }
}
