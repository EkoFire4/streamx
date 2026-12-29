package app.mediaforge.tv;

/** All dimensions in pixels, measured after sidebar and poster rail layout. */
final class PreviewFit {
    final int width,height,inset,gap,details;
    PreviewFit(int w,int h,float density){
        this(w,h,density,false);
    }
    PreviewFit(int w,int h,float density,boolean home){
        inset=home?0:Math.round(28*density);
        gap=Math.round(16*density);
        int text=Math.max(Math.round(302*density),Math.round(w*.39f));
        int available=Math.min(w-text-gap-inset,(home?h:h-2*gap)*16/9);
        // Leave artwork in place when the embed would fall below 200 dp tall.
        width=available*9/16>=Math.ceil(200*density)?available:0;
        height=Math.round(width*9f/16);
        details=w-width-inset-gap;
    }
}
