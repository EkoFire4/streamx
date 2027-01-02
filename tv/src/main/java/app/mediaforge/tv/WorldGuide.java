package app.mediaforge.tv;

import java.util.*;
import java.io.*;
import java.util.regex.*;

/** The combined URL is a preset. Never forward playlist metadata to a guide server. */
final class WorldGuide {
    static final String ROOT="https://epgshare01.online/epgshare01/epg_ripper_";
    static final String WORLD=ROOT+"ALL_SOURCES1.xml.gz";
    static final String PICK=WORLD+"?regions=";
    static final Map<String,List<String>> feeds=new TreeMap<>();
    static final Map<String,String> tags=new HashMap<>();
    static final Pattern PREFIX=Pattern.compile("^\\s*[\\[(]?([a-zA-Z]{2,3})(?:[\\])|:/ -]|$)");
    static final Pattern SUFFIX=Pattern.compile("\\.([a-zA-Z]{2})[0-9]?$");
    static {
        String codes="AE1 AL1 AR1 AT1 AU1 BA1 BB1 BE2 BG1 BR1 BR2 CA2 CH1 CL1 CO1 CR1 CY1 CZ1 DE1 DK1 DO1 EC1 ES1 FI1 FR1 GR1 HK1 HR1 HU1 ID1 IE1 IL1 IN1 IN2 IN4 IT1 JM1 JP1 JP2 KE1 KR1 KZ1 LT1 LU1 LV1 MN1 MT1 MX1 MY1 NG1 NL1 NO1 NZ1 PA1 PE1 PH2 PL1 PT1 RO1 RO2 RS1 SA2 SE1 SG1 SK1 SV1 TH1 TR1 TR3 UA1 UK1 US2 US_SPORTS1 UY1 VN1 ZA1";
        for(String id:codes.split(" "))add(id.substring(0,2),ROOT+id+".xml.gz");
        for(String code:new String[]{"CN","RU","TW"})add(code,"https://epg.pw/xmltv/epg_"+code+".xml.gz");
        for(String code:feeds.keySet()){
            tags.put(code,code);
            tags.put(label(code).toUpperCase(Locale.ROOT),code);
            try{tags.put(locale(code).getISO3Country(),code);}catch(MissingResourceException ignored){}
        }
        tags.put("GB","UK");tags.put("UAE","AE");tags.put("GER","DE");tags.put("HOLLAND","NL");
        tags.put("UKRAINE","UA");tags.put("TURKEY","TR");
    }
    static Locale locale(String code){return new Locale("",code.equals("UK")?"GB":code);}
    static String label(String code){return locale(code).getDisplayCountry(Locale.ENGLISH);}
    static void add(String code,String url){
        if(!feeds.containsKey(code))feeds.put(code,new ArrayList<>());
        feeds.get(code).add(url);
    }
    static String tag(String value){
        String text=value.trim().toUpperCase(Locale.ROOT);
        String exact=tags.get(text);
        if(exact!=null)return exact;
        int pos=text.indexOf('|');
        if(pos>0&&tags.containsKey(text.substring(0,pos).trim()))return tags.get(text.substring(0,pos).trim());
        Matcher match=PREFIX.matcher(text);
        return match.find()?tags.get(match.group(1)):null;
    }
    static String region(LiveList.Channel row){
        int bracket=row.name.lastIndexOf('[');
        if(bracket>=0&&row.name.endsWith("]")){
            String suffix=tag(row.name.substring(bracket+1,row.name.length()-1));
            if(suffix!=null)return suffix;
        }
        String code=tag(row.group);
        if(code==null)code=tag(row.name);
        if(code!=null)return code;
        Matcher m=SUFFIX.matcher(row.guideId);
        return m.find()?tags.get(m.group(1).toUpperCase(Locale.ROOT)):null;
    }
    static String clean(String value,String code){
        String name=value.trim();
        if(code.equals(tag(name))||name.toUpperCase(Locale.ROOT).endsWith("["+code+"]")){
            int pipe=name.indexOf('|');
            if(pipe>=0)name=name.substring(pipe+1);
            else name=PREFIX.matcher(name).replaceFirst("");
        }
        name=name.replaceFirst("(?i)\\s*\\["+code+"\\]$","");
        String clean=code.equals("UK")?XmlGuide.ukName(name):ChannelIndex.normalize(name);
        if(code.equals("BE")){
            if(clean.matches("vrt 1( (fhd|hd|sd))?"))return "vrt 1";
            if(clean.matches("vtm ?[2-4]( (fhd|hd|sd))?"))return clean.replaceFirst(" (fhd|hd|sd)$","").replace(" ","");
        }
        if(code.equals("NL")&&clean.startsWith("ziggo sport "))return clean.replaceFirst(" (fhd|hd|sd)$","");
        if(code.equals("FR")&&clean.startsWith("canal+"))
            return clean.replaceFirst(" (fhd|hd|sd)$","").replace(" ","");
        return clean;
    }
    static String key(LiveList.Channel c){return c.group+"\u001f"+c.name+"\u001f"+c.guideId;}
    static boolean handles(String url){return WORLD.equals(url)||url.startsWith(PICK);}
    interface Progress {boolean next(String country,int number,int total);}
    interface Loader {XmlGuide load(String url,Set<String> ids,Set<String> names,String code)throws Exception;}
    static XmlGuide merge(String url,List<LiveList.Channel> channels,Progress progress,Loader loader)throws Exception{
        Map<String,List<LiveList.Channel>> buckets=new LinkedHashMap<>();
        List<LiveList.Channel> unknown=new ArrayList<>();
        for(LiveList.Channel row:channels){
            String code=region(row);
            if(code==null){unknown.add(row);continue;}
            if(!buckets.containsKey(code))buckets.put(code,new ArrayList<>());
            buckets.get(code).add(row);
        }
        Set<String> selected=new LinkedHashSet<>();
        if(WORLD.equals(url))selected.addAll(buckets.keySet());
        else for(String code:url.substring(PICK.length()).split(","))if(feeds.containsKey(code))selected.add(code);
        if(selected.isEmpty())throw new XmlGuide.Failure("No country labels recognised. Choose guide countries manually.");
        XmlGuide output=new XmlGuide();
        output.aliases.put("#world","");
        int number=0,count=0,failed=0;
        for(String code:selected){
            List<LiveList.Channel> rows=new ArrayList<>(unknown);
            if(buckets.containsKey(code))rows.addAll(buckets.get(code));
            number++;
            if(rows.isEmpty())continue;
            Set<String> ids=new HashSet<>(),names=new HashSet<>();
            for(var row:rows){
                if(!row.guideId.isEmpty())ids.add(row.guideId);
                names.add(clean(row.name,code));
            }
            for(String feed:feeds.get(code)){
                if(!progress.next(label(code),number,selected.size()))throw new InterruptedIOException();
                XmlGuide part;
                try{part=loader.load(feed,ids,names,code);}
                catch(Exception error){
                    if(Thread.currentThread().isInterrupted())throw error;
                    failed++;continue;
                }
                for(var row:rows){
                    String id=part.listings.containsKey(row.guideId)?row.guideId:part.aliases.get(clean(row.name,code));
                    if(id==null||id.isEmpty()||!part.listings.containsKey(id))continue;
                    String scoped=code+":"+id,alias=key(row),prior=output.aliases.get(alias);
                    if(prior!=null){
                        if(!prior.startsWith(code+":")&&region(row)==null)output.aliases.put(alias,"");
                        continue;
                    }
                    if(!output.listings.containsKey(scoped)){
                        count+=part.listings.get(id).size();
                        if(count>50000)throw new XmlGuide.Failure("Too many programmes. Choose fewer guide countries.");
                        output.listings.put(scoped,part.listings.get(id));
                    }
                    output.aliases.put(alias,scoped);
                }
            }
        }
        output.listings.keySet().retainAll(new HashSet<>(output.aliases.values()));
        if(output.listings.isEmpty()&&failed>0)throw new XmlGuide.Failure("No listings matched. "+failed+" feeds unavailable. Try fewer countries or refresh later.");
        output.missed=failed;
        return output;
    }
}
