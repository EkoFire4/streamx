package app.mediaforge.tv;

import android.app.Dialog;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;

/** One focus island over the current fixture. Only visible channel rows create views. */
final class SportsPanel {
    private final Home h;
    private final Dialog dialog;
    final ListView list;
    private final TextView title,summary,position;
    private final ProgressBar progress;
    private List<LiveList.Channel> channelRows;
    private final ArrayList<Item> items=new ArrayList<>();
    private String expanded;
    private int parentIndex;
    private boolean detail;
    private final MatchCentre centre;
    private final boolean networks;
    private final Map<String,List<Integer>> sports=new LinkedHashMap<>();
    private final Map<String,List<LiveList.Channel>> groups=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private final List<LiveList.Channel> all=new ArrayList<>();
    private static final class Item {
        final String name;
        final boolean nested;
        final Runnable action;
        Item(String name,boolean nested,Runnable action){this.name=name;this.nested=nested;this.action=action;}
    }
    SportsPanel(MatchCentre centre,boolean networks){
        this.centre=centre;this.networks=networks;h=centre.h;
        dialog=new Dialog(h);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window window=dialog.getWindow();
        window.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        window.setBackgroundDrawable(new ColorDrawable(0));
        window.setDimAmount(.22f);
        LinearLayout card=h.line(false);
        GradientDrawable surface=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0xfa182842,0xfa101825});
        surface.setCornerRadius(h.dp(16));surface.setStroke(h.dp(1),0x354e77a6);
        card.setBackground(surface);
        card.setPadding(h.dp(10),h.dp(10),h.dp(10),h.dp(4));
        title=h.text("",19,Home.WHITE);title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
        summary=h.text("",12,Home.MUTED);
        card.addView(title,-1,-2);card.addView(summary,-1,-2);
        progress=new ProgressBar(h,null,android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(Home.GOLD));
        card.addView(progress,-1,h.dp(10));
        list=new ListView(h);list.setId(android.R.id.list);
        list.setDivider(null);list.setSelector(new ColorDrawable(0));
        list.setAdapter(new BaseAdapter(){
            public int getCount(){return count();}
            public Object getItem(int i){return channelRows==null?items.get(i).name:centre.live.health.label(channelRows.get(i));}
            public long getItemId(int i){return i;}
            public View getView(int i,View recycled,ViewGroup parent){
                boolean nested=channelRows==null&&items.get(i).nested;
                TextView label=recycled==null?h.text("",14,Home.WHITE):(TextView)recycled;
                label.setText((String)getItem(i));label.setMinHeight(h.dp(40));label.setGravity(Gravity.CENTER_VERTICAL);
                label.setMaxLines(2);label.setEllipsize(TextUtils.TruncateAt.END);
                label.setPadding(h.dp(nested?20:10),h.dp(5),h.dp(9),h.dp(5));
                int[] selected={android.R.attr.state_selected};
                StateListDrawable bg=new StateListDrawable();
                bg.addState(selected,h.highlight());bg.addState(new int[]{},new ColorDrawable(0));
                label.setBackground(bg);
                label.setTextColor(new android.content.res.ColorStateList(new int[][]{selected,new int[]{}},
                    new int[]{Home.BG,nested?0xffc7defa:Home.WHITE}));
                return label;
            }
        });
        list.setOnItemClickListener((p,v,i,id)->{
            if(channelRows==null)items.get(i).action.run();
            else centre.live.playSport(channelRows,i,()->list.setSelection(i));
        });
        list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int i,long id){update(i);}
            public void onNothingSelected(AdapterView<?> p){}
        });
        card.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        position=h.text("",12,Home.MUTED);position.setGravity(Gravity.CENTER);card.addView(position,-1,-2);
        dialog.setContentView(card);
        dialog.setOnKeyListener((d,k,e)->{
            if(k!=KeyEvent.KEYCODE_BACK&&k!=KeyEvent.KEYCODE_DPAD_LEFT)return false;
            if(e.getAction()==KeyEvent.ACTION_UP)back();
            return true;
        });
    }
    void show(){
        if(networks){
            for(var row:centre.rows){
                if(!SportsHub.SPORT.matcher(row.searchText).find()&&!SportsHub.NETWORK.matcher(row.name).find())continue;
                String group=row.group.isEmpty()?"Sports":row.group;
                if(!groups.containsKey(group))groups.put(group,new ArrayList<>());
                groups.get(group).add(row);all.add(row);
            }
        }else for(int i=0;i<SportsCalendar.ALL.length;i++){
            String sport=SportsCalendar.ALL[i].group;
            if(!sports.containsKey(sport))sports.put(sport,new ArrayList<>());
            sports.get(sport).add(i);
        }
        menu(0);dialog.show();
        Window w=dialog.getWindow();
        var metrics=h.getResources().getDisplayMetrics();
        var params=w.getAttributes();
        params.x=h.dp(22);
        params.width=Math.min(h.dp(266),Math.round(metrics.widthPixels*.27f));
        params.height=Math.min(h.dp(416),Math.round(metrics.heightPixels*.74f));
        w.setAttributes(params);list.requestFocus();
    }
    private int count(){return channelRows==null?items.size():channelRows.size();}
    private void update(int i){
        position.setText((i+1)+"  /  "+count());
        progress.setMax(count());progress.setProgress(i+1);
    }
    private void refresh(int index){
        ((BaseAdapter)list.getAdapter()).notifyDataSetChanged();
        list.setSelection(index);update(index);
    }
    void back(){
        if(detail){menu(parentIndex);return;}
        if(expanded!=null){
            int i=networks?2:1;
            for(String key:networks?groups.keySet():sports.keySet()){if(key.equals(expanded))break;i++;}
            expanded=null;menu(i);return;
        }
        dialog.dismiss();
    }
    private void add(String name,Runnable action){items.add(new Item(name,false,action));}
    private void menu(int focus){
        channelRows=null;items.clear();detail=false;
        title.setText(networks?"League Networks":"Competitions");
        summary.setText(networks?all.size()+" channels   ·   "+groups.size()+" groups":
            sports.size()+" groups   ·   "+SportsCalendar.ALL.length+" calendars");
        if(networks){
            add(all.isEmpty()?"Open Live TV":"All sports channels   ›",()->{
                if(all.isEmpty()){dialog.dismiss();h.sidebar.select(8);h.history.clear();centre.live.show();}
                else channels("All sports channels",all,0);
            });
            if(!centre.rows.isEmpty())add("Load sports listings",()->{
                dialog.dismiss();
                h.go(centre::display,()->new GuideScreen(h,new LiveProviders(h,Profiles.active).active(),centre.live,centre.rows,0).openSports());
            });
        }else add("★   Featured and followed",()->fixtures(-1));
        for(String key:networks?groups.keySet():sports.keySet()){
            int index=items.size();
            boolean open=key.equals(expanded);
            int count=networks?groups.get(key).size():sports.get(key).size();
            add((open?"▾   ":"▸   ")+key+"   ·   "+count,()->{
                if(networks){channels(key,groups.get(key),index);return;}
                expanded=open?null:key;menu(index);
            });
            if(open)for(int league:sports.get(key)){
                int child=items.size();
                String name=MatchCentre.LEAGUES[league];
                items.add(new Item((centre.following.contains("League · "+name)?"★  ":"")+name,true,()->actions(league,child)));
            }
        }
        refresh(focus);
    }
    private void fixtures(int index){
        dialog.dismiss();centre.league=index;centre.filter="All Events";centre.open();
    }
    private void actions(int index,int parent){
        parentIndex=parent;detail=true;items.clear();
        String name=MatchCentre.LEAGUES[index],key="League · "+name;
        title.setText(name);summary.setText(expanded);
        add("View fixtures",()->fixtures(index));
        add(centre.following.contains(key)?"Unfollow":"Follow",()->{centre.follow(key);menu(parent);});
        if(index<6)add("League table",()->{dialog.dismiss();centre.table(index);});
        add("‹   Back",this::back);refresh(0);
    }
    private void channels(String name,List<LiveList.Channel> rows,int parent){
        parentIndex=parent;detail=true;items.clear();
        title.setText(name);summary.setText(rows.size()+" channels   ·   OK to watch");
        channelRows=rows;
        refresh(0);
    }
}
