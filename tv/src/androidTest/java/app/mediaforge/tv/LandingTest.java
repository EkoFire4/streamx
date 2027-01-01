package app.mediaforge.tv;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import android.view.*;
import android.graphics.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;

public class LandingTest {
    @Test public void legacyProviderKeepsItsIdentityBehindEkoviaLabel(){
        assertEquals("Ekovia · TorBox",Providers.displayName("MediaForge · TorBox"));
        assertEquals("TorBox",Providers.provider("MediaForge · TorBox"));
        assertEquals("MediaForge",Providers.provider("MediaForge"));
    }
    @Test public void ekoviaKeepsUpdateIdentity(){
        android.content.Context app=InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("app.mediaforge.tv",app.getPackageName());
        assertEquals("Ekovia",app.getApplicationInfo().loadLabel(app.getPackageManager()).toString());
    }
    @Test public void verticalNavigationRemembersColumnAcrossShortShelf()throws Exception{
        JSONArray first=new JSONArray("[{id:'tt9988701'},{id:'tt9988702'},{id:'tt9988703'}]");
        JSONArray shortRow=new JSONArray("[{id:'tt9988704'}]");
        JSONArray last=new JSONArray("[{id:'tt9988705'},{id:'tt9988706'},{id:'tt9988707'}]");
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                h.screen("Home","");
                Landing l=new Landing(h);l.draw();
                l.row("First","movie",first,false);
                l.row("Short","movie",shortRow,false);
                l.row("Last","movie",last,false);
            });
            android.app.Instrumentation remote=InstrumentationRegistry.getInstrumentation();
            remote.waitForIdleSync();
            screen.onActivity(h->assertTrue(h.stage.findViewWithTag("tt9988703").requestFocus()));
            for(String id:new String[]{"tt9988704","tt9988707"}){
                remote.waitForIdleSync();
                remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);
                remote.waitForIdleSync();
                screen.onActivity(h->assertEquals(id,h.getCurrentFocus().getTag()));
            }
        }
    }
    @Test public void countTracksFocusablePosters()throws Exception{
        JSONArray titles=new JSONArray("[{id:'tt9988776',name:'First'},{id:'invalid'},{id:'tt9988777',name:'Second'}]");
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                h.screen("Home","");
                Landing l=new Landing(h);l.draw();l.row("Movies","movie",titles,false);
                View second=h.stage.findViewWithTag("tt9988777");
                assertTrue(second.requestFocus());
                java.util.ArrayList<View> matches=new java.util.ArrayList<>();
                h.stage.findViewsWithText(matches,"2  /  2",View.FIND_VIEWS_WITH_TEXT);
                assertFalse(matches.isEmpty());
            });
        }
    }
    @Test public void menuOpensGuideAndBackRestoresPoster() throws Exception {
        JSONArray titles=new JSONArray("[{id:'tt9988776',name:'Guide Test'}]");
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(a->{
                a.screen("Home","");
                Landing l=new Landing(a);l.draw();l.row("Movies","movie",titles,false);
                int menu=KeyEvent.KEYCODE_MENU;
                assertTrue(a.onKeyDown(menu,new KeyEvent(KeyEvent.ACTION_DOWN,menu)));
                assertEquals("Quick actions",((android.widget.TextView)a.content.getChildAt(0)).getText());
                assertTrue(a.content.getChildAt(4).performClick());
                assertEquals("Set up Ekovia",((android.widget.TextView)a.content.getChildAt(0)).getText());
                a.onBackPressed();a.onBackPressed();
                assertEquals("Guide Test",a.getCurrentFocus().getContentDescription());
            });
        }
    }
    @Test public void trailerFadesIntoHomeWithoutDimmingCentre(){
        android.graphics.drawable.Drawable edges=Trailer.homeEdges();
        Bitmap image=Bitmap.createBitmap(640,360,Bitmap.Config.ARGB_8888);
        image.eraseColor(Color.WHITE);
        edges.setBounds(0,0,640,360);
        edges.draw(new Canvas(image));
        assertTrue(Color.red(image.getPixel(0,180))<8);
        assertTrue(Color.red(image.getPixel(80,180))>30);
        assertTrue(Color.red(image.getPixel(80,180))<220);
        assertTrue(Color.red(image.getPixel(320,0))<8);
        assertTrue(Color.red(image.getPixel(320,359))<8);
        assertEquals(Color.WHITE,image.getPixel(320,180));
        assertEquals(Color.WHITE,image.getPixel(639,180));
    }
    @Test public void savedSeriesOnHome() throws Exception {
        JSONArray titles=new JSONArray("[{id:'tt9988776',name:'Test Series'}]");
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(a->{
                try{
                    Library.update(a,Library.LIST,"tt9988776",null);
                    a.screen("Home","");a.sidebar.focusActive();
                    Landing l=new Landing(a);l.draw();l.row("Series","series",titles,false);
                    assertTrue(a.getCurrentFocus().performLongClick());
                    assertEquals("series",Library.find(a,Library.LIST,"tt9988776").getString("type"));
                    assertEquals("Test Series",a.getCurrentFocus().getContentDescription());
                    View saved=a.stage.findViewWithTag("tt9988776");
                    assertNotSame(saved,a.getCurrentFocus());
                    assertTrue(saved.requestFocus());
                    assertTrue(saved.performLongClick());
                    assertNull(Library.find(a,Library.LIST,"tt9988776"));
                    assertNotNull(a.stage.findViewWithTag("tt9988776"));
                }catch(Exception e){throw new AssertionError(e);}
                finally{
                    try{Library.update(a,Library.LIST,"tt9988776",null);}
                    catch(Exception e){throw new AssertionError(e);}
                }
            });
        }
    }

    @Test public void previewAndRemote() throws Exception {
        android.app.Instrumentation inst=InstrumentationRegistry.getInstrumentation();
        File clip=File.createTempFile("preview",".mp4",inst.getTargetContext().getCacheDir());
        try(InputStream in=inst.getContext().getAssets().open("probe.mp4");OutputStream out=new FileOutputStream(clip)){
            byte[] buffer=new byte[8192];int n;
            while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
        }
        JSONArray first=new JSONArray("[{id:'tt1234567',name:'First'}]");
        JSONArray second=new JSONArray("[{id:'tt1234568',name:'Second'}]");
        ViewGroup[] media=new ViewGroup[1];
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(a->{
                a.screen("Home","");a.sidebar.focusActive();
                Landing l=new Landing(a);l.draw();
                l.row("Movies","movie",first,false);
                l.row("Shows","series",second,false);
                media[0]=(ViewGroup)((ViewGroup)a.stage.getChildAt(0)).getChildAt(0);
            });
            inst.waitForIdleSync();
            screen.onActivity(a->{
                assertEquals("First",a.getCurrentFocus().getContentDescription());
                a.trailer.nativePreview(androidx.media3.common.MediaItem.fromUri(android.net.Uri.fromFile(clip)));
            });
            boolean[] rendered={false};
            for(int i=0;i<100&&!rendered[0];i++){
                Thread.sleep(100);
                screen.onActivity(a->rendered[0]=media[0].getChildCount()==2&&media[0].getChildAt(1).getAlpha()>.5f);
            }
            assertTrue("Decoded preview did not fade in",rendered[0]);
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);
            screen.onActivity(a->{
                assertEquals("Second",a.getCurrentFocus().getContentDescription());
                assertEquals(1,media[0].getChildCount());
                a.getCurrentFocus().performClick();
                assertNull(a.visibleLanding);
                a.onBackPressed();
                assertEquals("Second",a.getCurrentFocus().getContentDescription());
                a.sidebar.focusActive();
            });
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT);
            screen.onActivity(a->{
                assertEquals("Second",a.getCurrentFocus().getContentDescription());
            });
        }finally{clip.delete();}
    }
}
