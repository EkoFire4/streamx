package app.mediaforge.tv;

import android.content.Context;

enum Timing {
    STALL("Quick Play   ·   Buffering timeout",20,10,15,30,45),
    NEXT_DELAY("Next episode countdown",10,5,15,30),
    TRAILER("Trailer delay",3,1,5,10),
    SKIP("Skip forward and back",10,5,15,30,60),
    REWIND("Rewind when resuming",0,5,10,15,30);

    final String label;
    private final int[] seconds;
    Timing(String label,int... seconds){this.label=label;this.seconds=seconds;}
    String[] options(){
        String[] result=new String[seconds.length];
        for(int i=0;i<seconds.length;i++)
            result[i]=seconds[i]==0?"Off":seconds[i]+" s";
        return result;
    }
    long millis(Context context){
        String saved=context.getSharedPreferences("prefs",0).getString(name(),"");
        int index=java.util.Arrays.asList(options()).indexOf(saved);
        return seconds[Math.max(0,index)]*1000L;
    }
    void show(Home home){home.choice(name(),label,options());}
}
