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
    // Only include queued files. The active file is sampled live as its size may
    // become known after the dashboard is built.
    static final class Queue {
        private long pending;
        private int unknown;
        private final DownloadMeter meter=new DownloadMeter();
        void add(long size,long partial){
            if(size<=0||partial<0||partial>size||size-partial>Long.MAX_VALUE-pending)unknown++;
            else pending+=size-partial;
        }
        String estimate(Context context,long activeSize,long bytes,boolean downloading){
            long remaining=pending;
            int unresolved=unknown;
            if(activeSize>=0&&(activeSize==0||bytes>activeSize||activeSize-bytes>Long.MAX_VALUE-remaining))unresolved++;
            else if(activeSize>0)remaining+=activeSize-bytes;
            long speed=downloading?meter.sample(android.os.SystemClock.elapsedRealtime(),bytes):0;
            if(!downloading)meter.previous=-1;
            String amount=Formatter.formatShortFileSize(context,remaining);
            if(unresolved>0)return "Queue   ·   "+(remaining>0?amount+" known remaining   ·   ":"")
                +unresolved+(unresolved==1?" size unknown":" sizes unknown");
            return "Queue   ·   "+amount+" remaining"+eta(remaining,speed);
        }
    }
    static String eta(long remaining,long speed){
        if(remaining<=0||speed<=0)return "";
        long seconds=1+(remaining-1)/speed;
        if(seconds<60)return "   ·   ~"+seconds+"s left";
        long minutes=1+(seconds-1)/60;
        return "   ·   ~"+(minutes<60?minutes+"m":minutes/60+"h "+minutes%60+"m")+" left";
    }
    String details(Context context,long bytes,long total){
        long speed=sample(android.os.SystemClock.elapsedRealtime(),bytes);
        if(speed<=0||total<=bytes)return "";
        return "   ·   "+Formatter.formatShortFileSize(context,speed)+"/s"+eta(total-bytes,speed);
    }
}
