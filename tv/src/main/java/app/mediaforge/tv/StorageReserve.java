package app.mediaforge.tv;

import android.content.Context;
import java.util.Arrays;

/** The download queue is shared by profiles, so the storage floor is shared too. */
final class StorageReserve {
    static final String KEY="downloadReserve";
    static final String[] LABELS={"32 MiB","256 MiB","512 MiB","1 GiB","2 GiB","5 GiB"};
    private static final int[] MIB={32,256,512,1024,2048,5120};
    private static int index(Context c){
        String value=c.getSharedPreferences("prefs",0).getString(KEY,LABELS[0]);
        return Math.max(0,Arrays.asList(LABELS).indexOf(value));
    }
    static String label(Context c){return LABELS[index(c)];}
    static void check(Context c,long free,long remaining)throws Api.Failure{
        int i=index(c);
        if(remaining>0 && free-MIB[i]*1048576L<remaining)
            throw new Api.Failure("Not enough space to keep "+LABELS[i]+" free. Free space or adjust Downloads & storage, then retry.",true,false);
    }
}
