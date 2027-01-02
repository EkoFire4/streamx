package app.mediaforge.tv;
import java.io.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class LeagueResultsTest {
    @Test public void scoresAndTiebreak()throws Exception{
        String csv="Div,Date,Time,HomeTeam,AwayTeam,FTHG,FTAG,FTR\n"+
            "E0,01/01/27,12,A,B,1,0,H\nE0,01/01/27,12,A,B,1,0,H\n"+
            "E0,02/01/27,12,B,C,3,0,H\nE0,03/01/27,12,A,C,,,\n";
        var result=LeagueResults.parse(new BufferedReader(new StringReader(csv)),"E0");
        assertEquals("B",result.sorted().get(0).name);
        assertEquals(2,result.team("B").played);
        assertEquals(3,result.team("A").points());
        assertEquals("02/01/27",result.date);
    }
}
