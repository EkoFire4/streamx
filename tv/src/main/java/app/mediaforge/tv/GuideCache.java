package app.mediaforge.tv;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import javax.crypto.Cipher;

/** Encrypted programme snapshots, bound to a profile slot and the configured sources. */
final class GuideCache {
    static final long REFRESH=30*60000L, TTL=6*3600000L;
    private static final int LIMIT=2*1024*1024;
    private static AtomicFile file(Context context,String slot){
        if(!slot.matches("[a-zA-Z0-9_-]+"))throw new IllegalArgumentException();
        return new AtomicFile(new File(context.getCacheDir(),slot+".guide"));
    }
    static synchronized void clear(Context c,String slot){file(c,slot).delete();}
    static void save(Context c,String slot,String base,String url,String automatic,XmlGuide guide,long now){
        if(base==null||guide.listings.isEmpty())return;
        try{
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(DataOutputStream out=new DataOutputStream(new GZIPOutputStream(bytes))){
                out.writeLong(-now);out.writeUTF(base);out.writeUTF(url);
                out.writeInt(guide.aliases.size());
                for(var entry:guide.aliases.entrySet()){
                    out.writeUTF(entry.getKey());out.writeUTF(entry.getValue());
                }
                for(var row:guide.listings.entrySet()){
                    for(var show:row.getValue().values()){
                        out.writeBoolean(true);out.writeUTF(row.getKey());
                        out.writeLong(show.start);out.writeLong(show.end);out.writeUTF(show.title);out.writeUTF(show.description);
                        if(bytes.size()>LIMIT)return;
                    }
                }
                out.writeBoolean(false);
            }
            if(bytes.size()>LIMIT)return;
            Cipher cipher=Vault.playlistCipher(null,"guide:"+slot);
            byte[] data=cipher.doFinal(bytes.toByteArray());
            synchronized(GuideCache.class){
                if(!base.equals(Vault.read(c,slot)))return;
                String custom=Vault.read(c,slot+"-xmltv");
                if(!url.equals(custom==null?automatic:custom))return;
                AtomicFile f=file(c,slot);
                FileOutputStream stream=f.startWrite();
                try{
                    stream.write(cipher.getIV());stream.write(data);f.finishWrite(stream);
                }catch(IOException e){f.failWrite(stream);}
            }
        }catch(Exception ignored){/* A cache miss must not interrupt live playback. */}
    }
    static XmlGuide read(Context c,String slot,String url,long now){
        try{
            byte[] data;
            synchronized(GuideCache.class){
                AtomicFile f=file(c,slot);
                if(f.getBaseFile().length()>LIMIT+28)return null;
                data=f.readFully();
            }
            if(data.length<28)return null;
            Cipher cipher=Vault.playlistCipher(Arrays.copyOf(data,12),"guide:"+slot);
            byte[] bytes=cipher.doFinal(data,12,data.length-12);
            try(DataInputStream in=new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(bytes)))){
                XmlGuide guide=new XmlGuide();
                long version=in.readLong();
                long time=guide.cachedAt=Math.abs(version);
                if(time>now||now-time>=TTL||!in.readUTF().equals(Vault.read(c,slot))||!url.equals(in.readUTF()))return null;
                for(int n=in.readInt();n>0;n--)guide.aliases.put(in.readUTF(),in.readUTF());
                while(in.readBoolean()){
                    String id=in.readUTF();
                    long start=in.readLong(),end=in.readLong();
                    String title=in.readUTF(),description=version<0?in.readUTF():"";
                    if(end<=now)continue;
                    if(!guide.listings.containsKey(id))guide.listings.put(id,new TreeMap<>());
                    XmlGuide.Show show=new XmlGuide.Show(start,end,title);
                    show.description=description;guide.listings.get(id).put(start,show);
                }
                return guide.listings.isEmpty()?null:guide;
            }
        }catch(Exception ignored){return null;}
    }
}
