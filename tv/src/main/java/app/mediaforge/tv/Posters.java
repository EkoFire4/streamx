package app.mediaforge.tv;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.ImageView;
import java.io.*;
import java.net.HttpURLConnection;
import java.util.concurrent.*;

/** Keep catalogue artwork in memory only. Private poster URLs may contain keys. */
final class Posters {
    private final ThreadPoolExecutor threads=(ThreadPoolExecutor)Executors.newFixedThreadPool(4);
    void reset(){threads.getQueue().clear();}
    void close(){threads.shutdownNow();}
    void fetch(ImageView view,String url){
        if(!Addons.https(url))return;
        threads.execute(()->{
            try{
                byte[] data=read(url);
                BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(data,0,data.length,o);
                if(o.outWidth<=0||o.outHeight<=0||o.outWidth>8192||o.outHeight>8192)return;
                o.inJustDecodeBounds=false;
                o.inSampleSize=1;
                while(o.outWidth/o.inSampleSize>240||o.outHeight/o.inSampleSize>360)o.inSampleSize*=2;
                Bitmap b=BitmapFactory.decodeByteArray(data,0,data.length,o);
                if(b!=null)view.post(()->{if(view.isAttachedToWindow())view.setImageBitmap(b);});
            }catch(Exception ignored){ /* Label remains available without artwork. */ }
        });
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
                        if(out.size()+n>2500000)throw new IOException();
                        out.write(buf,0,n);
                    }
                    return out.toByteArray();
                }
            }finally{c.disconnect();}
        }
        throw new IOException();
    }
}
