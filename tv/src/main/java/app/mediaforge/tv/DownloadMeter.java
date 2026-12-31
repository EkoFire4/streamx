package app.mediaforge.tv;

import android.content.Context;
import android.text.format.Formatter;

/** Smooth short network bursts. Never count bytes from a previous attempt. */
final class DownloadMeter {
    private long previous=-1,at,rate;
    long sample(long now,long bytes){
        if(previous<0||bytes<previous||now<=at||now-at>5000)rate=0;
        else{
            long current=(bytes-previous)*1000/(now-at);
            rate=current==0||rate==0?current:(rate*3+current)/4;
        }
        previous=bytes;at=now;
        return rate;
    }
    String details(Context context,long bytes,long total){
        long speed=sample(android.os.SystemClock.elapsedRealtime(),bytes);
        if(speed<=0||total<=bytes)return "";
        long seconds=(total-bytes+speed-1)/speed;
        return "   ·   "+Formatter.formatShortFileSize(context,speed)+"/s   ·   "+Library.clock(seconds*1000)+" left";
    }
}
