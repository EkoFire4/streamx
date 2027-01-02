package app.mediaforge.tv;

import android.content.Context;
import java.io.IOException;
import java.util.Objects;

/** Stable vault slots preserve the original playlist and its associated records. */
final class LiveProviders {
    static final int LIMIT=6;
    final Context context;
    final String base;
    LiveProviders(Context context,String profile){
        this.context=context;
        base=Profiles.shelf(profile,"live-playlist");
    }
    String slot(int i){
        if(i<0||i>=LIMIT)throw new IllegalArgumentException();
        return i==0?base:base+"-provider-"+i;
    }
    boolean exists(String key){return context.getSharedPreferences("secure",0).contains(key);}
    String active(){
        int selected=context.getSharedPreferences("live-selection",0).getInt(base,0);
        if(exists(slot(selected)))return slot(selected);
        for(int i=0;i<LIMIT;i++)if(exists(slot(i)))return slot(i);
        return base;
    }
    String label(String key)throws Exception{
        String custom=Vault.read(context,key+"-name");
        for(int i=0;i<LIMIT;i++)if(key.equals(slot(i)))
            return "Provider "+(i+1)+(custom==null?"":"   ·   "+custom);
        throw new IOException();
    }
    void select(String key)throws Exception{
        for(int i=0;i<LIMIT;i++)if(key.equals(slot(i))&&exists(key)){
            if(context.getSharedPreferences("live-selection",0).edit().putInt(base,i).commit())return;
        }
        throw new IOException();
    }
    String target(String url)throws Exception{
        String empty=null;
        for(int i=0;i<LIMIT;i++){
            String k=slot(i),saved=Vault.read(context,k);
            if(url.equals(saved))return k;
            if(empty==null&&saved==null)empty=k;
        }
        return empty;
    }
    void add(String key,String url)throws Exception{
        synchronized(Vault.class){
            if(!LiveList.secure(url)||!key.equals(target(url)))throw new IOException();
            Vault.save(context,key,url);
            select(key);
        }
    }
    void guide(String key,String expected,String url)throws Exception{
        synchronized(Vault.class){
            if(expected==null||!Objects.equals(expected,Vault.read(context,key))||!LiveList.secure(url))throw new IOException();
            Vault.save(context,key+"-xmltv",url);
        }
    }
    boolean compatibility(String slot){
        try{return exists(slot)&&"yes".equals(Vault.read(context,slot+"-http"));}
        catch(Exception ignored){return false;}
    }
    void compatibility(String slot,String expected,boolean enabled)throws Exception{
        synchronized(Vault.class){
            if(expected==null||!expected.equals(Vault.read(context,slot)))throw new IOException();
            Vault.save(context,slot+"-http",enabled?"yes":null);
        }
        ChannelCache.clear(context,slot);
    }
    void remove(String key)throws Exception{
        synchronized(Vault.class){
            for(String suffix:new String[]{"-health","-http","-name","-sort","-recent","-xmltv","-stars",""})
                Vault.save(context,key+suffix,null);
        }
        ChannelCache.clear(context,key);
        GuideCache.clear(context,key);
    }
}
