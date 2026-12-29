package app.mediaforge.tv;

import android.app.AlertDialog;
import android.util.Base64;
import android.view.WindowManager;
import android.os.SystemClock;
import java.security.*;
import java.security.spec.*;
import java.nio.charset.StandardCharsets;
import javax.crypto.KeyAgreement;
import java.util.Locale;

final class LinkedTV {
    static final String SLOT="linked-browser-v1";
    static byte[] hash(byte[] input)throws Exception{
        return MessageDigest.getInstance("SHA-256").digest(input);
    }
    static String channel(byte[] key)throws Exception{return RemotePair.hex(hash(key));}
    static byte[] derive(PrivateKey privateKey,byte[] publicKey)throws Exception{
        KeyAgreement agree=KeyAgreement.getInstance("ECDH");
        agree.init(privateKey);
        agree.doPhase(KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(publicKey)),true);
        return hash(agree.generateSecret());
    }
    static KeyPair generate()throws Exception{
        KeyPairGenerator g=KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        return g.generateKeyPair();
    }
    static String check(byte[] key)throws Exception{
        return RemotePair.hex(hash(("compare:"+channel(key)).getBytes(StandardCharsets.UTF_8))).substring(0,8).toUpperCase(Locale.ROOT);
    }
    final Home h;
    boolean active,busy;
    LinkedTV(Home home){h=home;}
    boolean linked(){return h.getSharedPreferences("secure",0).contains(SLOT);}
    void start(){
        active=true;
        h.ui.removeCallbacks(poll);
        h.ui.postDelayed(poll,3000);
    }
    void stop(){active=false;h.ui.removeCallbacks(poll);}
    void manage(){
        h.screen("Linked browser","Open mediaforge-link.ekoile123.workers.dev/devices on your phone or laptop. One browser can manage this TV from both sites.");
        if(!linked()){
            h.button(h.content,"Link browser   ·   Show code",this::pair).requestFocus();
            return;
        }
        h.button(h.content,"Check for installs",()->checkInbox(true)).requestFocus();
        h.button(h.content,"Unlink browser",()->new AlertDialog.Builder(h)
            .setMessage("Stop accepting requests from this browser? Installed configurations will stay on the TV.")
            .setNegativeButton("Cancel",null).setPositiveButton("Unlink",(d,i)->{
                try{
                    String old=Vault.read(h,SLOT);
                    Vault.save(h,SLOT,null);
                    h.pool.execute(()->{try{RemotePair.exchange(channel(Base64.decode(old,2)),"revoke",null);}catch(Exception ignored){}});
                    manage();
                }catch(Exception e){h.problem(e);}
            }).show());
    }
    void pair(){
        AlertDialog dialog=new AlertDialog.Builder(h).setTitle("Link browser").setMessage("Getting a code…")
            .setNegativeButton("Cancel",null).create();
        h.pairingDialog=dialog;
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
        java.util.concurrent.atomic.AtomicBoolean closed=new java.util.concurrent.atomic.AtomicBoolean();
        dialog.setOnDismissListener(d->closed.set(true));
        h.pool.execute(()->{
            try{
                KeyPair keys=generate();
                byte[] random=new byte[5];new SecureRandom().nextBytes(random);
                String code=RemotePair.hex(random).toUpperCase(Locale.ROOT);
                String id=RemotePair.hex(hash(code.getBytes(StandardCharsets.UTF_8)));
                RemotePair.exchange(id,"offer",Base64.encodeToString(keys.getPublic().getEncoded(),2));
                h.ui.post(()->{if(dialog.isShowing())dialog.setMessage("Enter "+code.substring(0,5)+" "+code.substring(5)+" on your device. Code expires in 3 minutes.");});
                long end=SystemClock.elapsedRealtime()+Pairing.TTL;
                while(!closed.get()&&SystemClock.elapsedRealtime()<end){
                    Thread.sleep(3500);
                    if(closed.get())return;
                    String answer=RemotePair.exchange(id,"poll",null);
                    if(answer==null)continue;
                    byte[] key=derive(keys.getPrivate(),Base64.decode(answer,2));
                    String mark=check(key);
                    h.ui.post(()->{
                        if(!dialog.isShowing())return;
                        dialog.dismiss();
                        h.pairingDialog=new AlertDialog.Builder(h).setTitle("Compare   "+mark)
                            .setMessage("Allow only if your browser shows the same characters.")
                            .setNegativeButton("Cancel",null).setPositiveButton("Allow",(d,i)->enable(key)).show();
                        h.pairingDialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
                    });
                    return;
                }
                throw new java.io.IOException();
            }catch(Exception e){h.ui.post(()->{if(dialog.isShowing()){dialog.dismiss();h.problem(e);}});}
        });
    }
    void enable(byte[] key){
        h.screen("Link browser","Saving link…");
        h.work(()->{RemotePair.exchange(channel(key),"enable",null);return true;},ok->{
            Vault.save(h,SLOT,Base64.encodeToString(key,2));manage();
        });
    }
    final Runnable poll=new Runnable(){
        public void run(){
            if(!active)return;
            if(linked()&&Profiles.unlocked&&h.hasWindowFocus())checkInbox(false);
            h.ui.postDelayed(this,12000);
        }
    };
    void checkInbox(boolean manual){
        if(busy||!linked())return;
        busy=true;
        int version=h.revision;
        h.pool.execute(()->{
            try{
                String saved=Vault.read(h,SLOT);
                byte[] key=Base64.decode(saved,2);
                String data=RemotePair.exchange(channel(key),"take",null);
                String clear=data==null?null:RemotePair.decrypt(data,key,(byte)'D');
                h.ui.post(()->{
                    try{
                        if(!active||!Profiles.unlocked||!saved.equals(Vault.read(h,SLOT)))return;
                        if(clear==null){if(manual&&version==h.revision)h.status.setText("No pending installs.");return;}
                        int mode=clear.charAt(0)-'0';
                        String link=clear.substring(1);
                        if(mode==0)Rules.account(link);
                        else if(mode==1||mode==2)Addons.base(link);
                        else return;
                        if(!h.hasWindowFocus())return;
                        String name=new String[]{"MediaForge configuration","catalogue","stream add-on"}[mode];
                        h.pairingDialog=new AlertDialog.Builder(h).setTitle("Incoming "+name)
                            .setMessage("Review this request from your linked browser? Save only if you sent it.")
                            .setNegativeButton("Dismiss",null).setPositiveButton("Review",(d,i)->{
                                h.history.clear();h.go(h::settings,()->h.setup(mode,link));
                            }).show();
                        h.pairingDialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
                    }catch(Exception e){h.status.setText("Invalid installation request.");}
                });
            }catch(Exception e){if(manual)h.ui.post(()->{if(version==h.revision)h.problem(e);});}
            finally{h.ui.post(()->busy=false);}
        });
    }
}
