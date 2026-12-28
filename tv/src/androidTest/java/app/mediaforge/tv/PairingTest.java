package app.mediaforge.tv;

import android.graphics.Bitmap;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PairingTest {
    @Test public void scanEncryptAndConsume()throws Exception{
        try(Pairing p=new Pairing(InstrumentationRegistry.getInstrumentation().getTargetContext(),InetAddress.getByName("127.0.0.1"))){
            Bitmap b=p.qr();
            int n=b.getWidth();
            int[] pixels=new int[n*n];
            b.getPixels(pixels,0,n,0,0,n,n);
            BinaryBitmap image=new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(n,n,pixels)));
            String code=new com.google.zxing.qrcode.QRCodeReader().decode(image,java.util.Collections.singletonMap(DecodeHintType.PURE_BARCODE,Boolean.TRUE)).getText();
            URL u=new URL(code);
            byte[] key=new byte[32];
            for(int i=0;i<32;i++)key[i]=(byte)Integer.parseInt(u.getRef().substring(i*2,i*2+2),16);
            FutureTask<String> task=new FutureTask<>(p::receive);
            new Thread(task).start();
            String value="https://example.org/test/manifest.json";
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,new byte[12]));
            byte[] encrypted=cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
            for(boolean valid:new boolean[]{false,true}){
                try(Socket socket=new Socket(u.getHost(),u.getPort())){
                    socket.setSoTimeout(4000);
                    OutputStream out=socket.getOutputStream();
                    out.write(("POST /paste HTTP/1.1\r\nHost: "+u.getAuthority()+"\r\nOrigin: http://"+u.getAuthority()+"\r\nContent-Length: "+(encrypted.length+12)+"\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                    out.write(new byte[12]);out.write(valid?encrypted:new byte[encrypted.length]);
                    assertEquals(valid?72:-1,socket.getInputStream().read());
                }
            }
            assertEquals(value,task.get(5,TimeUnit.SECONDS));
            try(Socket ignored=new Socket(u.getHost(),u.getPort())){fail("Listener still open");}
            catch(ConnectException expected){}
        }
    }
}
