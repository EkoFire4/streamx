package app.mediaforge.tv;

import java.io.IOException;

final class Rules {
    static final String BASE="https://ekovia.ekoile123.workers.dev";
    private static final String LEGACY="https://mediaforge.ekoile123.workers.dev";
    private static String canonical(String url){
        return url.startsWith(LEGACY+"/")?BASE+url.substring(LEGACY.length()):url;
    }
    static boolean ticket(String url){
        url=canonical(url);
        return url.startsWith(BASE+"/play/") && url.substring(BASE.length()+6).matches("[0-9a-f]{64,6000}");
    }
    static String account(String raw){
        String s=canonical(raw.trim().replaceFirst("^stremio://","https://"));
        if(s.startsWith(BASE+"/u-") && s.endsWith("/manifest.json")){
            s=s.substring(BASE.length()+3,s.length()-14);
        }
        if(!s.matches("[0-9a-f]{64}"))throw new IllegalArgumentException();
        return s;
    }
    static boolean id(String s){
        return s.matches("tt[0-9]{7,12}(:[0-9]{1,4}:[0-9]{1,4})?");
    }
    static void validate(int status,long start,long total,String range,String length) throws IOException {
        if(start<0||total<=start||status!=(start==0?200:206)
            ||(start>0&&! ("bytes "+start+"-"+(total-1)+"/"+total).equals(range))
            ||(length!=null&&!length.equals(Long.toString(total-start))))throw new IOException();
    }
}
