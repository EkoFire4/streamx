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
    @Test public void receiptIdentifiesOnlyTheEncryptedMessage()throws Exception{
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",LinkedTV.receipt("abc"));
        assertNotEquals(LinkedTV.receipt("abc"),LinkedTV.receipt("abcd"));
    }
    @Test public void invalidRemoteManifestPreservesCatalogue()throws Exception{
        try(androidx.test.core.app.ActivityScenario<Home> screen=androidx.test.core.app.ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                try{
                    String before=Vault.read(h,"catalog");
                    try{h.verifyInstall(1,"http://example.org/manifest.json");fail("Insecure manifest accepted");}
                    catch(Api.Failure expected){}
                    assertEquals(before,Vault.read(h,"catalog"));
                }catch(Exception e){throw new AssertionError(e);}
            });
        }
    }
    @Test public void linkedBrowserAgreement()throws Exception{
        var tv=LinkedTV.generate();
        var browser=LinkedTV.generate();
        byte[] a=LinkedTV.derive(tv.getPrivate(),browser.getPublic().getEncoded());
        byte[] b=LinkedTV.derive(browser.getPrivate(),tv.getPublic().getEncoded());
        assertArrayEquals(a,b);
        assertEquals(LinkedTV.check(a),LinkedTV.check(b));
        assertEquals(8,LinkedTV.check(a).length());
        assertNotEquals(LinkedTV.channel(a),LinkedTV.channel(LinkedTV.derive(LinkedTV.generate().getPrivate(),tv.getPublic().getEncoded())));
    }
    @Test public void remoteLinkAuthenticated()throws Exception{
        RemotePair session=new RemotePair(1);
        String fragment=new URL(session.url()).getRef();
        assertEquals('1',fragment.charAt(0));
        byte[] key=new byte[32];
        for(int i=0;i<32;i++)key[i]=(byte)Integer.parseInt(fragment.substring(1+i*2,3+i*2),16);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(key,"AES"));
        cipher.updateAAD(new byte[]{'1'});
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        data.write(cipher.getIV());
        String link="https://example.org/manifest.json";
        data.write(cipher.doFinal(link.getBytes(StandardCharsets.UTF_8)));
        byte[] bytes=data.toByteArray();
        assertEquals(link,session.decrypt(android.util.Base64.encodeToString(bytes,2)));
        bytes[13]^=1;
        try{session.decrypt(android.util.Base64.encodeToString(bytes,2));fail("Tamper accepted");}
        catch(javax.crypto.BadPaddingException expected){}
        session.close();
    }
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
