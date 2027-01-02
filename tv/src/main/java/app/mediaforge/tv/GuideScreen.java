package app.mediaforge.tv;

import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;
import static app.mediaforge.tv.Home.*;

final class GuideScreen {
    private final Home h;
    private final String key,slot;
    private String base;
    private final LiveTv live;
    private final List<LiveList.Channel> rows;
    private final int initial;
    private String automatic,external;
    private final java.text.DateFormat clock;
    private static final int PAGE=30;
    GuideScreen(Home h,String playlist,LiveTv live,List<LiveList.Channel> channels,int index){
        this.h=h;slot=playlist;this.key=playlist+"-xmltv";this.live=live;rows=channels;initial=index;
        clock=android.text.format.DateFormat.getTimeFormat(h);
        try{
            base=Vault.read(h,playlist);
            String link=channels.isEmpty()?null:channels.get(0).playlistGuide;
            automatic=XmlGuide.automatic(base);
            if(link!=null){
                if(LiveList.sameProvider(base,link))automatic=link;
                else external=link;
            }
        }catch(Exception ignored){}
    }
    void landing(){
        timeline(initial);
        live.refreshGuideRows=()->{
            if(h.guidePreview==preview&&h.liveDialog==null)grid(selected);
        };
        preload();
    }
    void preload(){
        LiveTv.Snapshot warm=h.liveSnapshot;
        if(warm!=null&&warm.channels==live.all&&warm.listings!=null){
            try{
                String saved=Vault.read(h,key);
                String url=saved==null?automatic:saved;
                long age=System.currentTimeMillis()-warm.listings.cachedAt;
                if(Objects.equals(url,warm.guideSource)&&age>=0&&age<GuideCache.TTL){
                    live.guide=warm.listings;
                    live.refreshGuideRows.run();
                    if(url==null||age<(WorldGuide.handles(url)?7200000L:GuideCache.REFRESH))return;
                }
            }catch(Exception ignored){}
        }
        XmlGuide prior=live.guide;
        int revision=h.revision;
        List<LiveList.Channel> playlist=live.all;
        h.pool.execute(()->{
            try{
                String saved=Vault.read(h,key);
                String url=saved==null?automatic:saved;
                if(url==null)return;
                long now=System.currentTimeMillis();
                XmlGuide cached=GuideCache.read(h,slot,url,now);
                if(cached!=null){
                    h.ui.post(()->{
                        if(h.revision!=revision||live.all!=playlist||live.guide!=null)return;
                        live.rememberGuide(cached,url);
                        live.refreshGuideRows.run();
                    });
                    if(now-cached.cachedAt<(WorldGuide.handles(url)?7200000L:GuideCache.REFRESH))return;
                }
                XmlGuide result=XmlGuide.fetch(url,playlist,(country,n,total)->h.revision==revision);
                if(cached!=null&&result.missed>0)return;
                GuideCache.save(h,slot,base,url,automatic,result,System.currentTimeMillis());
                h.ui.post(()->{
                    if(h.revision!=revision||live.all!=playlist||(live.guide!=prior&&live.guide!=cached)||result.listings.isEmpty())return;
                    live.rememberGuide(result,url);
                    live.refreshGuideRows.run();
                });
            }catch(Exception ignored){/* Guide setup remains available without blocking playback. */}
        });
    }
    private boolean sports;
    void openSports(){sports=true;open();}
    private void present(int index){
        if(sports)new SportsHub(h,rows,live).draw(0);
        else if(live.guide!=null&&!live.guide.listings.isEmpty())timeline(index);
        else draw(index);
    }
    void open(){
        if(live.guide!=null){present(initial);return;}
        try{
            String url=Vault.read(h,key);
            if(url==null)url=automatic;
            if(url==null&&!sports)timeline(initial);
            else if(url==null)edit("Add your provider’s XMLTV or XMLTV.gz link.");
            else load(url,false,initial);
        }catch(Exception e){edit("Could not open the saved guide.");}
    }
    void edit(String message){
        h.screen("Programme guide",message);
        EditText field=h.input("Private HTTPS XMLTV link",true);
        h.button(h.content,"Verify and save",()->{
            String url=field.getText().toString().trim();
            if(!LiveList.secure(url)){h.status.setText("Enter a final HTTPS link.");return;}
            field.setText("");load(url,true,initial);
        });
        h.button(h.content,"Worldwide auto guide   ·   Detect playlist countries",()->load(WorldGuide.WORLD,true,initial));
        h.button(h.content,"Choose guide countries   ·   "+WorldGuide.feeds.size()+" regions",this::countries);
        h.content.addView(h.text("EPGShare and epg.pw   ·   Listings merge on this TV. Large selections can take several minutes.",13,MUTED));
        h.button(h.content,"Auto guide   ·   UK   ·   epgshare01.online",()->load(XmlGuide.UK,true,initial));
        if(external!=null)h.button(h.content,"Approve guide from "+java.net.URI.create(external).getHost(),()->load(external,true,initial));
        if(automatic!=null)h.button(h.content,"Use automatic guide",()->load(automatic,true,initial));
        h.button(h.content,"Forget custom guide",()->{
            try{Vault.save(h,key,null);GuideCache.clear(h,slot);live.rememberGuide(null,null);h.onBackPressed();}
            catch(Exception e){h.problem(e);}
        });
        h.button(h.content,"Browse without listings",()->timeline(initial)).requestFocus();
    }
    private void countries(){
        List<String> codes=new ArrayList<>(WorldGuide.feeds.keySet());
        Collections.sort(codes,(a,b)->WorldGuide.label(a).compareToIgnoreCase(WorldGuide.label(b)));
        Set<String> selected=new TreeSet<>();
        try{
            String saved=Vault.read(h,key);
            if(saved!=null&&saved.startsWith(WorldGuide.PICK))
                Collections.addAll(selected,saved.substring(WorldGuide.PICK.length()).split(","));
        }catch(Exception ignored){}
        String[] labels=new String[codes.size()];
        boolean[] checked=new boolean[codes.size()];
        for(int i=0;i<codes.size();i++){
            labels[i]=WorldGuide.label(codes.get(i))+"   ·   "+codes.get(i);
            checked[i]=selected.contains(codes.get(i));
        }
        new android.app.AlertDialog.Builder(h).setTitle("Merge country guides")
            .setMultiChoiceItems(labels,checked,(dialog,i,on)->{
                if(on)selected.add(codes.get(i));else selected.remove(codes.get(i));
            }).setNegativeButton("Cancel",null).setPositiveButton("Load guides",(dialog,i)->{
                if(selected.isEmpty()){h.status.setText("Select at least one country.");return;}
                load(WorldGuide.PICK+TextUtils.join(",",selected),true,initial);
            }).show();
    }
    void load(String url,boolean save,int index){
        h.screen("TV guide","Matching listings to your channels…");
        h.button(h.content,"Cancel",h::onBackPressed).requestFocus();
        int rev=h.revision;
        boolean liveGuideMissing=live.guide==null;
        List<LiveList.Channel> playlist=live.all;
        h.pool.execute(()->{
            XmlGuide fallback=save?null:GuideCache.read(h,slot,url,System.currentTimeMillis());
            try{
                if(fallback!=null&&liveGuideMissing){
                    h.runOnUiThread(()->{
                        if(h.revision!=rev)return;
                        live.rememberGuide(fallback,url);
                        present(index);
                    });
                    return;
                }
                XmlGuide result=XmlGuide.fetch(url,playlist,(country,n,total)->{
                    if(h.revision!=rev)return false;
                    h.ui.post(()->{if(h.revision==rev)h.status.setText("Merging "+country+"   ·   "+n+" / "+total);});
                    return true;
                });
                h.runOnUiThread(()->{
                    if(h.revision!=rev)return;
                    if(result.listings.isEmpty()){
                        if(!save&&!sports&&live.guide==null){timeline(index);return;}
                        if(save||live.guide==null)edit("No matching programmes in the next six hours. Check channel IDs.");
                        else{draw(index);Toast.makeText(h,"No new matches. Keeping previous listings.",Toast.LENGTH_LONG).show();}
                        return;
                    }
                    try{
                        if(result.missed>0)Toast.makeText(h,result.missed+" regional feeds unavailable",Toast.LENGTH_LONG).show();
                        if(save)Vault.save(h,key,url.equals(automatic)?null:url);
                        h.pool.execute(()->GuideCache.save(h,slot,base,url,automatic,result,System.currentTimeMillis()));
                        live.rememberGuide(result,url);
                        present(index);
                    }catch(Exception e){h.problem(e);}
                });
            }catch(Exception e){
                h.runOnUiThread(()->{if(h.revision!=rev)return;
                    if(!save&&!sports&&live.guide==null){
                        Toast.makeText(h,XmlGuide.reason(e),Toast.LENGTH_SHORT).show();timeline(index);return;
                    }
                    if(save||live.guide==null)edit(XmlGuide.reason(e));
                    else{
                        draw(index);
                        Toast.makeText(h,XmlGuide.reason(e)+" Keeping previous listings.",Toast.LENGTH_LONG).show();
                    }});
            }
        });
    }
    private TextView cell(LinearLayout parent,int weight,int size){
        TextView t=h.text("",size,WHITE);
        t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);
        parent.addView(t,new LinearLayout.LayoutParams(0,-2,weight));return t;
    }
    private List<LiveList.Channel> shown;
    private int selected,offset;
    private String filter="All";
    private static final long HALF=1800000L;
    private void timeline(int index){
        shown=rows;filter="All";offset=0;
        grid(index);
    }
    private void filter(String name,String query){
        List<LiveList.Channel> matches=new ArrayList<>();
        for(var c:rows){
            String text=c.name+" "+c.group;
            boolean include;
            switch(name){
                case "All":include=true;break;
                case "Favourites":include=live.starred(c);break;
                case "Sports":include=SportsHub.SPORT.matcher(text).find()||SportsHub.NETWORK.matcher(text).find();break;
                case "Movies":include=text.matches("(?i).*(movies?|cinema|films?).*");break;
                case "Kids":include=text.matches("(?i).*(kids|junior|cartoon|children|disney|nickelodeon).*");break;
                case "News":include=text.matches("(?i).*news.*");break;
                case "Groups":include=c.group.equals(query);break;
                default:include=c.searchText.contains(ChannelIndex.normalize(query));
            }
            if(include)matches.add(c);
        }
        if(matches.isEmpty()){Toast.makeText(h,"No matching channels",Toast.LENGTH_SHORT).show();return;}
        filter=query.isEmpty()?name:query;shown=matches;grid(0);
    }
    private void options(String name){
        if(name.equals("Groups")){
            Set<String> groups=new TreeSet<>();
            for(var c:rows)if(!c.group.isEmpty())groups.add(c.group);
            String[] items=groups.toArray(new String[0]);
            new android.app.AlertDialog.Builder(h).setTitle("Channel groups")
                .setItems(items,(d,i)->filter(name,items[i])).show();
        }else if(name.equals("Search")){
            EditText input=new EditText(h);input.setSingleLine();
            new android.app.AlertDialog.Builder(h).setTitle("Find a channel").setView(input)
                .setPositiveButton("Search",(d,i)->filter(name,input.getText().toString().trim())).show();
        }else filter(name,"");
    }
    private TextView guideText(String text,int size,int colour){
        TextView t=h.text(text,size,colour);
        t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    private TextView synopsis,clockLabel;
    private ProgressBar elapsed;
    private GuidePreview preview;
    private void watch(int position){
        h.stopGuidePreview();
        live.playGuide(shown,position,this);
    }
    private void grid(int index){
        selected=index;
        h.screen("TV guide","");
        h.scroll.setVisibility(View.GONE);h.stage.setVisibility(View.VISIBLE);
        LinearLayout root=h.line(false);root.setPadding(h.dp(14),h.dp(8),h.dp(14),h.dp(8));
        h.stage.addView(root,-1,-1);
        int rev=h.revision;
        long now=System.currentTimeMillis(),from=now-now%HALF+offset*HALF,to=from+3*HALF;
        LinearLayout top=h.line(true),details=h.line(false);
        preview=new GuidePreview(h,live);h.guidePreview=preview;
        top.addView(preview,h.dp(205),h.dp(116));
        top.addView(details,new LinearLayout.LayoutParams(0,-2,1));
        details.setPadding(h.dp(10),0,h.dp(12),0);
        TextView channel=guideText("",12,GOLD),title=guideText("",21,WHITE),info=guideText("",12,WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        details.addView(channel);details.addView(title);details.addView(info);
        elapsed=new ProgressBar(h,null,android.R.attr.progressBarStyleHorizontal);
        elapsed.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));
        details.addView(elapsed,-1,h.dp(6));
        synopsis=h.text("",12,MUTED);synopsis.setMaxLines(2);synopsis.setEllipsize(TextUtils.TruncateAt.END);
        details.addView(synopsis);
        LinearLayout actions=h.line(false);top.addView(actions,h.dp(141),-2);
        h.button(actions,"▶  Watch live",()->watch(selected));
        h.button(actions,"Guide settings",()->h.go(()->grid(selected),()->edit("Choose a guide or paste a private HTTPS XMLTV link.")));
        root.addView(top,-1,h.dp(137));
        LinearLayout controls=h.line(true);root.addView(controls,-1,h.dp(43));
        controls.addView(guideText("Guide",17,WHITE));
        HorizontalScrollView scroll=new HorizontalScrollView(h);scroll.setFocusable(false);scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout tabs=h.line(true);scroll.addView(tabs);controls.addView(scroll,new LinearLayout.LayoutParams(0,-1,1));
        for(String name:new String[]{"All","Favourites","Sports","Movies","News","Kids","Groups","Search"})
            h.compactAction(h.button(tabs,(filter.equals(name)?"● ":"")+name,()->options(name)));
        h.compactAction(h.button(tabs,"Now / Next",()->draw(rows.indexOf(shown.get(selected)))));
        h.compactAction(h.button(controls,"● Jump to now",()->{offset=0;grid(selected);}));
        LinearLayout body=h.line(true);root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout rail=h.line(false);body.addView(rail,h.dp(153),-1);
        h.compactAction(h.button(rail,"Search channels",()->options("Search")));
        Map<String,Integer> groups=new LinkedHashMap<>();
        for(var c:rows)if(!c.group.isEmpty())groups.put(c.group,groups.containsKey(c.group)?groups.get(c.group)+1:1);
        ListView groupList=new ListView(h);
        groupList.setDividerHeight(h.dp(3));
        groupList.setSelector(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        List<String> groupNames=new ArrayList<>(groups.keySet());
        groupList.setAdapter(new ArrayAdapter<String>(h,android.R.layout.simple_list_item_1,groupNames){
            @Override public View getView(int pos,View recycled,ViewGroup parent){
                String group=getItem(pos);
                TextView label=recycled==null?guideText("",11,WHITE):(TextView)recycled;
                label.setText(group+"  ·  "+groups.get(group));
                label.setMinHeight(h.dp(33));label.setPadding(h.dp(6),0,h.dp(5),0);
                android.graphics.drawable.StateListDrawable bg=new android.graphics.drawable.StateListDrawable();
                bg.addState(new int[]{android.R.attr.state_selected},h.bg(0xff23699c));
                bg.addState(new int[]{},h.bg(group.equals(filter)?0xff25507b:0xff172b46));
                label.setBackground(bg);
                return label;
            }
        });
        groupList.setOnItemClickListener((parent,v,pos,id)->filter("Groups",groupNames.get(pos)));
        rail.addView(groupList,-1,-1);
        groupList.setSelection(Math.max(0,groupNames.indexOf(filter)));
        LinearLayout schedule=h.line(false);body.addView(schedule,new LinearLayout.LayoutParams(0,-1,1));
        LinearLayout scale=h.line(true);schedule.addView(scale,-1,h.dp(32));
        int width=h.dp(176);
        clockLabel=guideText("",12,GOLD);
        scale.addView(clockLabel,width,-1);
        for(int j=0;j<3;j++)scale.addView(guideText(clock.format(new Date(from+j*HALF)),12,WHITE),new LinearLayout.LayoutParams(0,-1,1));
        FrameLayout area=new FrameLayout(h);schedule.addView(area,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout list=h.line(false);area.addView(list,-1,-1);
        int start=index/6*6;
        for(int i=start;i<start+6;i++){
            LinearLayout row=h.line(true);list.addView(row,new LinearLayout.LayoutParams(-1,0,1));
            if(i>=shown.size())continue;
            int position=i;
            LiveList.Channel c=shown.get(i);
            row.addView(guideText((i+1)+"   "+c.name,13,WHITE),width,-1);
            TreeMap<Long,XmlGuide.Show> shows=live.guide==null?null:live.guide.listings.get(live.guide.resolve(c));
            long cursor=from;
            boolean first=true;
            if(shows!=null)for(XmlGuide.Show show:shows.values()){
                if(show.end<=cursor||show.start>=to)continue;
                if(show.start>cursor)row.addView(new Space(h),new LinearLayout.LayoutParams(0,-1,(show.start-cursor)/1000f));
                long end=Math.min(to,show.end);
                programme(row,position,show,(end-Math.max(cursor,show.start))/1000f,first,index,channel,title,info);
                cursor=end;first=false;
            }
            if(first)programme(row,position,null,5400,true,index,channel,title,info);
            else if(cursor<to)row.addView(new Space(h),new LinearLayout.LayoutParams(0,-1,(to-cursor)/1000f));
        }
        View marker=new View(h);marker.setBackgroundColor(0xddff5864);
        area.addView(marker,h.dp(2),-1);
        area.post(new Runnable(){
            public void run(){
                if(rev!=h.revision)return;
                clockLabel.setText(new java.text.SimpleDateFormat("EEE d MMM",Locale.getDefault()).format(new Date(from))+"  ·  "+clock.format(new Date()));
                float fraction=(System.currentTimeMillis()-from)/(3f*HALF);
                marker.setVisibility(fraction>=0&&fraction<1?View.VISIBLE:View.GONE);
                marker.setTranslationX(width+fraction*(area.getWidth()-width));
                area.postDelayed(this,30000);
            }
        });
        String hint="↑ ↓ Channels    ·    ← → Programmes    ·    OK Watch    ·    Hold OK Favourite    ·    "+(start+1)+"–"+Math.min(shown.size(),start+6)+" / "+shown.size();
        TextView footer=guideText(hint,12,MUTED);
        root.addView(footer,-1,h.dp(26));
        if(offset==0&&h.getSharedPreferences("prefs",0).getBoolean("regionalGuide",true))
            fillMissing(start,rev,footer,hint);
    }
    private final Set<String> loading=new HashSet<>();
    private TextView currentFooter;
    private final Map<String,Long> attempted=new HashMap<>();
    private void fillMissing(int start,int rev,TextView footer,String hint){
        currentFooter=footer;
        long now=System.currentTimeMillis();
        Set<String> regions=new LinkedHashSet<>();
        for(int i=start;i<Math.min(start+6,shown.size());i++){
            var c=shown.get(i);
            if(live.guide!=null&&live.guide.at(live.guide.resolve(c),now,false)!=null)continue;
            String code=WorldGuide.region(c);
            if(code!=null&&(!attempted.containsKey(code)||now-attempted.get(code)>60000L))regions.add(code);
        }
        if(regions.isEmpty())return;
        List<LiveList.Channel> playlist=live.all==null?rows:live.all;
        footer.setText("Finding listings   ·   "+TextUtils.join(" / ",regions));
        h.ui.postDelayed(()->{
            if(h.revision!=rev)return;
            regions.removeAll(loading);
            if(regions.isEmpty())return;
            loading.addAll(regions);
            h.pool.execute(()->{
                try{
                    List<LiveList.Channel> local=new ArrayList<>();
                    for(var c:playlist)if(regions.contains(WorldGuide.region(c)))local.add(c);
                    XmlGuide part=XmlGuide.fetch(WorldGuide.WORLD,local,(country,n,total)->{
                        if(h.isDestroyed())return false;
                        h.ui.post(()->{if(h.revision==rev)footer.setText("Loading guide   ·   "+country+"   "+n+" / "+total);});
                        return true;
                    });
                    String custom=Vault.read(h,key);
                    h.ui.post(()->{
                        loading.removeAll(regions);
                        if(h.guidePreview!=preview||!currentFooter.isAttachedToWindow())return;
                        boolean relevant=false;
                        for(int j=selected/6*6;j<Math.min(shown.size(),selected/6*6+6);j++)
                            if(regions.contains(WorldGuide.region(shown.get(j))))relevant=true;
                        for(String code:regions)attempted.put(code,System.currentTimeMillis());
                        XmlGuide merged=live.guide==null?new XmlGuide():live.guide;
                        int count=merged.supplement(part,local,System.currentTimeMillis());
                        if(count==0){if(relevant)currentFooter.setText("No regional matches   ·   Choose another source in Guide settings");return;}
                        live.rememberGuide(merged,custom==null?automatic:custom);
                        if(relevant&&h.liveDialog==null)grid(selected);
                        else footer.setText(hint);
                    });
                }catch(Exception error){
                    h.ui.post(()->{loading.removeAll(regions);if(h.guidePreview==preview&&currentFooter!=null)currentFooter.setText(XmlGuide.reason(error)+"   ·   Guide settings");});
                }
            });
        },500);
    }
    private void programme(LinearLayout row,int position,XmlGuide.Show show,float weight,boolean first,int index,
                           TextView channel,TextView title,TextView info){
        LiveList.Channel c=shown.get(position);
        String label=show==null?"No listing":show.title;
        TextView cell=guideText(label,13,WHITE);
        h.selectable(cell,()->watch(position));
        cell.setOnLongClickListener(v->{
            if(live.toggle(c)){
                Toast.makeText(h,live.starred(c)?"Added to favourites":"Removed from favourites",Toast.LENGTH_SHORT).show();
                channel.setText((live.starred(c)?"★  ":"")+c.name+"    ·    "+c.group);
            }
            return true;
        });
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,Math.max(1,weight));
        lp.setMargins(1,h.dp(2),1,h.dp(2));row.addView(cell,lp);
        android.view.View.OnFocusChangeListener style=cell.getOnFocusChangeListener();
        cell.setOnFocusChangeListener((v,on)->{
            style.onFocusChange(v,on);
            if(!on)return;
            selected=position;
            channel.setText((live.starred(c)?"★  ":"")+c.name+"    ·    "+c.group);
            title.setText(label);
            preview.select(c);
            synopsis.setText(show==null?"":show.description);
            elapsed.setProgress(show==null?0:show.progress(System.currentTimeMillis()));
            info.setText(show==null?"OK to watch this channel":clock.format(new Date(show.start))+" – "+clock.format(new Date(show.end))+
                (show.start>System.currentTimeMillis()?"    ·    Upcoming":show.end<=System.currentTimeMillis()?"    ·    Ended":"    ·    "+((show.end-System.currentTimeMillis()+59999)/60000)+" min left"));
        });
        cell.setOnKeyListener((v,k,e)->{
            if(e.getAction()!=KeyEvent.ACTION_DOWN)return false;
            if(k==KeyEvent.KEYCODE_DPAD_DOWN&&position%6==5&&position+1<shown.size()){grid(position+1);return true;}
            if(k==KeyEvent.KEYCODE_DPAD_UP&&position%6==0&&position>0){grid(position-1);return true;}
            if(k==KeyEvent.KEYCODE_DPAD_RIGHT&&row.indexOfChild(cell)>=row.getChildCount()-2&&
                row.getChildAt(row.getChildCount()-1) instanceof Space&&offset<9){offset+=3;grid(position);return true;}
            if(k==KeyEvent.KEYCODE_DPAD_RIGHT&&row.indexOfChild(cell)==row.getChildCount()-1&&offset<9){offset+=3;grid(position);return true;}
            if(k==KeyEvent.KEYCODE_DPAD_LEFT&&first&&offset>0){offset-=3;grid(position);return true;}
            return false;
        });
        if(first&&position==index)cell.requestFocus();
    }
    void resume(int index){if(shown==null)draw(index);else grid(index);}
    void draw(int index){
        int start=index/PAGE*PAGE,end=Math.min(start+PAGE,rows.size());
        String source=live.guide!=null&&live.guide.cachedAt>0?"Saved "+clock.format(new Date(live.guide.cachedAt))+"   ·   ":"";
        h.screen("TV guide",source+(start+1)+"–"+end+" of "+rows.size()+"    ·    OK to watch    ·    Back to channels");
        LinearLayout tools=h.line(true);h.content.addView(tools);
        if(live.guide!=null)h.compactAction(h.button(tools,"Sports Hub",()->h.go(()->draw(index),()->new SportsHub(h,rows,live).draw(0))));
        h.compactAction(h.button(tools,"Guide settings",()->edit("Use an HTTPS XMLTV feed with matching channel IDs.")));
        h.compactAction(h.button(tools,"Refresh",()->{
            try{
                String url=Vault.read(h,key);
                if(url==null)url=automatic;
                if(url==null)edit("Add an XMLTV link first.");else load(url,false,index);
            }catch(Exception e){h.problem(e);}
        }));
        h.compactAction(h.button(tools,"Timeline",()->timeline(index)));
        if(start>0)h.compactAction(h.button(tools,"Previous",()->draw(start-1)));
        if(end<rows.size())h.compactAction(h.button(tools,"More",()->draw(end)));
        LinearLayout head=h.line(true);h.content.addView(head);
        cell(head,3,12).setText("CHANNEL");
        cell(head,5,12).setText("NOW");
        cell(head,4,12).setText("NEXT");
        List<Runnable> updates=new ArrayList<>();
        for(int i=start;i<end;i++){
            int position=i;
            LiveList.Channel c=rows.get(i);
            LinearLayout tile=h.line(false),line=h.line(true);
            tile.setPadding(h.dp(8),h.dp(8),h.dp(8),h.dp(8));
            tile.addView(line);
            TextView name=cell(line,3,15),now=cell(line,5,14),next=cell(line,4,14);
            name.setText(c.name);name.setTypeface(Typeface.DEFAULT_BOLD);
            ProgressBar progress=new ProgressBar(h,null,android.R.attr.progressBarStyleHorizontal);
            progress.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));
            tile.addView(progress,new LinearLayout.LayoutParams(-1,h.dp(5)));
            updates.add(()->{
                long time=System.currentTimeMillis();
                XmlGuide.Show a=live.guide==null?null:live.guide.at(live.guide.resolve(c),time,false);
                XmlGuide.Show b=live.guide==null?null:live.guide.at(live.guide.resolve(c),time,true);
                now.setText(a==null?"No listing":a.title);
                next.setText(b==null?"—":clock.format(new Date(b.start))+"   "+b.title);
                progress.setVisibility(a==null?View.INVISIBLE:View.VISIBLE);
                progress.setProgress(a==null?0:a.progress(time));
                if(tile.isFocused())h.status.setText(a==null?c.name+"   ·   OK to watch":c.name+"   ·   "+a.title+"   ·   "+((a.end-time+59999)/60000)+" min left");
            });
            updates.get(position-start).run();
            tile.setFocusableInTouchMode(true);
            tile.setOnClickListener(v->live.playGuide(rows,position,this));
            tile.setOnFocusChangeListener((v,on)->{
                android.graphics.drawable.GradientDrawable bg=h.bg(on?0xff283a50:PANEL);
                if(on){bg.setStroke(h.dp(2),h.posterFocus());h.status.setText(c.name+"   ·   OK to watch");updates.get(position-start).run();}
                tile.setBackground(bg);
                if(on)tile.requestRectangleOnScreen(new android.graphics.Rect(0,0,tile.getWidth(),tile.getHeight()));
            });
            tile.setBackground(h.bg(PANEL));
            tile.setOnKeyListener((v,k,e)->{
                if(e.getAction()!=0)return false;
                if(k==KeyEvent.KEYCODE_DPAD_DOWN&&position==end-1&&end<rows.size()){draw(end);return true;}
                return false;
            });
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,h.dp(3),0,0);
            h.content.addView(tile,lp);
            if(position==index)tile.requestFocus();
        }
        int rev=h.revision;
        h.ui.post(new Runnable(){
            public void run(){
                if(rev!=h.revision)return;
                for(Runnable update:updates)update.run();
                h.ui.postDelayed(this,30000);
            }
        });
    }
}
