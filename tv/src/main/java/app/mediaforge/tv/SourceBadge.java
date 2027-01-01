package app.mediaforge.tv;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import java.util.Locale;

/** Fixed columns keep resolution and size aligned down the TV list. */
final class SourceBadge extends Drawable {
    final String text;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean quality;
    private final int accent;
    SourceBadge(Home h,String text,boolean quality){
        this.text=text;
        this.quality=quality;
        accent=h.posterFocus();
        setBounds(0,0,h.dp(quality?58:86),h.dp(30));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(h.dp(13));
        float width=paint.measureText(text);
        if(width>getBounds().width())paint.setTextSize(paint.getTextSize()*getBounds().width()/width);
    }
    static String size(long bytes){
        if(bytes<=0)return "—";
        return bytes>=1000000000L?String.format(Locale.US,"%.2f GB",bytes/1e9):
            (long)Math.ceil(bytes/1e6)+" MB";
    }
    @Override public void draw(Canvas canvas){
        Rect r=getBounds();
        if(quality){
            paint.setColor((accent&0xffffff)|0x24000000);
            canvas.drawRoundRect(new RectF(r),r.height()/4f,r.height()/4f,paint);
        }
        paint.setColor(quality?accent:Home.WHITE);
        canvas.drawText(text,r.exactCenterX(),r.exactCenterY()-(paint.ascent()+paint.descent())/2,paint);
    }
    @Override public void setAlpha(int alpha){paint.setAlpha(alpha);}
    @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
