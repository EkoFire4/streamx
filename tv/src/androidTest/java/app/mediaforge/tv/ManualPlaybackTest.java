package app.mediaforge.tv;

import android.content.Intent;
import androidx.media3.common.PlaybackException;
import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ManualPlaybackTest {
    @Test public void backupsRespectVisibleOrderAndSkipDuplicates()throws Exception{
        JSONArray rows=new JSONArray();
        for(String name:new String[]{"one","two","two","hidden","three","four","five"})
            rows.put(new JSONObject().put("url","https://example.org/"+name).put("provider",name));
        Intent result=Home.withBackups(new Intent(),rows,Arrays.asList(4,1,0,2,5,6),0);
        assertEquals(Arrays.asList("three","two","four"),result.getStringArrayListExtra("backupProviders"));
        assertEquals(Arrays.asList("https://example.org/three","https://example.org/two","https://example.org/four"),
            result.getStringArrayListExtra("backups"));
    }
    @Test public void errorsOnlyUseSafeStatusCodes(){
        PlaybackException error=new PlaybackException("private url",new Exception("private token"),PlaybackException.ERROR_CODE_DECODING_FAILED);
        String result=PlaybackFailure.describe(error);
        assertTrue(result.contains("Decoder"));
        assertFalse(result.contains("private"));
        assertTrue(PlaybackFailure.http(403).contains("Access denied"));
        assertTrue(PlaybackFailure.http(503).contains("HTTP 503"));
    }
}
