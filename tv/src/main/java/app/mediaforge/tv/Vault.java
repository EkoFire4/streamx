package app.mediaforge.tv;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

final class Vault {
    private static final String ALIAS="MediaForgeTV";
    private static SecretKey key() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if(ks.containsAlias(ALIAS))return (SecretKey)ks.getKey(ALIAS,null);
        KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build());
        return g.generateKey();
    }
    static synchronized Cipher playlistCipher(byte[] iv,String slot)throws Exception{
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        if(iv==null)cipher.init(Cipher.ENCRYPT_MODE,key());
        else cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,iv));
        cipher.updateAAD(("playlist-cache-v1:"+slot).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }
    static synchronized void save(Context c,String name,String value)throws Exception{
        SharedPreferences.Editor edit=c.getSharedPreferences("secure",0).edit();
        if(value==null)edit.remove(name);
        else{
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,key());
            cipher.updateAAD(name.getBytes(StandardCharsets.UTF_8));
            byte[] data=cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
            byte[] all=Arrays.copyOf(cipher.getIV(),12+data.length);
            System.arraycopy(data,0,all,12,data.length);
            edit.putString(name,Base64.encodeToString(all,Base64.NO_WRAP));
        }
        if(!edit.commit())throw new java.io.IOException();
    }
    static synchronized String read(Context c,String name)throws Exception{
        String s=c.getSharedPreferences("secure",0).getString(name,null);
        if(s==null)return null;
        byte[] all=Base64.decode(s,Base64.NO_WRAP);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,all,0,12));
        cipher.updateAAD(name.getBytes(StandardCharsets.UTF_8));
        return new String(cipher.doFinal(all,12,all.length-12),StandardCharsets.UTF_8);
    }
}
