package app.mediaforge.tv;

import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.net.*;
import java.text.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Keep a bounded six-hour schedule for the channels in the active playlist. */
final class XmlGuide {
    static final class Show {
        final long start,end;
        final String title;
        String description="";
        Show(long start,long end,String title){this.start=start;this.end=end;this.title=title;}
        int progress(long now){return (int)Math.max(0,Math.min(100,100.0*(now-start)/(end-start)));}
    }
    final Map<String,TreeMap<Long,Show>> listings=new HashMap<>();
    static final String UK="https://epgshare01.online/epgshare01/epg_ripper_UK1.xml.gz";
    static String ukName(String value){
        String name=ChannelIndex.normalize(value).replaceFirst("^(uk|gb|united kingdom) *[|:]? *","");
        if(name.startsWith("skysp")&&!name.startsWith("skysports"))
            name="sky sports "+name.substring(5).trim();
        return name.replace("skysports","sky sports").replace("sky sports pl ","sky sports premier league ")
            .replace("sky sports mainevhd","sky sports main event hd").replace("sky sports fball","sky sports football")
            .replaceFirst("([a-z])hd$","$1 hd").replaceFirst(" sd$","");
    }
    int missed;
    long cachedAt;
    final Map<String,String> aliases=new HashMap<>();
    // Add only missing schedules. Do not change provider-wide ID or name matching.
    int supplement(XmlGuide part,List<LiveList.Channel> channels,long now){
        int added=0;
        for(var row:channels){
            String id=part.resolve(row);
            if(id==null||!part.listings.containsKey(id))continue;
            String existing=resolve(row);
            if(existing!=null&&(at(existing,now,false)!=null||at(existing,now,true)!=null))continue;
            String local="#regional:"+id;
            listings.put(local,part.listings.get(id));
            aliases.put("#regional:"+WorldGuide.key(row),local);
            added++;
        }
        return added;
    }
    String resolve(LiveList.Channel c){
        String extra=aliases.get("#regional:"+WorldGuide.key(c));
        if(extra!=null)return extra;
        if(aliases.containsKey("#world"))return aliases.get(WorldGuide.key(c));
        if(!c.guideId.isEmpty()&&listings.containsKey(c.guideId))return c.guideId;
        if(aliases.containsKey("#uk"))return aliases.get(ukName(c.name));
        return c.guideId.isEmpty()?aliases.get(ChannelIndex.normalize(c.name)):c.guideId;
    }
    Show at(String id,long now,boolean next){
        TreeMap<Long,Show> row=listings.get(id);
        if(row==null)return null;
        Map.Entry<Long,Show> e=next?row.higherEntry(now):row.floorEntry(now);
        return e==null||e.getValue().end<=now?null:e.getValue();
    }
    static String automatic(String playlist){
        if(playlist==null||!LiveList.secure(playlist))return null;
        URI u=URI.create(playlist);
        if(!u.getRawPath().endsWith("/get.php")||u.getRawQuery()==null)return null;
        String user=null,pass=null;
        for(String field:u.getRawQuery().split("&")){
            if(field.startsWith("username="))user=field;
            if(field.startsWith("password="))pass=field;
        }
        if(user==null||pass==null)return null;
        return playlist.substring(0,playlist.indexOf('?')-7)+"xmltv.php?"+user+"&"+pass;
    }
    static class Failure extends IOException {
        Failure(String reason){super(reason);}
    }
    static String redirect(String base,String location)throws Failure{
        if(location!=null)try{
            String next=new URL(new URL(base),location).toString();
            if(LiveList.secure(next))return next;
        }catch(MalformedURLException ignored){}
        throw new Failure("Guide redirect blocked. Use a direct HTTPS XMLTV link.");
    }
    static String reason(Exception e){
        if(e instanceof Failure)return e.getMessage();
        if(e instanceof SocketTimeoutException)return "Guide timed out. Try again or use a compressed XMLTV feed.";
        if(e instanceof javax.net.ssl.SSLException)return "Guide secure connection failed.";
        if(e instanceof org.xmlpull.v1.XmlPullParserException)return "Invalid XMLTV document.";
        return "Guide download failed. Check the connection and XMLTV address.";
    }
    static XmlGuide fetch(String url,List<LiveList.Channel> channels)throws Exception{
        return fetch(url,channels,(country,n,total)->true);
    }
    static XmlGuide fetch(String url,List<LiveList.Channel> channels,WorldGuide.Progress progress)throws Exception{
        if(!LiveList.secure(url))throw new IOException();
        if(WorldGuide.handles(url))return WorldGuide.merge(url,channels,progress,XmlGuide::download);
        Set<String> ids=new HashSet<>(),names=new HashSet<>();
        for(LiveList.Channel row:channels){
            if(UK.equals(url))names.add(ukName(row.name));
            if(row.guideId.isEmpty())names.add(ChannelIndex.normalize(row.name));
            else ids.add(row.guideId);
        }
        if(UK.equals(url))names.add("#uk");
        return download(url,ids,names,null);
    }
    static XmlGuide download(String url,Set<String> ids,Set<String> names,String code)throws Exception{
        for(int hop=0;hop<=5;hop++){
            HttpURLConnection c=Api.open(url);
            try{
                c.setConnectTimeout(20000);
                c.setReadTimeout(90000);
                c.setRequestProperty("Accept-Encoding","gzip, identity");
                int status=c.getResponseCode();
                if(status==301||status==302||status==303||status==307||status==308){
                    url=redirect(url,c.getHeaderField("Location"));
                    continue;
                }
                if(status!=200)throw new Failure("Guide provider returned HTTP "+status+".");
                try(BufferedInputStream in=new BufferedInputStream(c.getInputStream())){
                    in.mark(2);
                    boolean gzip=in.read()==31&&in.read()==139;
                    in.reset();
                    try(InputStream data=gzip?new GZIPInputStream(in,32768):in){
                        return parse(data,ids,names,System.currentTimeMillis(),code);
                    }
                }
            }finally{c.disconnect();}
        }
        throw new Failure("Too many guide redirects. Use a direct XMLTV link.");
    }
    private static long time(DateFormat format,String stamp){
        if(stamp==null)return -1;
        String s=stamp.trim();
        if(s.length()==14)s+=" +0000";
        ParsePosition pos=new ParsePosition(0);
        Date d=format.parse(s,pos);
        return d==null||pos.getIndex()!=s.length()?-1:d.getTime();
    }
    static XmlGuide parse(InputStream data,Set<String> ids,long now)throws Exception{
        return parse(data,ids,Collections.emptySet(),now);
    }
    static XmlGuide parse(InputStream data,Set<String> ids,Set<String> names,long now)throws Exception{
        return parse(data,ids,names,now,null);
    }
    static XmlGuide parse(InputStream data,Set<String> ids,Set<String> names,long now,String code)throws Exception{
        XmlGuide guide=new XmlGuide();
        if(names.contains("#uk"))guide.aliases.put("#uk","");
        Set<String> wanted=new HashSet<>(ids);
        String definition=null;
        SimpleDateFormat fmt=new SimpleDateFormat("yyyyMMddHHmmss Z",Locale.US);
        fmt.setLenient(false);
        XmlPullParser p=Xml.newPullParser();
        p.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
        // Some regional feeds declare the standard external DTD. Remove only that
        // exact declaration without resolving it. Reject all other DTDs below.
        BufferedInputStream input=new BufferedInputStream(data,32768);

        byte[] head=new byte[512];
        int length=0;
        while(length<head.length){
            int n=input.read(head,length,head.length-length);
            if(n<=0)break;
            length+=n;
        }
        String prefix=new String(head,0,length,java.nio.charset.StandardCharsets.ISO_8859_1);
        String declaration="<!DOCTYPE tv SYSTEM \"xmltv.dtd\">";
        int at=prefix.indexOf(declaration);
        if(at>=0&&at==prefix.indexOf("<!DOCTYPE")){
            Arrays.fill(head,at,at+declaration.length(),(byte)' ');
        }
        int skip=length>=3&&head[0]==(byte)0xef&&head[1]==(byte)0xbb&&head[2]==(byte)0xbf?3:0;
        data=new SequenceInputStream(new ByteArrayInputStream(head,skip,length-skip),input);
        p.setInput(new FilterInputStream(data){
            long left=192L*1024*1024;
            void check(int n)throws IOException{if(n>0&&(left-=n)<0)throw new Failure("Guide exceeds 192 MiB unpacked. Choose a smaller feed.");}
            public int read()throws IOException{int b=in.read();if(b!=-1)check(1);return b;}
            public int read(byte[] b,int off,int n)throws IOException{
                int got=in.read(b,off,n);check(got);return got;
            }
        },"UTF-8");
        int count=0,remaining=1000000;
        Show current=null;
        String id=null;
        long start=0,end=0;
        for(int type;(type=p.nextToken())!=XmlPullParser.END_DOCUMENT;){
            if(type==XmlPullParser.DOCDECL||p.getDepth()>24||Thread.currentThread().isInterrupted())throw new IOException();
            if(type!=XmlPullParser.START_TAG)continue;
            if(p.getDepth()==1&&!"tv".equals(p.getName()))throw new IOException();
            if(p.getDepth()==2){
                id=null;current=null;
                definition="channel".equals(p.getName())?p.getAttributeValue(null,"id"):null;
                if(!"programme".equals(p.getName()))continue;
                String channel=p.getAttributeValue(null,"channel");
                if(channel==null||!wanted.contains(channel))continue;
                start=time(fmt,p.getAttributeValue(null,"start"));
                if(start<0||start>now+21600000L)continue;
                end=time(fmt,p.getAttributeValue(null,"stop"));
                if(end>now&&end>start)id=channel;
            }else if(definition!=null&&!definition.isEmpty()&&p.getDepth()==3&&"display-name".equals(p.getName())){
                String name=code!=null?WorldGuide.clean(p.nextText(),code):names.contains("#uk")?ukName(p.nextText()):ChannelIndex.normalize(p.nextText());
                if(name.isEmpty()||!names.contains(name))continue;
                String prior=guide.aliases.get(name);
                String preferred=null;
                if("BE".equals(code)&&name.matches("vtm[2-4]"))preferred="VTM."+name.substring(3)+".be";
                if("FR".equals(code)&&name.startsWith("canal+"))preferred=name+".fr";
                if(preferred!=null&&preferred.equalsIgnoreCase(prior))continue;
                if(prior==null||prior.equals(definition)||definition.equalsIgnoreCase(preferred)){
                    guide.aliases.put(name,definition);
                    wanted.add(definition);
                }else guide.aliases.put(name,"");
            }else if(id!=null&&p.getDepth()==3&&"title".equals(p.getName())){
                String title=p.nextText().trim().replace('\n',' ');
                if(title.isEmpty())continue;
                if(++count>50000)throw new IOException();
                TreeMap<Long,Show> row=guide.listings.get(id);
                if(row==null){row=new TreeMap<>();guide.listings.put(id,row);}
                current=new Show(start,end,title.substring(0,Math.min(title.length(),160)));
                row.put(start,current);
                id=null;
            }else if(current!=null&&remaining>0&&p.getDepth()==3&&"desc".equals(p.getName())){
                String desc=p.nextText().trim().replace('\n',' ');
                current.description=desc.substring(0,Math.min(remaining,Math.min(260,desc.length())));
                remaining-=current.description.length();
                current=null;
            }
        }
        Set<String> valid=new HashSet<>(ids);
        valid.addAll(guide.aliases.values());
        guide.listings.keySet().retainAll(valid);
        return guide;
    }
}
