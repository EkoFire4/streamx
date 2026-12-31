package app.mediaforge.tv;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.SystemClock;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.common.BitMatrix;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.*;

final class Pairing implements LinkSession {
    static final int TTL=180000;
    private final byte[] key=new byte[32];
    private final Context context;
    private final ServerSocket server;
    private final String host;
    private final long expires=SystemClock.elapsedRealtime()+TTL;
    private volatile Socket client;
    Pairing(Context context,InetAddress address)throws IOException{
        this.context=context.getApplicationContext();
        new SecureRandom().nextBytes(key);
        server=new ServerSocket(0,4,address);
        host=address.getHostAddress()+":"+server.getLocalPort();
    }
    static InetAddress local()throws IOException{
        for(NetworkInterface net:Collections.list(NetworkInterface.getNetworkInterfaces())){
            if(!net.isUp()||net.isLoopback()||net.isPointToPoint())continue;
            for(InetAddress ip:Collections.list(net.getInetAddresses()))
                if(ip instanceof Inet4Address&&ip.isSiteLocalAddress())return ip;
        }
        throw new IOException();
    }
    String url(){
        StringBuilder s=new StringBuilder("http://"+host+"/#");
        for(byte b:key)s.append(String.format(Locale.ROOT,"%02x",b&255));
        return s.toString();
    }
    public Bitmap qr()throws Exception{return encode(url());}
    static Bitmap encode(String url)throws Exception{
        BitMatrix m=new QRCodeWriter().encode(url,BarcodeFormat.QR_CODE,0,0);
        int n=m.getWidth();
        Bitmap b=Bitmap.createBitmap(n,n,Bitmap.Config.ARGB_8888);
        for(int y=0;y<n;y++)for(int x=0;x<n;x++)b.setPixel(x,y,m.get(x,y)?0xff000000:0xffffffff);
        return b;
    }
    public void close(){
        try{server.close();}catch(IOException ignored){}
        Socket s=client;
        if(s!=null)try{s.close();}catch(IOException ignored){}
    }
    public String receive()throws IOException{
        try{
            while(!server.isClosed()&&SystemClock.elapsedRealtime()<expires){
                server.setSoTimeout((int)Math.max(1,expires-SystemClock.elapsedRealtime()));
                try(Socket s=server.accept()){
                    client=s;
                    if(server.isClosed())break;
                    s.setSoTimeout(3000);
                    String value=request(s);
                    if(value!=null)return value;
                }catch(Exception ignored){
                    // Malformed requests cannot consume a pairing or expose their payload.
                }finally{client=null;}
            }
            throw new IOException();
        }finally{close();}
    }
    private String request(Socket s)throws Exception{
        DataInputStream in=new DataInputStream(new BufferedInputStream(s.getInputStream()));
        StringBuilder header=new StringBuilder();
        while(header.length()<8192){
            header.append((char)in.readUnsignedByte());
            if(header.length()>=4&&header.substring(header.length()-4).equals("\r\n\r\n"))break;
        }
        if(header.length()>=8192)return null;
        String[] lines=header.toString().split("\r\n");
        Map<String,String> headers=new HashMap<>();
        for(int i=1;i<lines.length;i++){
            String[] kv=lines[i].split(":",2);
            if(headers.put(kv[0].toLowerCase(Locale.ROOT),kv[1].trim())!=null)return null;
        }
        if(!host.equals(headers.get("host"))||headers.containsKey("transfer-encoding"))return null;
        OutputStream out=s.getOutputStream();
        String prefix="HTTP/1.1 200 OK\r\nConnection: close\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nContent-Security-Policy: default-src 'none'; script-src 'self'; style-src 'unsafe-inline'; connect-src 'self'; frame-ancestors 'none'; form-action 'none'\r\nContent-Type: ";
        if(lines[0].equals("GET / HTTP/1.1")||lines[0].equals("GET /send.js HTTP/1.1")){
            boolean js=lines[0].contains("send.js");
            out.write((prefix+(js?"application/javascript":"text/html")+"; charset=utf-8\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            try(InputStream asset=context.getAssets().open(js?"send.js":"pair.html")){
                byte[] buf=new byte[4096];int n;
                while((n=asset.read(buf))!=-1)out.write(buf,0,n);
            }
            return null;
        }
        if(!lines[0].equals("POST /paste HTTP/1.1")||!("http://"+host).equals(headers.get("origin")))return null;
        int length=Integer.parseInt(headers.get("content-length"));
        if(length<=28||length>16412)return null;
        byte[] body=new byte[length];in.readFully(body);
        Cipher aes=Cipher.getInstance("AES/GCM/NoPadding");
        aes.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,body,0,12));
        String value=new String(aes.doFinal(body,12,length-12),StandardCharsets.UTF_8).trim();
        if(value.isEmpty()||SystemClock.elapsedRealtime()>=expires)return null;
        out.write((prefix+"text/plain\r\n\r\nOK").getBytes(StandardCharsets.US_ASCII));
        return value;
    }
}
