package app.mediaforge.tv;

import org.junit.Test;
import static org.junit.Assert.*;

public class PreviewFitTest {
    @Test public void fitMeasuredHeroAcrossDensities(){
        for(int scale:new int[]{1,2,3}){
            for(int[] size:new int[][]{{789,309},{1109,466},{1749,826},{789,242}}){
                int w=size[0]*scale,h=size[1]*scale;
                PreviewFit fit=new PreviewFit(w,h,scale);
                assertTrue(fit.width>=356*scale);
                assertTrue(fit.height+32*scale<=h);
                assertEquals(16*fit.height,9*fit.width,9);
                assertTrue(fit.details>=302*scale);
                assertEquals(w,fit.details+fit.width+fit.inset+fit.gap);
            }
        }
        assertEquals(0,new PreviewFit(600,300,1).width);
        assertEquals(0,new PreviewFit(900,190,1).width);
    }
}
