package app.mediaforge.tv;

import androidx.test.core.app.ActivityScenario;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class SportsPanelTest {
    @Test public void menusPreserveMatchScreenAndNavigateLargeGroups(){
        try(ActivityScenario<Home> scenario=ActivityScenario.launch(Home.class)){
            scenario.onActivity(h->{
                List<LiveList.Channel> rows=new ArrayList<>();
                for(int i=0;i<5244;i++)rows.add(new LiveList.Channel("Arena "+i,"UK Sports","https://example.org/"+i));
                MatchCentre centre=new MatchCentre(h,new LiveTv(h),rows);
                int revision=h.revision;
                SportsPanel menu=new SportsPanel(centre,false);
                menu.show();
                int groups=menu.list.getCount();
                menu.list.performItemClick(null,1,1);
                assertTrue(menu.list.getCount()>groups);
                menu.list.performItemClick(null,2,2);
                assertEquals("View fixtures",menu.list.getItemAtPosition(0));
                menu.back();
                assertTrue(menu.list.getItemAtPosition(2).toString().contains("Premier League"));
                menu.back();
                assertEquals(groups,menu.list.getCount());
                menu.back();
                SportsPanel networks=new SportsPanel(centre,true);
                networks.show();
                networks.list.performItemClick(null,2,2);
                assertEquals(5244,networks.list.getCount());
                assertEquals("Arena 5243",networks.list.getItemAtPosition(5243));
                networks.back();
                assertTrue(networks.list.getItemAtPosition(2).toString().contains("UK Sports"));
                networks.back();
                assertEquals(revision,h.revision);
            });
        }
    }
}
