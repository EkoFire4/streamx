package app.mediaforge.tv;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.SystemClock;
import androidx.media3.exoplayer.analytics.AnalyticsListener;

/** Recent foreground streaming samples only. Never persist network or media identifiers. */
final class PlaybackBandwidth implements AnalyticsListener {
    private static final long TTL=15*60_000L;
    private static Network sampled;
    private static long measuredAt, bitsPerSecond;
    private final ConnectivityManager connectivity;
    private Network network;
    private long bytes,elapsed;

    PlaybackBandwidth(Context context){
        connectivity=context.getSystemService(ConnectivityManager.class);
        network=active(connectivity);
    }
    private static Network active(ConnectivityManager manager){
        try{return manager==null?null:manager.getActiveNetwork();}
        catch(SecurityException denied){return null;}
    }
    @Override public void onBandwidthEstimate(EventTime event,int ms,long count,long estimate){
        Network current=active(connectivity);
        if(current==null||!current.equals(network)){
            network=current;bytes=elapsed=0;return;
        }
        if(ms<=0||count<=0)return;
        bytes+=count;
        elapsed+=ms;
        if(elapsed<2000||bytes<262144)return;
        long now=SystemClock.elapsedRealtime();
        long rate=(long)(bytes*8000d/elapsed);
        if(current.equals(sampled)&&now-measuredAt<=TTL)rate=(bitsPerSecond+rate)/2;
        sampled=current;bitsPerSecond=rate;measuredAt=now;
        bytes=elapsed=0;
    }
    static long recent(Context context){
        if(sampled==null||!sampled.equals(active(context.getSystemService(ConnectivityManager.class))))return 0;
        return fresh(bitsPerSecond,SystemClock.elapsedRealtime()-measuredAt);
    }
    static long fresh(long bps,long age){return age>=0&&age<=TTL?bps:0;}
}
