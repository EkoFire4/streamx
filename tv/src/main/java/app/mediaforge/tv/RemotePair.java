package app.mediaforge.tv;

import android.graphics.Bitmap;
import android.os.SystemClock;
import android.util.Base64;
import java.io.*;
import java.net.HttpURLConnection;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.*;
import org.json.JSONObject;

interface LinkSession extends Closeable {
    Bitmap qr() throws Exception;
    String receive() throws Exception;
    void close();
}

final class RemotePair implements LinkSession {
    static final String BASE="https://mediaforge-link.ekoile123.workers.dev";
    private final byte[] key=new byte[32];
    private final String id;
    private final int mode;
    private final long expires=SystemClock.elapsedRealtime()+Pairing.TTL;
    private volatile boolean closed;
    RemotePair(int mode)throws Exception{
        this.mode=mode;
        new SecureRandom().nextBytes(key);
        id=hex(MessageDigest.getInstance("SHA-256").digest(key));
    }
    static String hex(byte[] bytes){
        StringBuilder s=new StringBuilder();
        for(byte b:bytes)s.append(String.format(Locale.ROOT,"%02x",b&255));
        return s.toString();
    }
    String url(){return BASE+"/#"+mode+hex(key);}
    public Bitmap qr()throws Exception{
        request("open");
        return Pairing.encode(url());
    }
    public void close(){closed=true;}
    private String request(String op)throws Exception{
        return exchange(id,op,null);
    }
    static String exchange(String id,String op,String payload)throws Exception{
        HttpURLConnection h=Api.open(BASE+"/link");
        try{
            h.setReadTimeout(8000);
            h.setRequestMethod("POST");h.setDoOutput(true);
            h.setRequestProperty("Content-Type","application/json");
            byte[] body=new JSONObject().put("id",id).put("op",op).put("data",payload).toString().getBytes(StandardCharsets.UTF_8);
            h.setFixedLengthStreamingMode(body.length);
            try(OutputStream out=h.getOutputStream()){out.write(body);}
            int status=h.getResponseCode();
            if(status==201||status==202)return null;
            if(status==410)throw new Api.Failure("Link expired or revoked. Link again in Settings.");
            if(status!=200||!(op.equals("poll")||op.equals("take")))throw new IOException();
            try(InputStream in=h.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[2048];int n;
                while((n=in.read(b))!=-1){
                    if(out.size()+n>44004)throw new IOException();
                    out.write(b,0,n);
                }
                return out.toString("US-ASCII");
            }
        }finally{h.disconnect();}
    }
    String decrypt(String data)throws Exception{
        return decrypt(data,key,(byte)('0'+mode));
    }
    static String decrypt(String data,byte[] key,byte modeByte)throws Exception{
        byte[] bytes=Base64.decode(data,Base64.NO_WRAP);
        if(bytes.length<29||bytes.length>32029)throw new IOException();
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,bytes,0,12));
        cipher.updateAAD(new byte[]{modeByte});
        return new String(cipher.doFinal(bytes,12,bytes.length-12),StandardCharsets.UTF_8);
    }
    public String receive()throws Exception{
        while(!closed&&SystemClock.elapsedRealtime()<expires){
            Thread.sleep(3500);
            if(closed)break;
            String data=request("poll");
            if(data!=null&&!closed&&SystemClock.elapsedRealtime()<expires)return decrypt(data);
        }
        throw new IOException();
    }
}
