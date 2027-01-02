package app.mediaforge.tv;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class PlaylistFetchTest {
    private static final String BASE="https://example.org/private";
    @Test public void stalledBodyRestartsWithoutPartialChannels()throws Exception{
        try(ServerSocket server=new ServerSocket(0,2,InetAddress.getByName("127.0.0.1"))){
            server.setSoTimeout(6000);
            FutureTask<Void> task=new FutureTask<>(()->{
                for(int i=0;i<2;i++){
                    try(Socket socket=server.accept()){
                        socket.setSoTimeout(3000);
                        BufferedReader reader=new BufferedReader(new InputStreamReader(socket.getInputStream()));
                        while(!reader.readLine().isEmpty()){}
                        String name=i==0?"Partial":"News";
                        String response="HTTP/1.1 200 OK\r\nConnection: close\r\n\r\n#EXTM3U\n#EXTINF:-1,"+name+"\n/"+name+"\n";
                        socket.getOutputStream().write(response.getBytes("UTF-8"));
                        if(i==0)Thread.sleep(700);
                    }
                }
                return null;
            });
            new Thread(task).start();
            PlaylistFetch fetch=new PlaylistFetch(url->(HttpURLConnection)new URL(
                "http://127.0.0.1:"+server.getLocalPort()).openConnection(Proxy.NO_PROXY),300);
            List<String> statuses=new ArrayList<>();
            var rows=fetch.run(BASE,statuses::add);
            task.get(5,TimeUnit.SECONDS);
            assertEquals(1,rows.size());
            assertEquals("News",rows.get(0).name);
            assertTrue(statuses.get(statuses.size()-1).startsWith("Retry"));
        }
    }
    @Test public void boundedAndPrivate()throws Exception{
        List<Integer> waits=new ArrayList<>();
        PlaylistFetch fetch=new PlaylistFetch(url->new HttpURLConnection(new URL(url)){
            public void connect(){}
            public void disconnect(){}
            public boolean usingProxy(){return false;}
            public int getResponseCode()throws IOException{
                waits.add(getReadTimeout());
                throw new SocketTimeoutException(BASE);
            }
        },60000);
        Exception failure=assertThrows(PlaylistFetch.Timeout.class,()->fetch.run(BASE,m->{}));
        assertEquals(Arrays.asList(60000,90000),waits);
        assertTrue(LiveList.problem(failure).contains("waiting for the provider"));
        assertFalse(LiveList.problem(failure).contains("private"));
        fetch.cancel();
        assertThrows(InterruptedIOException.class,()->fetch.run(BASE,m->{}));
        assertEquals(2,waits.size());
    }
}
