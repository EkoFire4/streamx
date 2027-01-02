package app.mediaforge.tv;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import android.content.Context;
import org.junit.Test;
import static org.junit.Assert.*;
public class TvTest {
    @Test public void trailerMetadata() throws Exception {
        assertNull(Trailer.video(new org.json.JSONObject("{trailers:[{source:'bad/link123'},{type:'Clip',source:'abcdefghijk'}]}")));
        assertEquals("abc-123_XYZ",Trailer.video(new org.json.JSONObject("{trailerStreams:[{ytId:'abc-123_XYZ'}]}")));
        assertEquals("cdx31ak4KbQ",Trailer.video(new org.json.JSONObject("{trailers:[{source:'cdx31ak4KbQ',type:'Trailer'}]}")));
    }
    @Test public void catalogueTextScalesWithoutResizingPosters(){
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(a->{
                android.content.SharedPreferences prefs=a.getSharedPreferences("prefs",0);
                String old=prefs.getString("posterTitleSize",null);
                try{
                    prefs.edit().remove("posterTitleSize").apply();
                    Home.PosterPreview preview=a.new PosterPreview();
                    android.widget.TextView original=(android.widget.TextView)preview.getChildAt(1);
                    assertEquals(12,a.posterTitleSize());
                    prefs.edit().putString("posterTitleSize","Large").apply();
                    assertEquals(14,a.posterTitleSize());
                    prefs.edit().putString("posterTitleSize","Extra large").apply();
                    preview.render();
                    android.widget.TextView sample=(android.widget.TextView)preview.getChildAt(1);
                    assertTrue(sample.getTextSize()>original.getTextSize());
                    assertEquals(original.getLayoutParams().height,sample.getLayoutParams().height);
                    android.widget.FrameLayout card=new android.widget.FrameLayout(a);
                    a.addPosterTitle(card,"Example");
                    assertEquals(sample.getTextSize(),((android.widget.TextView)card.getChildAt(0)).getTextSize(),0f);
                }finally{prefs.edit().putString("posterTitleSize",old).apply();}
            });
        }
    }
    @Test public void catalogueTitleDoesNotTakeFocus(){
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(a->{
                android.widget.FrameLayout card=new android.widget.FrameLayout(a);
                a.addPosterTitle(card,"An unusually long movie title");
                android.widget.TextView label=(android.widget.TextView)card.getChildAt(0);
                assertEquals("An unusually long movie title",label.getText().toString());
                assertEquals(2,label.getMaxLines());
                assertEquals(android.text.TextUtils.TruncateAt.END,label.getEllipsize());
                assertFalse(label.isFocusable());
                assertFalse(label.isClickable());
                assertEquals(android.view.Gravity.BOTTOM,((android.widget.FrameLayout.LayoutParams)label.getLayoutParams()).gravity);
            });
        }
    }
    @Test public void reducedPosterMotionKeepsOutline(){
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(a->{
                android.content.SharedPreferences prefs=a.getSharedPreferences("prefs",0);
                boolean old=prefs.getBoolean("stillPosters",false);
                try{
                    prefs.edit().putBoolean("stillPosters",true).apply();
                    android.view.View card=new android.view.View(a);
                    android.graphics.drawable.GradientDrawable ring=a.posterBg(0);
                    a.focusRing(ring);
                    card.setForeground(ring);
                    for(boolean zoom:new boolean[]{true,false}){
                        card.setTranslationY(-10);
                        card.setScaleX(1.05f);
                        card.setScaleY(1.05f);
                        a.movePoster(card,true,zoom);
                        assertEquals(0f,card.getTranslationY(),0f);
                        assertEquals(1f,card.getScaleX(),0f);
                        assertEquals(1f,card.getScaleY(),0f);
                        assertSame(ring,card.getForeground());
                    }
                }finally{prefs.edit().putBoolean("stillPosters",old).apply();}
            });
        }
    }
    @Test public void focusRingRendersChosenColourAndWidth(){
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(a->{
                android.content.SharedPreferences prefs=a.getSharedPreferences("prefs",0);
                String color=prefs.getString("posterFocus",null),stroke=prefs.getString("posterStroke",null);
                try{
                    prefs.edit().putString("posterFocus","Mint").putString("posterStroke","Bold").apply();
                    Home.PosterPreview preview=a.new PosterPreview();
                    android.graphics.drawable.Drawable card=preview.getChildAt(1).getBackground();
                    android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(200,300,android.graphics.Bitmap.Config.ARGB_8888);
                    card.setBounds(0,0,200,300);
                    card.draw(new android.graphics.Canvas(bitmap));
                    assertEquals(0xff70f5c4,bitmap.getPixel(100,a.dp(5)-2));
                    assertNotEquals(0xff70f5c4,bitmap.getPixel(100,a.dp(5)+2));
                    prefs.edit().remove("posterFocus").remove("posterStroke").apply();
                    assertEquals(Home.GOLD,a.posterFocus());
                    assertEquals(a.dp(3),a.posterStroke());
                }finally{prefs.edit().putString("posterFocus",color).putString("posterStroke",stroke).apply();}
            });
        }
    }
    @Test public void posterPreviewUpdatesInPlace(){
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(a->{
                android.content.SharedPreferences prefs=a.getSharedPreferences("prefs",0);
                String old=prefs.getString("posterSize",null);
                try{
                    prefs.edit().putString("posterSize","Small").apply();
                    Home.PosterPreview preview=a.new PosterPreview();
                    int width=preview.getChildAt(0).getLayoutParams().width;
                    prefs.edit().putString("posterSize","Large").apply();
                    preview.render();
                    assertEquals(3,preview.getChildCount());
                    assertFalse(preview.hasFocusable());
                    assertTrue(preview.getChildAt(0).getLayoutParams().width>width);
                    assertEquals(a.dp(a.posterSize(148)),preview.getChildAt(1).getLayoutParams().height);
                }finally{prefs.edit().putString("posterSize",old).apply();}
            });
        }
    }
    @Test public void appearancePreferences(){
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(a->{
                android.content.SharedPreferences prefs=a.getSharedPreferences("prefs",0);
                try{
                    prefs.edit().putString("posterSize","Large").putString("posterEdge","Square")
                        .putString("posterGap","Wide").putBoolean("amoled",true).apply();
                    a.applyAppearance();
                    assertEquals(116,a.posterSize(100));
                    assertEquals(0f,a.posterBg(0).getCornerRadius(),0f);
                    assertEquals(a.dp(9),a.posterGap(5));
                    assertEquals(android.graphics.Color.BLACK,((android.graphics.drawable.ColorDrawable)a.canvas.getBackground()).getColor());
                }finally{
                    prefs.edit().remove("posterSize").remove("posterEdge").remove("posterGap").remove("amoled").apply();
                    a.applyAppearance();
                }
            });
        }
    }
    @Test public void trailerDelayAndStop() throws Exception {
        org.json.JSONObject film=new org.json.JSONObject("{id:'tt1375666',name:'Inception',trailers:[{source:'cdx31ak4KbQ'}]}");
        java.util.concurrent.CountDownLatch created=new java.util.concurrent.CountDownLatch(1);
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(a->{
                a.screen("Movies","Popular");
                a.sidebar.focusActive();
                try{new Cinema(a,"movie","Popular",()->{},()->{}).render(new org.json.JSONArray().put(film),null);}
                catch(Exception ex){throw new AssertionError(ex);}
                android.view.ViewGroup frame=(android.view.ViewGroup)a.stage.getChildAt(0);
                frame.setOnHierarchyChangeListener(new android.view.ViewGroup.OnHierarchyChangeListener(){
                    public void onChildViewAdded(android.view.View p,android.view.View v){
                        if(v instanceof android.webkit.WebView)v.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob)->{
                            assertEquals("Flush right",p.getWidth(),r);
                            assertNotNull("Home edge fade",view.getForeground());
                            assertTrue("Vertical margins",t>=0&&b<=p.getHeight()+1);
                            assertEquals("Widescreen",16*(b-t),9*(r-l),9);
                            assertTrue("Separate details",frame.getChildAt(frame.getChildCount()-2).getRight()<l);
                            created.countDown();
                        });
                    }
                    public void onChildViewRemoved(android.view.View p,android.view.View v){}
                });
            });
            android.app.Instrumentation inst=InstrumentationRegistry.getInstrumentation();
            inst.waitForIdleSync();
            inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_RIGHT);
            assertFalse(created.await(2,java.util.concurrent.TimeUnit.SECONDS));
            assertTrue(created.await(8,java.util.concurrent.TimeUnit.SECONDS));
            // Separate live provider evidence from deterministic focus assertions.
            java.util.concurrent.atomic.AtomicBoolean played=new java.util.concurrent.atomic.AtomicBoolean();
            for(int i=0;i<32&&!played.get();i++){
                Thread.sleep(500);
                screen.onActivity(a->{
                    android.view.ViewGroup frame=(android.view.ViewGroup)a.stage.getChildAt(0);
                    android.view.View last=frame.getChildAt(frame.getChildCount()-1);
                    if(last instanceof android.webkit.WebView)
                        ((android.webkit.WebView)last).evaluateJavascript(
                            "window.previewState===1 && previewPlayer.isMuted() && previewPlayer.getCurrentTime()>1",
                            result->{if("true".equals(result))played.set(true);});
                });
            }
            android.util.Log.i("TrailerSmoke",played.get()?"Muted player advanced past one second":"Live playback unconfirmed");
            screen.onActivity(a->{
                a.sidebar.focusActive();
                android.view.ViewGroup frame=(android.view.ViewGroup)a.stage.getChildAt(0);
                for(int i=0;i<frame.getChildCount();i++)assertFalse(frame.getChildAt(i) instanceof android.webkit.WebView);
            });
        }
    }
    @Test public void cinemaRemote() throws Exception {
        android.app.Instrumentation inst=InstrumentationRegistry.getInstrumentation();
        org.json.JSONArray titles=new org.json.JSONArray("[{id:'tt1234567',name:'First'},{id:'tt7654321',name:'Second'}]");
        java.util.concurrent.CountDownLatch layout=new java.util.concurrent.CountDownLatch(1);
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(a->{
                a.screen("Movies","Popular");
                a.sidebar.focusActive();
                a.stage.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->layout.countDown());
                try{new Cinema(a,"movie","Popular",()->{},()->{}).render(titles,null);}
                catch(Exception ex){throw new AssertionError(ex);}
            });
            assertTrue(layout.await(5,java.util.concurrent.TimeUnit.SECONDS));
            inst.waitForIdleSync();
            inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_RIGHT);
            screen.onActivity(a->assertTrue(((android.widget.TextView)a.getCurrentFocus()).getText().toString().contains("View sources")));
            inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_DOWN);
            screen.onActivity(a->{
                assertEquals("First",a.getCurrentFocus().getContentDescription());
                var card=(android.widget.LinearLayout.LayoutParams)((android.view.View)a.getCurrentFocus().getParent()).getLayoutParams();
                assertEquals(a.posterGap(5),card.leftMargin);
                assertEquals(a.dp(Math.min(a.posterSize(148),Math.max(110,a.getResources().getConfiguration().screenHeightDp-315))),card.height);
                if(card.height==a.dp(a.posterSize(148)))assertEquals(a.dp(a.posterSize(99)),card.width);
            });
            inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_RIGHT);
            screen.onActivity(a->assertEquals("Second",a.getCurrentFocus().getContentDescription()));
            screen.onActivity(a->{
                try{
                    assertTrue(a.getCurrentFocus().performLongClick());
                    var entry=Library.find(a,Library.LIST,"tt7654321");
                    assertEquals("Second",entry.getString("title"));
                    assertEquals("movie",entry.getString("type"));
                }catch(Exception ex){throw new AssertionError(ex);}
            });
            for(int key:new int[]{android.view.KeyEvent.KEYCODE_DPAD_UP,android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT})inst.sendKeyDownUpSync(key);
            screen.onActivity(a->assertEquals("Remove from My List",a.getCurrentFocus().getContentDescription()));
            inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_CENTER);
            inst.waitForIdleSync();
            screen.onActivity(a->{
                assertEquals("Add to My List",a.getCurrentFocus().getContentDescription());
                try{assertNull(Library.find(a,Library.LIST,"tt7654321"));}
                catch(Exception ex){throw new AssertionError(ex);}
            });
            inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_DOWN);
            screen.onActivity(a->assertEquals("Second",a.getCurrentFocus().getContentDescription()));
            inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_LEFT);
            inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_LEFT);
            screen.onActivity(a->assertTrue(a.sidebar.hasFocus()));
        }
    }
    @Test public void encryptedLibraryAndEpisodeProgress() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String oldWatch=Vault.read(c,Library.WATCH),oldList=Vault.read(c,Library.LIST);
        try{
            Vault.save(c,Library.WATCH,null);Vault.save(c,Library.LIST,null);
            String episode="tt1234567:1:2";
            Library.progress(c,episode,"Private episode",61000,120000,false);
            Library.progress(c,"tt1234567:1:3","Next",4000,120000,false);
            assertEquals(1,Library.rows(c,Library.WATCH).length());
            assertEquals(61000,Library.find(c,Library.WATCH,episode).getLong("position"));
            assertFalse(c.getSharedPreferences("secure",0).getString(Library.WATCH,"").contains("Private episode"));
            try(ActivityScenario<Home> scenario=ActivityScenario.launch(Home.class)){
                scenario.onActivity(a->{
                    a.screen("Title","");a.saveButton("tt1234567","series","Series title");
                    a.content.getChildAt(2).performClick();
                    a.library();
                    assertTrue(((android.widget.TextView)a.getCurrentFocus()).getText().toString().contains("1:01"));
                });
                assertEquals(1,Library.rows(c,Library.LIST).length());
                scenario.onActivity(a->{
                    android.view.ViewGroup row=(android.view.ViewGroup)a.getCurrentFocus().getParent();
                    row.getChildAt(1).performClick();
                });
                assertEquals(0,Library.rows(c,Library.WATCH).length());
            }
            Library.progress(c,episode,"Private episode",61000,120000,false);
            Library.progress(c,episode,"Private episode",119000,120000,false);
            assertNull(Library.find(c,Library.WATCH,episode));
        }finally{Vault.save(c,Library.WATCH,oldWatch);Vault.save(c,Library.LIST,oldList);}
    }
    @Test public void offlinePlayback() throws Exception {
        android.app.Instrumentation inst=InstrumentationRegistry.getInstrumentation();
        Context c=inst.getTargetContext();
        String id=java.util.UUID.randomUUID().toString();
        org.json.JSONObject job=new org.json.JSONObject().put("dir",c.getFilesDir().getAbsolutePath()).put("job",id);
        java.io.File file=Transfers.file(c,job,true);
        try(java.io.InputStream in=inst.getContext().getAssets().open("probe.mp4");java.io.FileOutputStream out=new java.io.FileOutputStream(file)){
            byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);
        }
        Vault.save(c,"job-"+id,job.put("size",file.length()).put("title","Test").toString());
        Library.update(c,Library.WATCH,"offline-"+id,new org.json.JSONObject().put("title","Test").put("position",1500));
        try(ActivityScenario<Player> scenario=ActivityScenario.launch(new android.content.Intent(c,Player.class).putExtra("job",id))){
            java.util.concurrent.CountDownLatch latch=new java.util.concurrent.CountDownLatch(1);
            scenario.onActivity(a->{
                androidx.media3.common.Player player=((androidx.media3.ui.PlayerView)((android.view.ViewGroup)a.findViewById(android.R.id.content)).getChildAt(0)).getPlayer();
                if(player.getVideoSize().width>0&&player.isPlaying())latch.countDown();
                player.addListener(new androidx.media3.common.Player.Listener(){
                    public void onRenderedFirstFrame(){latch.countDown();}
                });
            });
            assertTrue(latch.await(20,java.util.concurrent.TimeUnit.SECONDS));
            scenario.onActivity(a->{
                androidx.media3.common.Player player=((androidx.media3.ui.PlayerView)((android.view.ViewGroup)a.findViewById(android.R.id.content)).getChildAt(0)).getPlayer();
                assertTrue("Resume from encrypted offline bookmark",player.getCurrentPosition()>=1400);
            });
        }finally{Transfers.remove(c,id);}
    }
    @Test public void navigation() throws Exception {
        android.app.Instrumentation inst=InstrumentationRegistry.getInstrumentation();
        java.util.concurrent.CountDownLatch layout=new java.util.concurrent.CountDownLatch(1);
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(a->{
                assertNotNull("Launch must focus a navigation item",a.getCurrentFocus());
                a.settings();
                a.content.getChildAt(3).addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->layout.countDown());
            });
            assertTrue("Settings layout",layout.await(5,java.util.concurrent.TimeUnit.SECONDS));
            inst.waitForIdleSync();
            screen.onActivity(a->assertTrue("Connect button must have focus",a.content.getChildAt(2).hasFocus()));
            inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_DOWN);
            inst.waitForIdleSync();
            screen.onActivity(a->assertTrue("D-pad must select the next action",a.content.getChildAt(3).hasFocus()));
            inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_UP);
            inst.waitForIdleSync();
            screen.onActivity(a->assertTrue("D-pad must return to Connect",a.content.getChildAt(2).hasFocus()));
            inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_CENTER);
            inst.waitForIdleSync();
            screen.onActivity(a->{
                assertTrue(a.content.getChildAt(2).getContentDescription().toString().endsWith("expanded"));
                assertTrue(a.content.getChildCount()>11);
            });
            inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_DOWN);
            inst.waitForIdleSync();
            inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_CENTER);
            inst.waitForIdleSync();
            screen.onActivity(a->assertTrue("Select opens account entry",a.getCurrentFocus() instanceof android.widget.EditText));
            screen.onActivity(a->a.onBackPressed());
            inst.waitForIdleSync();
            screen.onActivity(a->{
                assertTrue(a.content.getChildCount()>11);
                a.onBackPressed();
                assertEquals(11,a.content.getChildCount());
                for(int n=2;n<11;n++){
                    a.content.getChildAt(n).performClick();
                    assertTrue(a.content.getChildCount()>11);
                    a.onBackPressed();
                    assertEquals(11,a.content.getChildCount());
                }
                android.content.SharedPreferences prefs=a.getSharedPreferences("prefs",0);
                prefs.edit().putString("REWIND","10 s").putString("SKIP","invalid").apply();
                try{
                    assertEquals(10000L,Timing.REWIND.millis(a));
                    assertEquals(10000L,Timing.SKIP.millis(a));
                }finally{prefs.edit().remove("REWIND").remove("SKIP").apply();}
            });
        }
    }
    @Test public void manifestsAndSecrets() throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        Vault.save(c,"test","private-fixture");
        assertFalse(c.getSharedPreferences("secure",0).getString("test","").contains("private-fixture"));
        assertEquals("private-fixture",Vault.read(c,"test"));
        Vault.save(c,"test",null);
        assertEquals("https://example.org/a/test/",Addons.base("stremio://example.org/a/test/manifest.json"));
        assertFalse(Addons.https("http://example.org"));
    }
}
