package app.mediaforge.tv;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;
import static app.mediaforge.tv.Home.*;

final class LivePanel extends LinearLayout {
    private final Home h;
    private final TextView title,details,hint,clock;
    private final ProgressBar progress;
    private final LinearLayout picker;
    private final TextView[] cards=new TextView[3];
    private final Runnable hide=()->setVisibility(GONE);
    LivePanel(Home home){
        super(home);h=home;
        setOrientation(VERTICAL);
        setPadding(h.dp(32),h.dp(30),h.dp(32),h.dp(16));
        setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x0007111f,0xe609101c,0xfc080d16}));
        LinearLayout row=h.line(true);
        addView(row);
        title=label(19,WHITE);title.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(title,new LayoutParams(0,-2,1));
        clock=label(13,GOLD);row.addView(clock);
        details=label(14,WHITE);addView(details);
        progress=new ProgressBar(h,null,android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));
        addView(progress,new LayoutParams(-1,h.dp(6)));
        picker=h.line(true);addView(picker);
        for(int i=0;i<3;i++){
            TextView card=cards[i]=label(14,i==1?BG:WHITE);
            card.setGravity(Gravity.CENTER);
            card.setBackground(h.bg(i==1?GOLD:PANEL));
            LayoutParams lp=new LayoutParams(0,h.dp(38),1);
            lp.setMargins(h.dp(4),h.dp(4),h.dp(4),h.dp(4));
            picker.addView(card,lp);
        }
        hint=label(12,MUTED);addView(hint);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }
    private TextView label(int size,int color){
        TextView v=h.text("",size,color);
        v.setSingleLine();v.setEllipsize(TextUtils.TruncateAt.END);
        return v;
    }
    void show(List<LiveList.Channel> channels,int index,int cursor,String heading,String status,
              XmlGuide.Show current,XmlGuide.Show next,boolean ready){
        removeCallbacks(hide);
        setVisibility(VISIBLE);
        title.setText(heading);
        clock.setText(android.text.format.DateFormat.getTimeFormat(h).format(new Date()));
        long time=System.currentTimeMillis();
        String line=current==null?"":current.title+"    ·    "+((current.end-time+59999)/60000)+" min left";
        if(next!=null)line+=(line.isEmpty()?"":"      ")+ "Next   "+next.title;
        details.setText(line);details.setVisibility(line.isEmpty()?GONE:VISIBLE);
        progress.setVisibility(current==null?GONE:VISIBLE);
        if(current!=null)progress.setProgress(current.progress(time));
        picker.setVisibility(cursor<0?GONE:VISIBLE);
        if(cursor>=0){
            for(int i=0;i<3;i++){
                int n=(cursor+i-1+channels.size())%channels.size();
                cards[i].setVisibility(channels.size()==2&&i==0?INVISIBLE:VISIBLE);
                cards[i].setText((n+1)+"   "+channels.get(n).name);
            }
            status=cursor==index?"← → Browse     ·     OK Playback format     ·     Back Close":"← → Browse     ·     OK Watch     ·     Back Close";
        }
        hint.setText(status);
        setContentDescription(heading+"  "+line+"  "+(cursor<0?"":channels.get(cursor).name+"  ")+status);
        if(ready&&cursor<0)postDelayed(hide,4000);
    }
    void stop(){removeCallbacks(hide);}
}
