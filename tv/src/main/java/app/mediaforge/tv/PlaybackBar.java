package app.mediaforge.tv;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.ui.PlayerView;
import java.util.Locale;

/** Shares Media3's controller visibility and the playback panel's actions. */
final class PlaybackBar extends LinearLayout {
    private final Player host;
    private final TextView status;
    private TextView audio,subtitles;
    private final Runnable refresh=this::update;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}

    PlaybackBar(Player host){
        super(host);
        this.host=host;
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(22),dp(18),dp(22),dp(40));
        setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0xfa090d15,0xc9090d15,0}));
        ImageView mark=new ImageView(host);
        mark.setImageResource(R.drawable.mark);
        addView(mark,dp(42),dp(34));
        LinearLayout info=new LinearLayout(host);
        info.setOrientation(VERTICAL);
        info.setPadding(dp(12),0,dp(14),0);
        addView(info,new LayoutParams(0,-2,1));
        TextView title=label(host.playbackTitle(),19);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        info.addView(title);
        status=label("",12);
        status.setTextColor(Home.GOLD);
        status.setPadding(0,dp(3),0,0);
        info.addView(status);
        action("Controls",()->host.menu.show());
        if(getResources().getConfiguration().screenWidthDp>=720){
            action("Replay 15s",()->host.menu.replay());
            audio=action("Audio",()->host.menu.tracks(C.TRACK_TYPE_AUDIO));
            subtitles=action("Subtitles",()->host.menu.tracks(C.TRACK_TYPE_TEXT));
        }
        setVisibility(INVISIBLE);
        host.view.addView(this,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        host.view.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener)visibility->{
            setVisibility(visibility);
            removeCallbacks(refresh);
            if(visibility==VISIBLE)update();
        });
    }
    private TextView label(String value,int size){
        TextView v=new TextView(host);
        v.setText(value);v.setTextSize(size);v.setTextColor(Home.WHITE);
        v.setSingleLine();v.setEllipsize(TextUtils.TruncateAt.END);
        return v;
    }
    private TextView action(String name,Runnable run){
        TextView v=label(name,14);
        v.setTag("bar-"+name);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(13),0,dp(13),0);
        v.setFocusable(true);
        GradientDrawable pill=new GradientDrawable();
        pill.setCornerRadius(dp(21));
        pill.setColor(0xe62a3545);
        v.setBackground(pill);
        v.setOnFocusChangeListener((item,on)->{
            pill.setColor(on?Home.GOLD:0xe62a3545);
            v.setTextColor(on?Home.BG:Home.WHITE);
        });
        v.setOnClickListener(item->{if(host.menu!=null)run.run();});
        LayoutParams params=new LayoutParams(-2,dp(42));
        params.leftMargin=dp(7);
        addView(v,params);
        return v;
    }
    static String details(int height,float speed,long left){
        String resolution=height>0?height+"p   ·   ":"";
        String time=left<0?"":String.format(Locale.ROOT,"   ·   %d min left",(left+59999)/60000);
        return resolution+speed+"×"+time;
    }
    static String languageCode(String tag){
        if(tag==null)return "";
        String code=Locale.forLanguageTag(tag.replace('_','-')).getLanguage();
        if(!code.matches("[a-z]{2,3}")||code.equals("und")||code.equals("mul")||code.equals("zxx"))return "";
        return code.equals("eng")?"en":code;
    }
    static String audioLabel(androidx.media3.common.Tracks tracks,boolean compact){
        String name=selectedLanguage(tracks,C.TRACK_TYPE_AUDIO,compact);
        String base=compact?"Audio":"Audio track";
        return name==null||name.isEmpty()?base:base+" · "+name;
    }
    static String subtitleLabel(androidx.media3.common.Tracks tracks,boolean external,boolean compact){
        if(external)return compact?"Subtitles · EXT":"Subtitles · External";
        String name=selectedLanguage(tracks,C.TRACK_TYPE_TEXT,compact);
        return "Subtitles · "+(name==null?"Off":name.isEmpty()?"On":name);
    }
    private static String selectedLanguage(androidx.media3.common.Tracks tracks,int type,boolean compact){
        for(androidx.media3.common.Tracks.Group group:tracks.getGroups()){
            if(group.getType()!=type)continue;
            for(int i=0;i<group.length;i++){
                if(!group.isTrackSelected(i))continue;
                String code=languageCode(group.getTrackFormat(i).language);
                if(code.isEmpty())return "";
                return compact?code.toUpperCase(Locale.ROOT):Locale.forLanguageTag(code).getDisplayLanguage();
            }
        }
        return null;
    }
    private void update(){
        if(getVisibility()!=VISIBLE||host.menu==null)return;
        androidx.media3.exoplayer.ExoPlayer player=host.menu.player;
        if(audio!=null){
            String label=audioLabel(player.getCurrentTracks(),true);
            if(!TextUtils.equals(audio.getText(),label)){
                audio.setText(label);
                audio.setContentDescription(audioLabel(player.getCurrentTracks(),false));
            }
        }
        if(subtitles!=null){
            boolean external=host.external.isActive();
            String label=subtitleLabel(player.getCurrentTracks(),external,true);
            if(!TextUtils.equals(subtitles.getText(),label)){
                subtitles.setText(label);
                subtitles.setContentDescription(subtitleLabel(player.getCurrentTracks(),external,false));
            }
        }
        Format video=player.getVideoFormat();
        float speed=player.getPlaybackParameters().speed;
        long left=PlaybackMenu.remaining(player.getDuration(),player.getCurrentPosition(),speed);
        String hint=getResources().getConfiguration().screenWidthDp>=900?"   ·   ↓ when hidden":"";
        status.setText(details(video==null?0:video.height,speed,left)+hint);
        postDelayed(refresh,1000);
    }
    void start(){removeCallbacks(refresh);update();}
    void stop(){removeCallbacks(refresh);}
}
