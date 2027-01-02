package app.mediaforge.tv;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import javax.crypto.Cipher;

final class ChannelCache {
    static final long TTL=86400000L;
    private static final int LIMIT=2*1024*1024;
    private static AtomicFile file(Context c,String slot){
        if(!slot.matches("[a-zA-Z0-9_-]+"))throw new IllegalArgumentException();
        return new AtomicFile(new File(c.getCacheDir(),slot+".channels"));
    }
    static boolean available(Context c,String slot){
        File f=file(c,slot).getBaseFile();
        return f.exists()&&System.currentTimeMillis()-f.lastModified()<TTL;
    }
    static synchronized void clear(Context c,String slot){file(c,slot).delete();}
    static final class Snapshot {
        final long time;
        final List<LiveList.Channel> rows;
        Snapshot(long time,List<LiveList.Channel> rows){this.time=time;this.rows=rows;}
    }
    static void save(Context c,String slot,String url,List<LiveList.Channel> rows){
        try{
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(DataOutputStream out=new DataOutputStream(new GZIPOutputStream(bytes))){
                out.writeLong(System.currentTimeMillis());
                out.writeUTF(url);
                out.writeInt(rows.size());
                for(LiveList.Channel row:rows){
                    out.writeUTF(row.name);out.writeUTF(row.group);
                    out.writeUTF(row.url);out.writeUTF(row.guideId);
                    if(bytes.size()>LIMIT)return;
                }
                out.writeUTF(rows.isEmpty()||rows.get(0).playlistGuide==null?"":rows.get(0).playlistGuide);
            }
            if(bytes.size()>LIMIT)return;
            Cipher cipher=Vault.playlistCipher(null,slot);
            byte[] encrypted=cipher.doFinal(bytes.toByteArray());
            synchronized(ChannelCache.class){
                if(!url.equals(Vault.read(c,slot)))return;
                AtomicFile file=file(c,slot);
                FileOutputStream out=file.startWrite();
                try{
                    out.write(cipher.getIV());out.write(encrypted);
                    file.finishWrite(out);
                }catch(IOException e){file.failWrite(out);}
            }
        }catch(Exception ignored){/* Cache failure must never invalidate a working import. */}
    }
    static Snapshot read(Context c,String slot,String url,long now){
        try{
            byte[] data;
            synchronized(ChannelCache.class){
                AtomicFile f=file(c,slot);
                if(f.getBaseFile().length()>LIMIT+28)return null;
                data=f.readFully();
            }
            if(data.length<28)return null;
            Cipher cipher=Vault.playlistCipher(Arrays.copyOf(data,12),slot);
            byte[] bytes=cipher.doFinal(data,12,data.length-12);
            try(DataInputStream in=new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(bytes)))){
                long time=in.readLong();
                if(time>now||now-time>=TTL||!url.equals(in.readUTF()))return null;
                int count=in.readInt();
                if(count<1||count>30000)return null;
                List<LiveList.Channel> rows=new ArrayList<>(count);
                for(int i=0;i<count;i++){
                    LiveList.Channel row=new LiveList.Channel(in.readUTF(),in.readUTF(),in.readUTF());
                    if(!LiveList.playable(row.url,true))return null;
                    row.guideId=in.readUTF();
                    rows.add(row);
                }
                try{
                    String guide=in.readUTF();
                    if(LiveList.secure(guide))for(LiveList.Channel row:rows)row.playlistGuide=guide;
                }catch(EOFException old){/* Existing snapshots have no guide metadata. */}
                if(!url.equals(Vault.read(c,slot)))return null;
                return new Snapshot(time,rows);
            }
        }catch(Exception ignored){return null;}
    }
}
