package app.mediaforge.tv;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class SourceDetailsTest {
    @Test public void formatAndDecoderHints(){
        SourceDetails d=new SourceDetails(Collections.singleton("video/avc"),Collections.singleton("audio/eac3"));
        assertEquals("4K · H.265 / HEVC · HDR10 · Dolby Digital Plus · 5.1 · English audio · Video decoder unlisted",
            d.describe("Film_2160p.x265.HDR10.DDP5.1 English audio"));
    }
    @Test public void unknownInventoryAndSubtitles(){
        SourceDetails d=new SourceDetails(Collections.emptySet(),Collections.emptySet());
        assertEquals("AAC",d.describe("English subtitles AAC privateValue"));
        assertEquals("",d.describe("Unknown"));
    }
}
