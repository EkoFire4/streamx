package app.mediaforge.tv;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.core.app.ActivityScenario;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class HomeRowsTest {
    @Test public void profileRowsAndHistory()throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String before=Profiles.active;
        String guest=UUID.randomUUID().toString();
        try{
            Profiles.active=guest;
            JSONArray list=new JSONArray();
            for(int i=0;i<6;i++)list.put(new JSONObject().put("id","row"+i).put("type",i<3?"movie":"series"));
            assertEquals("row3",HomeRows.featured(c,list).get(1).getString("id"));
            HomeRows layout=new HomeRows(c,HomeRows.CATALOG,HomeRows.catalogues(list).keySet());
            layout.hidden.add("movie:row0");
            layout.order.add(0,layout.order.remove(5));
            layout.save(c);
            List<JSONObject> featured=HomeRows.featured(c,list);
            assertEquals(4,featured.size());
            assertEquals("row5",featured.get(0).getString("id"));
            for(JSONObject item:featured)assertNotEquals("row0",item.getString("id"));
            String id="tt9999999";
            Library.update(c,Library.FAV,id,new JSONObject().put("title","Private favourite"));
            Library.progress(c,id,"Finished",90000,90000,true);
            assertNull(Library.find(c,Library.WATCH,id));
            assertNotNull(Library.find(c,Library.DONE,id));
            assertNotNull(Library.find(c,Library.FAV,id));
            Profiles.active=guest+"2";
            assertEquals("row0",HomeRows.featured(c,list).get(0).getString("id"));
            assertNull(Library.find(c,Library.DONE,id));
            assertNull(Library.find(c,Library.FAV,id));
        }finally{
            Profiles.active=before;
            for(String key:new String[]{HomeRows.CATALOG,Library.DONE,Library.FAV})
                Vault.save(c,Profiles.shelf(guest,key),null);
        }
    }
    @Test public void personalRowEditorAndFavourite()throws Exception{
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                String id="tt9911234";
                try{
                    h.screen("Test","");
                    h.saveButton(id,"series","Favourite series");
                    h.content.getChildAt(3).performClick();
                    assertEquals("series",Library.find(h,Library.FAV,id).getString("type"));
                    h.content.getChildAt(3).performClick();
                    assertNull(Library.find(h,Library.FAV,id));
                    HomeRows.edit(h,true);
                    assertEquals(HomeRows.LOCAL.size()+3,h.content.getChildCount());
                    boolean found=false;
                    for(int i=2;i<h.content.getChildCount()-1;i++){
                        android.widget.TextView row=(android.widget.TextView)h.content.getChildAt(i);
                        if(row.getText().toString().endsWith("New Episodes"))found=true;
                    }
                    assertTrue("New Episodes must be configurable",found);
                }catch(Exception e){throw new AssertionError(e);}
            });
        }
    }
}
