package app.mediaforge.tv;

import android.graphics.*;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.*;
import java.net.HttpURLConnection;
import java.util.concurrent.*;

/** Artwork stays in a bounded memory cache. Never log private catalogue URLs. */
final class Posters {
    private final ThreadPoolExecutor tiles=(ThreadPoolExecutor)Executors.newFixedThreadPool(4);
    private final ThreadPoolExecutor hero=(ThreadPoolExecutor)Executors.newFixedThreadPool(2);
    private final LruCache<String,Bitmap> images=new LruCache<String,Bitmap>(12*1024*1024){
        protected int sizeOf(String k,Bitmap b){return b.getByteCount();}
    };
    private int sequence;
    private boolean lean;
    void configure(boolean lowRam){
        lean=lowRam;
        if(lowRam){
            images.resize(6*1024*1024);
            tiles.setCorePoolSize(2);tiles.setMaximumPoolSize(2);
            hero.setCorePoolSize(1);hero.setMaximumPoolSize(1);
        }
    }
    void trim(int level){
        if(level>=20)images.evictAll();
        else if(level>=10)images.trimToSize(images.maxSize()/2);
    }
    void reset(){sequence++;tiles.getQueue().clear();hero.getQueue().clear();}
    void close(){reset();tiles.shutdownNow();hero.shutdownNow();images.evictAll();}
    void fetch(ImageView view,String url){load(view,url,false);}
    void backdrop(ImageView view,String url){
        load(view,url,true);
    }
    private void load(ImageView view,String url,boolean wide){
        if(!Addons.https(url)){view.setTag(null);view.setImageDrawable(null);return;}
        String key=(wide?"wide":"tile")+url;
        if(key.equals(view.getTag()))return;
        view.setTag(key);
        Bitmap hit=images.get(key);
        if(hit!=null){view.animate().cancel();view.setAlpha(1f);view.setImageBitmap(hit);return;}
        if(wide){view.animate().cancel();view.setAlpha(.35f);}
        int ticket=wide?++sequence:0;
        if(wide)hero.getQueue().clear();
        Runnable submit=()->{
                if(wide&&(sequence!=ticket||!key.equals(view.getTag())))return;
                (wide?hero:tiles).execute(()->{
                try{
                    byte[] data=read(url);
                    BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
                    BitmapFactory.decodeByteArray(data,0,data.length,o);
                    if(o.outWidth<=0||o.outHeight<=0||o.outWidth>8192||o.outHeight>8192)throw new IOException();
                    o.inJustDecodeBounds=false;o.inSampleSize=1;
                    while(o.outWidth/o.inSampleSize>(wide?(lean?960:1600):(lean?240:320))||o.outHeight/o.inSampleSize>(wide?(lean?600:1000):(lean?360:480)))o.inSampleSize*=2;
                    Bitmap b=BitmapFactory.decodeByteArray(data,0,data.length,o);
                    if(b==null)throw new IOException();
                    images.put(key,b);
                    view.post(()->{
                        if(view.isAttachedToWindow()&&key.equals(view.getTag())){
                            view.setImageBitmap(b);view.setAlpha(.15f);view.animate().alpha(1).setDuration(wide?300:160).start();
                        }
                    });
                }catch(Exception ignored){
                    view.post(()->{if(key.equals(view.getTag())){view.setImageDrawable(null);view.setTag(null);}});
                }
            });
        };
        // Let rapid D-pad moves settle before downloading a large backdrop.
        if(wide)view.postDelayed(submit,150);else submit.run();
    }
    private byte[] read(String url)throws Exception{
        for(int i=0;i<3;i++){
            HttpURLConnection c=Api.open(url);c.setReadTimeout(6500);
            try{
                int code=c.getResponseCode();
                if(code>=300&&code<400){
                    url=c.getHeaderField("Location");
                    if(!Addons.https(url))throw new IOException();
                    continue;
                }
                if(code!=200)throw new IOException();
                try(InputStream in=c.getInputStream()){
                    ByteArrayOutputStream out=new ByteArrayOutputStream();
                    int n;byte[] buf=new byte[8192];
                    while((n=in.read(buf))!=-1){
                        if(out.size()+n>4500000)throw new IOException();
                        out.write(buf,0,n);
                    }
                    return out.toByteArray();
                }
            }finally{c.disconnect();}
        }
        throw new IOException();
    }
}
