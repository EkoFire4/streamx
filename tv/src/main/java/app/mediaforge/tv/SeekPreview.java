package app.mediaforge.tv;

import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.os.*;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import androidx.media3.ui.*;
import java.util.concurrent.*;

final class SeekPreview implements TimeBar.OnScrubListener {
    private final Player host;
    private final LinearLayout card;
    private final ImageView image;
    private final TextView time;
    private final DefaultTimeBar bar;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final LruCache<Long,Bitmap> cache=new LruCache<>(48);
    private final ThreadPoolExecutor worker=(ThreadPoolExecutor)Executors.newFixedThreadPool(1);
    private final String file;
    private int ticket,source;
    private boolean closed;
    private Runnable pending;

    SeekPreview(Player h,DefaultTimeBar bar,String path){
        host=h;this.bar=bar;file=path;
        card=new LinearLayout(h);card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg=new GradientDrawable();bg.setColor(0xf5090d15);
        bg.setCornerRadius(dp(9));bg.setStroke(dp(1),Home.GOLD);card.setBackground(bg);
        card.setPadding(dp(5),dp(5),dp(5),dp(5));
        image=new ImageView(h);card.addView(image,dp(160),dp(90));
        time=new TextView(h);time.setTextColor(Home.GOLD);time.setGravity(Gravity.CENTER);
        time.setTextSize(15);card.addView(time,dp(160),dp(28));
        card.setVisibility(View.GONE);
        FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        params.bottomMargin=dp(100);h.view.addView(card,params);
        bar.addListener(this);
        if(file==null&&Build.VERSION.SDK_INT>=24)ui.postDelayed(sample,2000);
    }
    private int dp(int x){return Math.round(host.getResources().getDisplayMetrics().density*x);}
    private final Runnable sample=new Runnable(){
        public void run(){
            if(closed)return;
            ui.postDelayed(this,5000);
            capture();
        }
    };
    @android.annotation.TargetApi(24)
    private void capture(){
        if(host.menu==null||!host.menu.player.isPlaying())return;
        View surface=host.view.getVideoSurfaceView();
        if(!(surface instanceof SurfaceView)||!((SurfaceView)surface).getHolder().getSurface().isValid())return;
        long sec=host.menu.player.getCurrentPosition()/1000;
        int current=source;
        Bitmap frame=Bitmap.createBitmap(192,108,Bitmap.Config.ARGB_8888);
        try{
            PixelCopy.request((SurfaceView)surface,frame,status->{
                if(!closed&&source==current&&status==PixelCopy.SUCCESS)cache.put(sec,frame);
            },ui);
        }catch(IllegalArgumentException ignored){}
    }
    static Bitmap decode(String path,long ms){
        if(Build.VERSION.SDK_INT<27)return null;
        MediaMetadataRetriever reader=new MediaMetadataRetriever();
        try{
            reader.setDataSource(path);
            return reader.getScaledFrameAtTime(ms*1000,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,320,180);
        }catch(RuntimeException unavailable){return null;}
        finally{try{reader.release();}catch(Exception ignored){}}
    }
    private void cancel(){
        ticket++;
        if(pending!=null)ui.removeCallbacks(pending);
        worker.getQueue().clear();
    }
    public void onScrubStart(TimeBar b,long ms){onScrubMove(b,ms);}
    public void onScrubMove(TimeBar b,long ms){
        if(closed)return;
        cancel();
        int request=ticket;
        long second=ms/1000;
        time.setText(Library.clock(ms));
        card.setVisibility(View.VISIBLE);
        Bitmap hit=cache.get(second);
        if(file==null)for(int i=1;hit==null&&i<=3;i++){
            hit=cache.get(second-i);
            if(hit==null)hit=cache.get(second+i);
        }
        image.setImageBitmap(hit);
        image.setVisibility(hit==null?View.GONE:View.VISIBLE);
        if(hit!=null||file==null||Build.VERSION.SDK_INT<27)return;
        pending=()->worker.execute(()->{
            Bitmap frame=decode(file,ms);
            if(frame!=null)ui.post(()->{
                if(request!=ticket||closed)return;
                cache.put(second,frame);image.setImageBitmap(frame);image.setVisibility(View.VISIBLE);
            });
        });
        ui.postDelayed(pending,140);
    }
    public void onScrubStop(TimeBar b,long ms,boolean canceled){
        cancel();card.setVisibility(View.GONE);image.setImageDrawable(null);
    }
    void reset(){source++;onScrubStop(bar,0,true);cache.evictAll();}
    void close(){
        closed=true;reset();ui.removeCallbacks(sample);worker.shutdownNow();
        bar.removeListener(this);host.view.removeView(card);
    }
}
