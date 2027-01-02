package app.mediaforge.tv;

import android.app.*;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.common.Player;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;
import java.io.*;

import java.util.*;

final class LiveTv {
    private final Home h;
    private final LiveProviders providers;
    private String key;
    private boolean alphabetical;
    private static final int PAGE=40;
    private final DataSource.Factory source;
    DataSource.Factory previewSource(boolean compatibility){
        return source==null?playbackSource(compatibility):source;
    }
    LiveTv(Home home){
        this(home,null);
    }
    static DataSource.Factory playbackSource(boolean compatibility){
        DefaultHttpDataSource.Factory http=new DefaultHttpDataSource.Factory()
            .setUserAgent(compatibility?"Mozilla/5.0 (Linux; Android 12; Android TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36":"Mozilla/5.0 (Linux; Android TV) Ekovia/4.66")
            .setAllowCrossProtocolRedirects(compatibility)
            .setConnectTimeoutMs(12000).setReadTimeoutMs(20000);
        if(!compatibility)return ()->new LiveRedirect(http.createDataSource());
        return new androidx.media3.datasource.ResolvingDataSource.Factory(http,spec->{
            if(!LiveList.playable(spec.uri.toString(),true)||spec.httpMethod!=androidx.media3.datasource.DataSpec.HTTP_METHOD_GET)
                throw new IOException("Unsupported live request");
            return spec.buildUpon().setHttpRequestHeaders(Collections.emptyMap()).build();
        });
    }
    LiveTv(Home home,DataSource.Factory factory){
        h=home;source=factory;
        providers=new LiveProviders(h,Profiles.active);
        key=providers.active();
    }
    private void confirmHttp(Runnable allow){
        new AlertDialog.Builder(h).setTitle("Allow HTTP playback for this provider?")
            .setMessage("Unencrypted channels and redirects may expose stream URLs, tokens or login details to others on the network. Use only with a trusted subscription and network.")
            .setNegativeButton("Cancel",null).setPositiveButton("Allow HTTP",(d,i)->allow.run())
            .show().getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }
    boolean allowHttp(){return providers.compatibility(key);}
    void manage(){
        h.screen("Live providers","Select a subscription to open it. Add up to six per profile.");
        try{
            for(int i=0;i<LiveProviders.LIMIT;i++){
                String slot=providers.slot(i);
                if(!providers.exists(slot))continue;
                TextView item=h.button(h.content,(slot.equals(key)?"●   ":"")+providers.label(slot),()->{
                    try{
                        providers.select(slot);
                        h.sidebar.select(8);h.history.clear();new LiveTv(h).show();
                    }catch(Exception e){h.problem(e);}
                });
                if(slot.equals(key))item.requestFocus();
            }
            TextView add=h.button(h.content,"Add or manage playlist",()->h.go(this::manage,this::setup));
            if(!providers.exists(key))add.requestFocus();
            if(!providers.exists(key))return;
            boolean enabled=providers.compatibility(key);
            String slot=key,expected=Vault.read(h,key);
            h.button(h.content,"Refresh channels now",()->load(expected,false));
            Runnable toggle=()->{
                try{
                    providers.compatibility(slot,expected,!enabled);
                    h.sidebar.select(8);h.history.clear();new LiveTv(h).show();
                }catch(Exception e){h.problem(e);}
            };
            h.button(h.content,"HTTP playback compatibility   ·   "+(enabled?"On":"Off"),()->{
                if(enabled)toggle.run();else confirmHttp(toggle);
            });
            h.button(h.content,"Reset channel ratings",()->new AlertDialog.Builder(h)
                .setTitle("Clear this provider’s playback ratings?")
                .setMessage("Clears the last seven days of ratings for this profile. Your favourites and recent channels stay saved.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Clear",(dialog,which)->{
                    try{
                        synchronized(Vault.class){
                            historyGeneration++;
                            Vault.save(h,slot+"-health",null);
                        }
                        history=new FeedHistory(null,0);
                        health=new FeedHealth();
                        h.status.setText("Channel ratings cleared.");
                    }catch(Exception e){h.problem(e);}
                }).show());
            h.button(h.content,"Rename current provider",()->h.go(this::manage,()->{
                h.screen("Provider name","Use a nickname without account details.");
                EditText name=h.input("Provider nickname",false);
                h.button(h.content,"Save name",()->{
                    String value=name.getText().toString().trim();
                    if(value.length()>28||value.contains("://")){h.status.setText("Use up to 28 characters without links.");return;}
                    try{Vault.save(h,key+"-name",value.isEmpty()?null:value);h.onBackPressed();}
                    catch(Exception e){h.problem(e);}
                });
                name.requestFocus();
            }));
            h.button(h.content,alphabetical?"Channel order   ·   A–Z   /   Restore provider order":"Channel order   ·   Provider   /   Sort A–Z",()->{
                try{
                    Vault.save(h,key+"-sort",alphabetical?null:"az");
                    h.sidebar.select(8);h.history.clear();new LiveTv(h).show();
                }catch(Exception e){h.problem(e);}
            });
        }catch(Exception e){h.problem(e);}
    }
    void guideSettings(){
        h.screen("Guide settings","Opening active playlist…");
        int revision=h.revision;
        h.pool.execute(()->{
            try{
                String url=Vault.read(h,key);
                if(url==null){h.ui.post(()->{if(revision==h.revision)manage();});return;}
                ChannelCache.Snapshot saved=ChannelCache.read(h,key,url,System.currentTimeMillis());
                List<LiveList.Channel> channels=saved==null?new PlaylistFetch().run(url,s->{},allowHttp()):saved.rows;
                h.ui.post(()->{
                    if(revision!=h.revision)return;
                    all=channels;
                    new GuideScreen(h,key,this,channels,0).edit("Select a guide for this provider.");
                });
            }catch(Exception e){h.ui.post(()->{if(revision==h.revision)h.status.setText("Open Live TV to refresh the channel list first.");});}
        });
    }
    void sports(){
        h.screen("Sports Hub","Opening fixtures…");
        Snapshot warm=h.liveSnapshot;
        int revision=h.revision;
        h.pool.execute(()->{
            try{
                String url=Vault.read(h,key);
                if(url!=null){
                    long now=System.currentTimeMillis();
                    boolean reuse=warm!=null&&warm.valid(key,url,"az".equals(Vault.read(h,key+"-sort")),allowHttp(),now);
                    ChannelCache.Snapshot snapshot=reuse?new ChannelCache.Snapshot(warm.time,warm.channels):ChannelCache.read(h,key,url,now);
                    if(snapshot!=null){
                        all=snapshot.rows;
                        for(LiveList.Channel row:all)id(row);
                        restoreHistory(readHistory(key),url,all);
                        String guideUrl=Vault.read(h,key+"-xmltv");
                        if(guideUrl==null){
                            String link=all.get(0).playlistGuide;
                            guideUrl=link!=null&&LiveList.sameProvider(url,link)?link:XmlGuide.automatic(url);
                        }
                        if(guideUrl==null&&reuse&&warm.guideSource==null)guide=warm.listings;
                        if(guideUrl!=null){
                            if(reuse&&guideUrl.equals(warm.guideSource)&&warm.listings!=null&&now-warm.listings.cachedAt<GuideCache.TTL)
                                guide=warm.listings;
                            else guide=GuideCache.read(h,key,guideUrl,now);
                        }
                    }
                }
            }catch(Exception ignored){/* Fixtures are independent of the TV provider. */}
            h.ui.post(()->{
                if(revision==h.revision)new MatchCentre(h,this,all==null?Collections.emptyList():all).open();
            });
        });
    }
    // One activity-scoped list. Never retain views, players or navigation callbacks.
    static final class Snapshot {
        final String slot,url;
        final boolean sorted,http;
        final long time;
        final List<LiveList.Channel> channels;
        XmlGuide listings;
        String guideSource;
        Snapshot(String slot,String url,boolean sorted,boolean http,long time,List<LiveList.Channel> channels){
            this.slot=slot;this.url=url;this.sorted=sorted;this.http=http;this.time=time;this.channels=channels;
        }
        boolean valid(String key,String saved,boolean order,boolean compatibility,long now){
            return slot.equals(key)&&url.equals(saved)&&sorted==order&&http==compatibility&&now>=time&&now-time<3600000L;
        }
    }
    void rememberGuide(XmlGuide data,String source){
        guide=data;
        if(data!=null&&data.cachedAt==0)data.cachedAt=System.currentTimeMillis();
        Snapshot snap=h.liveSnapshot;
        if(snap!=null&&snap.slot.equals(key)&&(snap.channels==all||data==null)){
            snap.listings=data;snap.guideSource=source;
        }
    }
    void show(){
        try{
            alphabetical="az".equals(Vault.read(h,key+"-sort"));
            String saved=Vault.read(h,key);
            if(saved==null)setup();
            else {
                Snapshot warm=h.liveSnapshot;
                long now=System.currentTimeMillis();
                if(warm!=null&&warm.valid(key,saved,alphabetical,allowHttp(),now)){
                    all=warm.channels;cached=true;
                    restoreHistory(readHistory(key),saved,all);
                    browse(all,0);
                    new GuideScreen(h,key,this,all,0).preload();
                }else if(ChannelCache.available(h,key)){
                    h.screen("Live TV","Opening saved channels…");
                    int revision=h.revision;
                    h.pool.execute(()->{
                        ChannelCache.Snapshot disk=ChannelCache.read(h,key,saved,now);
                        FeedHistory history=readHistory(key);
                        if(disk!=null){
                            if(alphabetical)Collections.sort(disk.rows,(a,b)->a.name.compareToIgnoreCase(b.name));
                            for(var row:disk.rows)id(row);
                        }
                        h.ui.post(()->{
                            if(h.revision!=revision)return;
                            if(disk==null||now<disk.time||now-disk.time>=3600000L){load(saved,false);return;}
                            all=disk.rows;cached=true;
                            restoreHistory(history,saved,all);
                            h.liveSnapshot=new Snapshot(key,saved,alphabetical,allowHttp(),disk.time,all);
                            browse(all,0);
                            new GuideScreen(h,key,this,all,0).preload();
                        });
                    });
                }else load(saved,false);
            }
        }catch(Exception e){setup();h.status.setText("Unable to open the saved playlist.");}
    }
    private void setup(){
        h.screen("Live TV","Add an authorised HTTPS M3U or HLS link. Existing providers are kept.");
        try{if(providers.exists(key))h.status.setText(providers.label(key)+"    ·    Add another provider or manage this one.");}
        catch(Exception e){h.problem(e);}
        EditText input=h.input("Private playlist URL",true);
        h.button(h.content,"Saved providers",()->h.go(this::setup,this::manage));
        h.button(h.content,"Add playlist",()->{
            String url=input.getText().toString().trim();
            if(!LiveList.secure(url)){h.status.setText("Use an HTTPS address without embedded user information.");return;}
            input.setText("");
            load(url,true);
        });
        h.button(h.content,"Use Xtream Codes",()->h.go(this::setup,this::xtream));
        h.button(h.content,"Sports Hub   ·   Match Centre",()->h.go(this::setup,new MatchCentre(h,this,Collections.emptyList())::open));
        h.button(h.content,"Link a browser   ·   Send from Ekovia Connect",()->h.go(this::setup,h.linkedTV::manage));
        if(h.getSharedPreferences("secure",0).contains(key)){
            h.button(h.content,"Clear recently watched channels",()->new AlertDialog.Builder(h)
                .setMessage("Clear recent channels for this profile?").setNegativeButton("Cancel",null)
                .setPositiveButton("Clear",(d,i)->{
                    try{Vault.save(h,key+"-recent",null);h.history.clear();setup();h.status.setText("Recently watched cleared.");}
                    catch(Exception e){h.problem(e);}
                }).show());
            h.button(h.content,"Reload saved playlist",this::show);
            h.button(h.content,"Remove playlist",()->new AlertDialog.Builder(h)
                .setMessage("Remove this provider, its guide, favourites and history from this profile?")
                .setNegativeButton("Cancel",null).setPositiveButton("Remove",(dialog,id)->{
                    try{providers.remove(key);h.sidebar.select(8);h.history.clear();new LiveTv(h).show();}
                    catch(Exception e){h.problem(e);}
                }).show());
        }
        input.requestFocus();
    }
    private void xtream(){
        h.screen("Xtream Codes","Use the HTTPS server address with port. Requires HLS playlist export.");
        EditText server=h.input("https://provider.example:443",false);
        EditText user=h.input("Username",true),pass=h.input("Password",true);
        h.button(h.content,"Connect and import",()->{
            try{
                String url=LiveList.xtream(server.getText().toString(),user.getText().toString(),pass.getText().toString());
                user.setText("");pass.setText("");load(url,true);
            }catch(Exception e){h.status.setText("Check the HTTPS server address, username and password.");}
        });
        server.requestFocus();
    }
    static List<LiveList.Channel> fetch(String url)throws Exception{
        return new PlaylistFetch().run(url,message->{});
    }
    private boolean cached;
    private void offerSaved(String url,boolean save,PlaylistFetch request){
        if(save||!ChannelCache.available(h,key))return;
        h.button(h.content,"Open last channel list",()->{
            request.cancel();
            h.screen("Live TV","Opening saved channels…");
            h.button(h.content,"Cancel",this::setup).requestFocus();
            int revision=h.revision;
            String slot=key;
            h.pool.execute(()->{
                ChannelCache.Snapshot snapshot=ChannelCache.read(h,slot,url,System.currentTimeMillis());
                FeedHistory saved=readHistory(slot);
                if(snapshot!=null){
                    if(alphabetical)Collections.sort(snapshot.rows,(a,b)->a.name.compareToIgnoreCase(b.name));
                    for(LiveList.Channel row:snapshot.rows)id(row);
                }
                h.ui.post(()->{
                    if(revision!=h.revision)return;
                    if(snapshot==null){
                        h.screen("Live TV","Saved list unavailable. Refresh this provider.");
                        h.button(h.content,"Refresh",this::show).requestFocus();
                        h.button(h.content,"Back to setup",this::setup);
                        return;
                    }
                    restoreHistory(saved,url,snapshot.rows);
                    cached=true;all=snapshot.rows;guide=null;category="All channels";favouritesOnly=false;
                    browse(all,0);
                    new GuideScreen(h,key,this,all,0).preload();
                });
            });
        });
    }
    private void load(String url,boolean save){load(url,save,false);}
    private void load(String url,boolean save,boolean allowHttp){
        h.history.clear();
        h.screen("Live TV","Loading channels…");
        PlaylistFetch request=new PlaylistFetch();
        h.button(h.content,"Cancel",()->{request.cancel();setup();}).requestFocus();
        offerSaved(url,save,request);
        int revision=h.revision;
        h.pool.execute(()->{
            try{
                String target=save?providers.target(url):key;
                if(target==null)throw new Api.Failure("Six providers saved. Remove one before adding another.");
                boolean sort="az".equals(Vault.read(h,target+"-sort"));
                List<LiveList.Channel> channels=request.run(url,message->{
                    if(h.revision!=revision){request.cancel();return;}
                    h.ui.post(()->{if(h.revision==revision)h.status.setText(message);});
                },allowHttp||providers.compatibility(target));
                List<LiveList.Channel> original=new ArrayList<>(channels);
                if(sort&&channels.size()>1)Collections.sort(channels,(a,b)->a.name.compareToIgnoreCase(b.name));
                for(LiveList.Channel c:channels)id(c);
                FeedHistory saved=readHistory(target);
                h.runOnUiThread(()->{
                    if(h.revision!=revision)return;
                    try{
                        if(save)providers.add(target,url);
                        if(allowHttp)providers.compatibility(target,url,true);
                        restoreHistory(saved,url,channels);
                        key=target;alphabetical=sort;cached=false;
                        h.pool.execute(()->ChannelCache.save(h,target,url,original));
                        all=channels;guide=null;category="All channels";favouritesOnly=false;
                        h.liveSnapshot=new Snapshot(key,url,alphabetical,allowHttp(),System.currentTimeMillis(),channels);
                        browse(channels,0);
                        new GuideScreen(h,key,this,channels,0).preload();
                    }catch(Exception e){setup();h.status.setText("Could not save this playlist.");}
                });
            }catch(Exception e){
                h.runOnUiThread(()->{
                    if(h.revision!=revision)return;
                    if(!allowHttp&&e instanceof LiveList.InvalidPlaylist&&e.getMessage().contains("HTTP streams detected")){
                        h.screen("Live TV","This playlist only returned HTTP streams.");
                        h.button(h.content,"HTTP playback compatibility",()->confirmHttp(()->load(url,save,true)));
                        h.button(h.content,"Back to setup",this::setup).requestFocus();
                        return;
                    }
                    if(e instanceof PlaylistFetch.Timeout){
                        h.screen("Live TV",LiveList.problem(e));
                        h.button(h.content,"Retry playlist",()->load(url,save,allowHttp)).requestFocus();
                        offerSaved(url,save,request);
                        h.button(h.content,"Back to setup",this::setup);
                        return;
                    }
                    setup();
                    h.status.setText(e instanceof Api.Failure?e.getMessage():
                        LiveList.problem(e));
                });
            }
        });
    }
    List<LiveList.Channel> all;
    XmlGuide guide;
    Runnable refreshGuideRows=()->{};
    void playSport(List<LiveList.Channel> rows,int position,Runnable back){
        Session session=new Session(rows,position);
        session.returnSport=back;
        session.open();
    }
    void playGuide(List<LiveList.Channel> rows,int position,GuideScreen screen){
        Session session=new Session(rows,position);
        session.returnGuide=screen;
        session.open();
    }
    private final Set<String> stars=new HashSet<>();
    private boolean favouritesOnly;
    private String category="All channels";
    private static String id(LiveList.Channel c){
        if(c.favouriteId!=null)return c.favouriteId;
        try{
            byte[] hash=java.security.MessageDigest.getInstance("SHA-256").digest(
                c.url.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return c.favouriteId=android.util.Base64.encodeToString(hash,android.util.Base64.NO_WRAP);
        }catch(java.security.NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    boolean starred(LiveList.Channel c){return !stars.isEmpty()&&stars.contains(id(c));}
    private boolean toggle(LiveList.Channel c){
        String token=id(c);
        boolean added=stars.add(token);
        if(!added)stars.remove(token);
        try{
            Vault.save(h,key+"-stars",android.text.TextUtils.join(",",stars));
            return true;
        }catch(Exception e){
            if(added)stars.remove(token);else stars.add(token);
            Toast.makeText(h,"Could not save favourites",Toast.LENGTH_SHORT).show();
            return false;
        }
    }
    private void categories(List<LiveList.Channel> current,int selected){
        Set<String> groups=new TreeSet<>();
        for(LiveList.Channel c:all)if(!c.group.isEmpty())groups.add(c.group);
        List<String> menu=new ArrayList<>(Arrays.asList("All channels","★ Favourites","Manage playlist"));
        menu.addAll(groups);
        new AlertDialog.Builder(h).setTitle("Live TV").setItems(menu.toArray(new String[0]),(dialog,i)->{
            if(i==2){h.go(()->browse(current,selected),this::setup);return;}
            if(i==0){category=menu.get(0);favouritesOnly=false;browse(all,0);return;}
            List<LiveList.Channel> matches=new ArrayList<>();
            for(LiveList.Channel c:all)
                if(i==1?starred(c):menu.get(i).equals(c.group))matches.add(c);
            if(matches.isEmpty()){h.status.setText("Press Right on a channel to save it to favourites.");return;}
            category=menu.get(i);favouritesOnly=i==1;browse(matches,0);
        }).show();
    }
    private void search(){
        h.screen("Search Live TV","Search all channels by name or group. Use several words in any order.");
        EditText input=h.input("Channel or group",false);
        Runnable submit=()->{
            String term=input.getText().toString().trim();
            if(ChannelIndex.normalize(term).isEmpty()){h.status.setText("Enter a channel or group.");return;}
            List<LiveList.Channel> matches=ChannelIndex.search(all,term);
            if(matches.isEmpty()){h.status.setText("No channels found. Try fewer words.");return;}
            favouritesOnly=false;category="Search results";
            browse(matches,0);
        };
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        input.setOnEditorActionListener((v,action,event)->{
            if(action!=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH)return false;
            submit.run();return true;
        });
        h.button(h.content,"Find channels",submit);
        input.requestFocus();
    }
    private void remember(LiveList.Channel c){
        try{
            String saved=Vault.read(h,key+"-recent");
            Vault.save(h,key+"-recent",android.text.TextUtils.join(",",ChannelIndex.remember(saved,id(c))));
        }catch(Exception ignored){Toast.makeText(h,"Recent channels could not be saved",Toast.LENGTH_SHORT).show();}
    }
    private void recent(){
        try{
            String saved=Vault.read(h,key+"-recent");
            Map<String,LiveList.Channel> byId=new HashMap<>();
            for(LiveList.Channel c:all)byId.put(id(c),c);
            List<LiveList.Channel> matches=new ArrayList<>();
            if(saved!=null)for(String token:saved.split(",")){
                LiveList.Channel c=byId.get(token);
                if(c!=null)matches.add(c);
            }
            if(matches.isEmpty()){h.status.setText("Watch a channel to add it to Recently watched.");return;}
            category="Recently watched";favouritesOnly=false;
            browse(matches,0);
        }catch(Exception e){h.problem(e);}
    }
    private void styleChannel(TextView row,LiveList.Channel item,int number){
        String title=(starred(item)?"★   ":"")+item.name;
        String sub=item.group;
        int rating=health.score(item.url);
        if(rating!=0)sub=(rating>0?"Played smoothly":"Recent issue")+(sub.isEmpty()?"":"   ·   "+sub);
        if(guide!=null){
            XmlGuide.Show show=guide.at(guide.resolve(item),System.currentTimeMillis(),false);
            if(show!=null)sub=(sub.isEmpty()?"":sub+"    ·    ")+"Now   "+show.title;
        }
        android.text.SpannableString label=new android.text.SpannableString(title+(sub.isEmpty()?"":"\n"+sub));
        if(!sub.isEmpty()){
            label.setSpan(new android.text.style.RelativeSizeSpan(.84f),title.length()+1,label.length(),0);
            label.setSpan(new android.text.style.ForegroundColorSpan(Home.MUTED),title.length()+1,label.length(),0);
        }
        row.setText(label);
        row.setTextColor(Home.WHITE);
        row.setMaxLines(sub.isEmpty()?1:2);
        row.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.setCompoundDrawables(new SourceBadge(h,String.format(Locale.US,"%02d",number),true),null,null,null);
        row.setCompoundDrawablePadding(h.dp(12));
        row.setContentDescription(number+"   "+label);
        row.setOnFocusChangeListener((v,on)->{
            android.graphics.drawable.GradientDrawable bg=h.bg(on?0xff263950:0xff131e2c);
            if(on)bg.setStroke(h.dp(2),h.posterFocus());
            row.setBackground(bg);
        });
        row.getOnFocusChangeListener().onFocusChange(row,row.isFocused());
    }
    void browse(List<LiveList.Channel> channels,int selected){
        if(all==null)all=channels;
        stars.clear();
        try{
            String saved=Vault.read(h,key+"-stars");
            if(saved!=null&&!saved.isEmpty())Collections.addAll(stars,saved.split(","));
        }catch(Exception e){h.screen("Live TV","Unable to open favourite channels.");return;}
        int start=selected/PAGE*PAGE,end=Math.min(start+PAGE,channels.size());
        String provider;
        try{provider=providers.label(key);}catch(Exception e){provider="Live TV";}
        h.screen("Live TV   /   "+provider,(cached?"Saved list   ·   ":"")+category+"    ·    "+(start+1)+"–"+end+" of "+channels.size()+" channels   ·   OK to watch   ·   Right to favourite");
        LinearLayout tools=h.line(true);h.content.addView(tools);
        h.compactAction(h.button(tools,"TV guide",()->h.go(()->browse(channels,selected),
            ()->new GuideScreen(h,key,this,channels,selected).open())));
        h.compactAction(h.button(tools,"Categories   ▾",()->categories(channels,selected)));
        h.compactAction(h.button(tools,"Search",()->{
            String prior=category;
            boolean wasStars=favouritesOnly;
            h.go(()->{category=prior;favouritesOnly=wasStars;browse(channels,selected);},this::search);
        }));
        h.compactAction(h.button(tools,"Recent",this::recent));
        if(start>0)h.button(h.content,"Previous channels",()->browse(channels,start-1));
        List<Runnable> updates=new ArrayList<>();
        for(int i=start;i<end;i++){
            LiveList.Channel item=channels.get(i);
            int index=i;
            TextView v=h.button(h.content,item.name,
                ()->new Session(channels,index).open());
            View.OnKeyListener vertical=h.verticalKeys(h.content);
            v.setOnKeyListener((view,k,event)->{
                if(k!=KeyEvent.KEYCODE_DPAD_RIGHT)return vertical.onKey(view,k,event);
                if(event.getAction()==0&&event.getRepeatCount()==0&&toggle(item)){
                    if(favouritesOnly&&!starred(item)){
                        channels.remove(index);
                        if(channels.isEmpty()){category="All channels";favouritesOnly=false;browse(all,all.indexOf(item));}
                        else browse(channels,Math.min(index,channels.size()-1));
                    }else styleChannel(v,item,index+1);
                }
                return true;
            });
            styleChannel(v,item,index+1);
            updates.add(()->styleChannel(v,item,index+1));
            if(i==selected)v.requestFocus();
        }
        refreshGuideRows=()->{for(Runnable update:updates)update.run();};
        if(!updates.isEmpty()){
            int revision=h.revision;
            h.ui.postDelayed(new Runnable(){
                public void run(){
                    if(h.revision!=revision)return;
                    if(guide!=null)refreshGuideRows.run();
                    h.ui.postDelayed(this,30000);
                }
            },30000);
        }
        if(end<channels.size())h.button(h.content,"More channels",()->browse(channels,end));
    }
    static boolean preferHls(String url){
        String path=android.net.Uri.parse(url).getPath();
        if(path==null)return true;
        String lower=path.toLowerCase(Locale.ROOT);
        return !(lower.endsWith(".ts")||lower.endsWith(".mpegts")||lower.endsWith(".mp4"));
    }
    static String reason(PlaybackException error){
        for(Throwable t=error;t!=null;t=t.getCause()){
            if(t instanceof androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException){
                int code=((androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)t).responseCode;
                return "Provider HTTP "+code;
            }
            if(t instanceof javax.net.ssl.SSLPeerUnverifiedException)return "Channel certificate name mismatch";
            if(t instanceof javax.net.ssl.SSLException){
                for(Throwable cause=t;cause!=null;cause=cause.getCause()){
                    if(cause instanceof java.security.cert.CertificateExpiredException||
                        cause instanceof java.security.cert.CertificateNotYetValidException)return "Check TV clock or certificate date";
                    if(cause instanceof java.security.cert.CertificateException)return "Channel certificate untrusted";
                }
                return "Channel TLS negotiation failed";
            }
            if(t instanceof java.net.ConnectException)return "Connection refused or unreachable";
            if(t instanceof java.net.NoRouteToHostException)return "No route to channel server";
            if(t instanceof java.net.SocketTimeoutException)return "Channel timed out";
            if(t instanceof java.net.SocketException)return "Channel connection interrupted";
            if(t instanceof java.io.EOFException)return "Stream closed early";
            if(t instanceof java.net.UnknownHostException)return "Channel host unreachable";
        }
        switch(error.errorCode){
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED:return "Channel connection failed";
            case PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED:
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED:
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED:return "Unknown stream format";
            case PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED:return "Unsupported codec";
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT:return "Channel timed out";
            default:return "Playback error "+error.errorCode;
        }
    }
    // Object identity keeps hints local to this loaded playlist, without saving any URLs.
    static String diagnostic(PlaybackException error,boolean hls){
        String stage=LiveRedirect.stage(error);
        return (hls?"HLS":"Direct")+" · "+error.errorCode+" · "+reason(error)+(stage.isEmpty()?"":"\n"+stage);
    }
    FeedHealth health=new FeedHealth();
    private FeedHistory history;
    private String playlistUrl;
    private volatile long historyGeneration;
    private FeedHistory readHistory(String slot){
        try{return new FeedHistory(Vault.read(h,slot+"-health"),System.currentTimeMillis());}
        catch(Exception ignored){return new FeedHistory(null,0);}
    }
    private void restoreHistory(FeedHistory saved,String url,List<LiveList.Channel> rows){
        playlistUrl=url;
        history=saved;
        health=new FeedHealth();
        for(LiveList.Channel row:rows)health.restore(row.url,saved.score(row.favouriteId));
    }
    private void rate(String url,boolean smooth){
        if(smooth)health.stable(url);else health.failed(url);
        if(history==null||h.pool.isShutdown())return;
        history.put(id(new LiveList.Channel("","",url)),health.score(url),System.currentTimeMillis());
        String data=history.encode(),slot=key,expected=playlistUrl;
        long generation=++historyGeneration;
        h.pool.execute(()->{
            try{
                synchronized(Vault.class){
                    if(generation==historyGeneration&&expected.equals(Vault.read(h,slot)))
                        Vault.save(h,slot+"-health",data);
                }
            }catch(Exception ignored){/* Playback can continue with in-memory ratings. */}
        });
    }
    final Map<LiveList.Channel,Boolean> renderedFormats=new WeakHashMap<>();
    AlertDialog formatDialog;
    private final class Session implements Player.Listener {
        final List<LiveList.Channel> channels;
        final Dialog dialog=new Dialog(h,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        final PlayerView view=new PlayerView(h);
        final LivePanel banner=new LivePanel(h);
        final ExoPlayer player=new ExoPlayer.Builder(h)
            .setLoadControl(new androidx.media3.exoplayer.DefaultLoadControl.Builder()
                .setBufferDurationsMs(18000,45000,2500,6500).build())
            .setMediaSourceFactory(
            new DefaultMediaSourceFactory(source!=null?source:playbackSource(providers.compatibility(key)))).build();
        GuideScreen returnGuide;
        Runnable returnSport;
        int index;
        int previous=-1,cursor=-1,attempts;
        final LinkedHashSet<String> report=new LinkedHashSet<>();
        boolean recorded,pending,closed,stalled,hls,switched;
        String backup;
        boolean manual;
        long lastPosition;
        final Runnable progress=new Runnable(){
            public void run(){
                if(closed||pending||!player.isPlaying())return;
                long now=player.getCurrentPosition();
                if(now==lastPosition){
                    player.stop();
                    stalled=true;rate(feed(),false);
                    scheduleRetry();
                    return;
                }
                lastPosition=now;
                h.ui.postDelayed(this,12000);
            }
        };
        @Override public void onIsPlayingChanged(boolean playing){
            h.ui.removeCallbacks(progress);
            if(playing&&!closed){
                lastPosition=player.getCurrentPosition();
                h.ui.postDelayed(progress,12000);
            }
        }
        final Runnable reconnect=()->{
            if(!closed&&pending)start();
        };
        String feed(){return backup==null?channels.get(index).url:backup;}
        final Runnable reset=()->{
            attempts=0;
            if(!closed&&recorded&&player.isPlaying())rate(feed(),true);
        };
        final Runnable watchdog=()->{
            if(!closed&&player.getPlaybackState()==Player.STATE_BUFFERING){
                player.stop();
                stalled=true;rate(feed(),false);
                if(report.size()<6)report.add((hls?"HLS":"Direct")+" · Buffering timeout");
                if(!switched&&hasAlternate()){
                    switched=true;hls=!hls;start();
                }else scheduleRetry();
            }
        };
        Session(List<LiveList.Channel> list,int start){channels=list;index=start;}
        void open(){
            h.liveDialog=dialog;
            view.setUseController(false);view.setPlayer(player);
            view.setKeepScreenOn(true);
            view.addView(banner,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
            dialog.setContentView(view);
            dialog.setOnDismissListener(d->{
                closed=true;cancelTimers();banner.stop();
                if(formatDialog!=null)formatDialog.dismiss();
                player.removeListener(this);view.setPlayer(null);player.release();
                if(h.liveDialog==dialog)h.liveDialog=null;
            });
            dialog.setOnKeyListener((d,k,event)->{
                if(event.getAction()!=KeyEvent.ACTION_DOWN)return false;
                if(cursor>=0){
                    if(k==KeyEvent.KEYCODE_BACK){cursor=-1;info();return true;}
                    if(k==KeyEvent.KEYCODE_DPAD_LEFT||k==KeyEvent.KEYCODE_DPAD_RIGHT||
                        k==KeyEvent.KEYCODE_DPAD_UP||k==KeyEvent.KEYCODE_DPAD_DOWN){
                        int step=(k==KeyEvent.KEYCODE_DPAD_LEFT||k==KeyEvent.KEYCODE_DPAD_UP)?-1:1;
                        cursor=(cursor+step+channels.size())%channels.size();
                        info();return true;
                    }
                    if(k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER){
                        int target=cursor;cursor=-1;
                        if(target==index)formats();else tune(target);
                        return true;
                    }
                }
                if(event.getRepeatCount()>0)return true;
                switch(k){
                    case KeyEvent.KEYCODE_DPAD_UP:case KeyEvent.KEYCODE_CHANNEL_UP:
                        tune((index+1)%channels.size());return true;
                    case KeyEvent.KEYCODE_DPAD_DOWN:case KeyEvent.KEYCODE_CHANNEL_DOWN:
                        tune((index+channels.size()-1)%channels.size());return true;
                    case KeyEvent.KEYCODE_DPAD_LEFT:
                        if(previous>=0)tune(previous);else info();
                        return true;
                    case KeyEvent.KEYCODE_DPAD_RIGHT:
                        if(channels.size()==1){formats();return true;}
                        cursor=index;
                        info();return true;
                    case KeyEvent.KEYCODE_DPAD_CENTER:case KeyEvent.KEYCODE_ENTER:
                        if(pending||stalled||player.getPlayerError()!=null||player.getPlaybackState()==Player.STATE_ENDED)tune(index);
                        else info();
                        return true;
                    case KeyEvent.KEYCODE_BACK:
                        dialog.dismiss();
                        if(returnSport!=null)returnSport.run();else if(returnGuide!=null)returnGuide.resume(index);else browse(channels,index);
                        return true;
                    default:return false;
                }
            });
            player.setAudioAttributes(AudioAttributes.DEFAULT,true);
            player.addListener(this);
            dialog.show();tune(index);
        }
        @Override public void onRenderedFirstFrame(){
            if(!recorded&&player.getCurrentMediaItem()!=null){
                recorded=true;
                if(backup==null)renderedFormats.put(channels.get(index),hls);
                remember(channels.get(index));
            }
        }
        void cancelTimers(){
            h.ui.removeCallbacks(progress);h.ui.removeCallbacks(reconnect);h.ui.removeCallbacks(watchdog);h.ui.removeCallbacks(reset);
            pending=false;
        }
        void formats(){
            if(closed||formatDialog!=null)return;
            info();
            formatDialog=new AlertDialog.Builder(h)
                .setTitle("Playback format  ·  "+(hls?"HLS":"Direct"))
                .setItems(new String[]{"Auto · retry detection","HLS","Direct · MPEG-TS","Connection report"},(d,choice)->{
                    if(closed)return;
                    if(choice==3){
                        new AlertDialog.Builder(h).setTitle("Live TV · Connection report")
                            .setMessage(report.isEmpty()?"No playback errors for this channel.":android.text.TextUtils.join("\n\n",report))
                            .setPositiveButton("Close",null).show();
                        return;
                    }
                    if(choice==0){
                        renderedFormats.remove(channels.get(index));
                        tune(index);
                    }else{
                        manual=true;backup=null;attempts=0;
                        switched=true;
                        hls=choice==1;
                        start();
                    }
                }).setNegativeButton("Cancel",null).create();
            formatDialog.setOnDismissListener(d->formatDialog=null);
            formatDialog.show();
        }
        void tune(int target){
            cursor=-1;
            if(target!=index){report.clear();previous=index;index=target;}
            attempts=0;
            backup=null;manual=false;switched=false;
            Boolean known=renderedFormats.get(channels.get(index));
            hls=known!=null?known:preferHls(channels.get(index).url);
            start();
        }
        boolean hasAlternate(){
            String url=channels.get(index).url;
            return !LiveEndpoint.variant(url,hls).equals(LiveEndpoint.variant(url,!hls));
        }
        boolean endpointFailure(PlaybackException error){
            for(Throwable t=error;t!=null;t=t.getCause()){
                if(t instanceof androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException){
                    int status=((androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)t).responseCode;
                    return status==302||status==307||status==404||status==410||status==502||status==503;
                }
                if(t instanceof javax.net.ssl.SSLException||t instanceof java.net.SocketTimeoutException)return true;
            }
            return error.errorCode==PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED;
        }
        void start(){
            cancelTimers();
            stalled=false;
            recorded=false;
            player.setMediaItem(new MediaItem.Builder().setUri(LiveEndpoint.variant(feed(),hls))
                .setMimeType(hls?MimeTypes.APPLICATION_M3U8:MimeTypes.VIDEO_MP2T).build());
            player.prepare();player.play();info();
        }
        void scheduleRetry(){
            if(closed||pending)return;
            h.ui.removeCallbacks(watchdog);h.ui.removeCallbacks(reset);
            if(attempts<3){
                if(recorded&&!switched&&hasAlternate()){
                    switched=true;
                    hls=!hls;
                }
                if(!manual&&attempts>=1&&backup==null){
                    backup=LiveEndpoint.backup(channels.get(index),all,health);
                    if(backup!=null){
                        hls=preferHls(backup);
                        switched=true;
                    }
                }
                pending=true;
                h.ui.postDelayed(reconnect,2000L<<attempts++);
            }
            info();
        }
        void info(){
            if(closed)return;
            int state=player.getPlaybackState();
            boolean ready=state==Player.STATE_READY;
            String hint;
            if(pending)hint="Reconnecting   "+attempts+" / 3    ·    OK Retry now";
            else if(player.getPlayerError()!=null)hint=reason(player.getPlayerError())+"   ·   OK Retry";
            else if(stalled)hint="Channel stalled   ·   OK Retry";
            else if(state==Player.STATE_ENDED)hint="Ended   ·   OK Reload";
            else if(!ready)hint="Connecting…";
            else hint=channels.size()==1?"→ Format    ·    Back Channels":"↑ ↓ Switch     ·     → Quick pick     ·     Back Channels"+
                (previous<0?"":"     ·     ← "+channels.get(previous).name);
            if(backup!=null)hint="Backup feed   ·   "+hint;
            if(!ready)hint+=(hls?"   HLS":"   Direct")+"    ·    "+(channels.size()==1?"→":"→ OK")+" Format";
            LiveList.Channel c=channels.get(index);
            Format f=player.getVideoFormat();
            String resolution=ready&&f!=null&&f.height>0?"   /   "+f.height+"p":"";
            long time=System.currentTimeMillis();
            XmlGuide.Show current=guide==null?null:guide.at(guide.resolve(c),time,false);
            XmlGuide.Show next=guide==null?null:guide.at(guide.resolve(c),time,true);
            String heading=(starred(c)?"★  ":"")+(index+1)+"   "+c.name+
                (c.group.isEmpty()?"":"    /    "+c.group)+resolution;
            banner.show(channels,index,cursor,heading,hint,current,next,ready);
        }
        @Override public void onPlaybackStateChanged(int state){
            if(closed)return;
            h.ui.removeCallbacks(watchdog);h.ui.removeCallbacks(reset);
            if(state==Player.STATE_BUFFERING)h.ui.postDelayed(watchdog,recorded?9000:25000);
            if(state==Player.STATE_ENDED&&recorded&&!pending){
                rate(feed(),false);
                scheduleRetry();
                return;
            }
            if(state==Player.STATE_READY){
                pending=false;h.ui.removeCallbacks(reconnect);
                h.ui.postDelayed(reset,30000);
            }
            info();
        }
        @Override public void onPlayerError(PlaybackException error){
            if(closed)return;
            rate(feed(),false);
            if(report.size()<6)report.add(diagnostic(error,hls));
            int code=error.errorCode;
            if(!switched&&((hasAlternate()&&endpointFailure(error))||code==PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED||
                    code==PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED||
                    code==PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED||
                    code==PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED)){
                switched=true;
                hls=!hls;
                h.ui.post(()->{if(!closed&&player.getPlayerError()==error)start();});
                return;
            }
            if(retryable(error))scheduleRetry();
            else info();
        }
    }
    static boolean retryable(PlaybackException error){
        switch(error.errorCode){
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED:
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT:
            case PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW:
            case PlaybackException.ERROR_CODE_TIMEOUT:return true;
            case PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS:
                for(Throwable t=error;t!=null;t=t.getCause()){
                    if(t instanceof androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException){
                        int status=((androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)t).responseCode;
                        return status==408||status>=500&&status<=599;
                    }
                }
            default:return false;
        }
    }
}
