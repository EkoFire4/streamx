package app.mediaforge.tv;

import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

/** Profile records and PINs are sealed by the device's Android Keystore vault. */
final class Profiles {
    static final String RECORD="profiles-v1";
    static String active="owner";
    static boolean unlocked;
    static JSONArray all(Context c)throws Exception{
        String raw=Vault.read(c,RECORD);
        return raw==null?new JSONArray().put(new JSONObject().put("id","owner").put("name","Home")):new JSONArray(raw);
    }
    static String shelf(String id,String key){return "owner".equals(id)?key:"profile-"+id+"-"+key;}
    static JSONObject current(Context c)throws Exception{
        JSONArray list=all(c);
        for(int i=0;i<list.length();i++)if(active.equals(list.getJSONObject(i).getString("id")))return list.getJSONObject(i);
        throw new JSONException("Profile unavailable");
    }
    static boolean verify(Context c,String id,String pin)throws Exception{
        JSONArray list=all(c);
        for(int i=0;i<list.length();i++){
            JSONObject row=list.getJSONObject(i);
            if(!id.equals(row.getString("id")))continue;
            long now=System.currentTimeMillis();
            if(row.optLong("until")>now)throw new Api.Failure("Too many attempts. Wait a minute.");
            if(!row.has("pin"))return true;
            boolean ok=MessageDigest.isEqual(row.getString("pin").getBytes(StandardCharsets.UTF_8),pin.getBytes(StandardCharsets.UTF_8));
            int misses=ok?0:row.optInt("misses")+1;
            if(misses>=5){misses=0;row.put("until",now+60000);}
            row.put("misses",misses);
            Vault.save(c,RECORD,list.toString());
            return ok;
        }
        return false;
    }
    final Home h;
    Profiles(Home h){this.h=h;}
    void choose(){
        h.history.clear();
        unlocked=false;
        h.sidebar.setVisibility(View.GONE);
        h.screen("Who’s watching?","Choose a profile to open your library.");
        try{
            JSONArray list=all(h);
            for(int i=0;i<list.length();i++){
                JSONObject row=list.getJSONObject(i);
                String id=row.getString("id"),name=row.getString("name");
                TextView v=h.button(h.content,"●    "+name+(row.has("pin")?"     ·     PIN":""),()->{
                    if(!row.has("pin"))enter(id);
                    else{
                        h.go(this::choose,()->{
                            h.screen(name,"Enter your profile PIN");
                            EditText pin=number("PIN");
                            h.button(h.content,"Unlock",()->{
                                try{
                                    String code=pin.getText().toString();pin.setText("");
                                    if(verify(h,id,code))enter(id);
                                    else h.status.setText("Incorrect PIN. Try again.");
                                }catch(Exception e){h.problem(e);}
                            });
                            pin.requestFocus();
                        });
                    }
                });
                if(i==0)v.requestFocus();
            }
        }catch(Exception e){h.problem(e);}
    }
    void enter(String id){
        active=id;unlocked=true;
        h.sidebar.setVisibility(View.VISIBLE);
        h.root("movie");h.sidebar.focusActive();
        Updates.automatic(h);
    }
    EditText number(String hint){
        EditText field=h.input(hint,true);
        field.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(6)});
        return field;
    }
    void manage(){
        try{
            JSONObject row=current(h);
            h.screen("Profiles   /   "+row.getString("name"),"My List and progress are private. Downloads, settings and providers are shared.");
            h.button(h.content,"Switch profile   /   Lock",this::choose).requestFocus();
            h.button(h.content,"Edit name or PIN",()->h.go(this::manage,()->edit(false)));
            if(all(h).length()<6)h.button(h.content,"+   Create profile",()->h.go(this::manage,()->edit(true)));
        }catch(Exception e){h.problem(e);}
    }
    void edit(boolean create){
        try{
            JSONObject previous=current(h);
            h.screen(create?"New profile":"Edit profile","Use 4–6 digits. Leave both new PIN fields empty for no PIN. Forgotten PINs cannot be recovered.");
            EditText name=h.input("Profile name",false);
            name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(20)});
            if(!create)name.setText(previous.getString("name"));
            EditText old=!create&&previous.has("pin")?number("Current PIN"):null;
            EditText pin=number("New PIN (optional)"),confirm=number("Confirm new PIN");
            h.button(h.content,"Save profile",()->{
                try{
                    String label=name.getText().toString().trim(),code=pin.getText().toString();
                    if(label.isEmpty()||!code.matches("([0-9]{4,6})?")||!code.equals(confirm.getText().toString()))
                        throw new Api.Failure("Enter a name and matching PINs, or leave both new PINs blank.");
                    if(old!=null&&!verify(h,active,old.getText().toString()))throw new Api.Failure("Incorrect current PIN.");
                    JSONArray list=all(h);
                    if(create&&list.length()>=6)throw new Api.Failure("Six profiles already exist.");
                    String id=create?UUID.randomUUID().toString():active;
                    JSONObject updated=new JSONObject().put("name",label).put("id",id);
                    if(!code.isEmpty())updated.put("pin",code);
                    for(int i=0;i<list.length();i++){
                        JSONObject row=list.getJSONObject(i);
                        if(row.getString("id").equals(id))list.put(i,updated);
                        else if(label.equalsIgnoreCase(row.getString("name")))throw new Api.Failure("Choose a different name.");
                    }
                    if(create)list.put(updated);
                    Vault.save(h,RECORD,list.toString());
                    choose();
                }catch(Exception e){h.problem(e);}
            });
            name.requestFocus();
        }catch(Exception e){h.problem(e);}
    }
}
