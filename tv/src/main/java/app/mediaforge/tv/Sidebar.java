package app.mediaforge.tv;

import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import static app.mediaforge.tv.Home.*;

final class Sidebar extends LinearLayout {
    private final Home home;
    private final ArrayList<TextView> entries=new ArrayList<>();
    private final String[] labels={"Movies","Series","Search","Downloads","Settings","Library","Home","Discover","Live TV","Sports Hub"};
    private int active;
    private final TextView account,brand;

    Sidebar(Home h){
        super(h);home=h;setOrientation(VERTICAL);
        setPadding(h.dp(14),h.dp(19),h.dp(12),h.dp(18));
        brand=h.text(h.getString(R.string.app_name),16,WHITE);
        brand.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));brand.setLetterSpacing(-.04f);
        brand.setGravity(Gravity.CENTER_VERTICAL);brand.setSingleLine();
        Drawable mark=h.getDrawable(R.drawable.mark);mark.setBounds(0,0,h.dp(28),h.dp(21));
        brand.setCompoundDrawables(mark,null,null,null);brand.setCompoundDrawablePadding(h.dp(7));
        addView(brand,new LayoutParams(-1,h.dp(42)));
        addView(new Space(h),new LayoutParams(-1,0,.45f));
        for(int i=0;i<labels.length;i++){
            final int index=i;
            if(i==3){
                View rule=new View(h);rule.setBackgroundColor(0x20ffffff);
                LayoutParams rp=new LayoutParams(-1,1);rp.setMargins(h.dp(10),h.dp(14),h.dp(10),h.dp(14));addView(rule,rp);
            }
            TextView v=h.text(labels[i],14,WHITE);entries.add(v);
            v.setId(View.generateViewId());
            v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            v.setFocusableInTouchMode(true);v.setClickable(true);v.setSingleLine();
            v.setGravity(Gravity.CENTER_VERTICAL);v.setPadding(h.dp(11),0,h.dp(4),0);
            Icon icon=new Icon(i);icon.setBounds(0,0,h.dp(18),h.dp(18));
            v.setCompoundDrawables(icon,null,null,null);v.setCompoundDrawablePadding(h.dp(10));
            int height=Math.min(42,Math.max(30,(getResources().getConfiguration().screenHeightDp-150)/labels.length-4));
            LayoutParams lp=new LayoutParams(-1,h.dp(height));lp.setMargins(0,h.dp(2),0,h.dp(2));
            if(i==6)addView(v,2,lp);
            else if(i==7)addView(v,3,lp);
            else if(i==8)addView(v,6,lp);
            else if(i==9)addView(v,7,lp);
            else addView(v,lp);
            v.setContentDescription(labels[i]);
            v.setOnFocusChangeListener((view,focus)->{paint(index);post(this::resize);});
            v.setOnClickListener(view->{
                select(index);
                h.history.clear();
                switch(index){
                    case 9:new LiveTv(h).sports();break;
                    case 8:new LiveTv(h).show();break;
                    case 7:new Discover(h,true).show();break;
                    case 6:h.landing();break;
                    case 0:h.root("movie");break;
                    case 1:h.root("series");break;
                    case 2:h.search();break;
                    case 3:h.downloads();break;
                    case 4:h.settings();break;
                    case 5:h.library();break;
                }
            });
            v.setOnKeyListener((view,key,e)->{
                if(e.getAction()!=KeyEvent.ACTION_DOWN)return false;
                if(key==KeyEvent.KEYCODE_DPAD_RIGHT){
                    if(h.visibleLanding!=null&&h.visibleLanding.focusTile())return true;
                    View target=h.stage.getVisibility()==VISIBLE?h.stage:h.content;
                    ArrayList<View> candidates=target.getFocusables(FOCUS_FORWARD);
                    for(View child:candidates)if(child!=target&&child.isShown()&&child.isClickable()&&child.requestFocus())return true;
                }
                return false;
            });
        }
        addView(new Space(h),new LayoutParams(-1,0,1f));
        account=h.text("",11,MUTED);account.setSingleLine();addView(account);
        select(0);
    }
    private void resize(){
        boolean open=hasFocus();
        ViewGroup.LayoutParams lp=getLayoutParams();
        if(lp==null)return;
        int width=home.dp(open?171:66);
        if(lp.width==width)return;
        lp.width=width;setLayoutParams(lp);
        brand.setText(open?home.getString(R.string.app_name):"");
        account.setVisibility(open?VISIBLE:INVISIBLE);
        for(int i=0;i<entries.size();i++)entries.get(i).setText(open?labels[i]:"");
    }
    void select(int index){
        active=index;
        for(int i=0;i<entries.size();i++)paint(i);
        boolean linked=home.getSharedPreferences("secure",0).contains("account");
        account.setText(linked?"●   Connected":"○   Connect in Settings");
        account.setTextColor(linked?0xff83d6ba:MUTED);
    }
    void focusActive(){entries.get(active).requestFocus();}
    private void paint(int index){
        TextView v=entries.get(index);
        boolean focus=v.hasFocus(),chosen=active==index;
        int ink=focus?BG:chosen?GOLD:MUTED;
        v.setBackground(focus?home.highlight():home.bg(chosen?0x22f5bf62:Color.TRANSPARENT));
        v.setTextColor(ink);v.setSelected(chosen);
        Icon icon=(Icon)v.getCompoundDrawables()[0];icon.tint=ink;icon.invalidateSelf();
    }
    static final class Icon extends Drawable {
        final int id;int tint;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Icon(int id){this.id=id;}
        public void draw(Canvas c){
            Rect r=getBounds();c.save();c.translate(r.left,r.top);c.scale(r.width()/24f,r.height()/24f);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setColor(tint);
            switch(id){
            case 9:c.drawLine(6,3,18,3,p);c.drawArc(6,-6,18,16,0,180,false,p);c.drawArc(2,4,10,12,90,180,false,p);c.drawArc(14,4,22,12,-90,180,false,p);c.drawLine(12,16,12,21,p);c.drawLine(8,21,16,21,p);break;
            case 8:c.drawCircle(12,12,3,p);c.drawArc(3,3,21,21,-48,96,false,p);c.drawArc(3,3,21,21,132,96,false,p);break;
            case 7:
                c.drawCircle(12,12,10,p);
                Path needle=new Path();needle.moveTo(17,7);needle.lineTo(14,14);
                needle.lineTo(7,17);needle.lineTo(10,10);needle.close();c.drawPath(needle,p);break;
            case 6:
                c.drawLine(2,11,12,2,p);c.drawLine(12,2,22,11,p);
                c.drawLine(5,9,5,21,p);c.drawLine(5,21,19,21,p);c.drawLine(19,21,19,9,p);break;
            case 0:
                c.drawRoundRect(2,4,22,20,3,3,p);c.drawLine(3,9,21,9,p);
                for(int x=5;x<21;x+=6)c.drawLine(x,4,x-3,9,p);break;
            case 1:
                c.drawRoundRect(2,4,22,17,3,3,p);c.drawLine(8,21,16,21,p);break;
            case 2:
                c.drawCircle(10,10,7.3f,p);c.drawLine(15.5f,15.5f,22,22,p);break;
            case 3:
                c.drawLine(12,2,12,15,p);c.drawLine(6,10,12,16,p);c.drawLine(12,16,18,10,p);
                c.drawLine(4,21,20,21,p);break;
            case 4:
                for(int i=0;i<3;i++){int y=5+i*7,x=i==1?15:9;
                    c.drawLine(3,y,x-2.5f,y,p);c.drawLine(x+2.5f,y,21,y,p);c.drawCircle(x,y,2.5f,p);}break;
            case 5:
                c.drawLine(4,4,4,20,p);c.drawLine(9,4,9,20,p);c.drawLine(14,4,20,20,p);break;
            }
            c.restore();
        }
        public void setAlpha(int a){p.setAlpha(a);}
        public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
}
