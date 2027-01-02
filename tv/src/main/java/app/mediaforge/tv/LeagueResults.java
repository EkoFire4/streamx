package app.mediaforge.tv;

import java.io.*;
import java.net.HttpURLConnection;
import java.util.*;
import org.json.*;

/** Results-based fallback, without administrative adjustments. */
final class LeagueResults {
    static final String[] CODES={"E0","","SP1","I1","D1","F1"};
    static final String[] FIELDS={"gamesPlayed","wins","ties","losses","pointDifferential","points"};
    static final class Row {
        final String name;
        int played,wins,draws,losses,gd,goals;
        Row(String name){this.name=name;}
        int points(){return 3*wins+draws;}
        void record(int scored,int conceded){
            played++;gd+=scored-conceded;goals+=scored;
            if(scored>conceded)wins++;else if(scored==conceded)draws++;else losses++;
        }
    }
    final Map<String,Row> teams=new HashMap<>();
    String date="";
    Row team(String name){
        if(!teams.containsKey(name))teams.put(name,new Row(name));
        return teams.get(name);
    }
    static LeagueResults parse(BufferedReader in,String code)throws IOException{
        LeagueResults result=new LeagueResults();
        String header=in.readLine();
        if(header==null||!header.contains("Date,Time,HomeTeam,AwayTeam,FTHG,FTAG,"))throw new IOException();
        Set<String> seen=new HashSet<>();
        String line;
        while((line=in.readLine())!=null){
            String[] f=line.split(",",8);
            if(f.length<8||!code.equals(f[0])||!f[5].matches("[0-9]{1,2}")||!f[6].matches("[0-9]{1,2}"))continue;
            if(!seen.add(f[3]+"|"+f[4]))continue;
            int home=Integer.parseInt(f[5]),away=Integer.parseInt(f[6]);
            result.team(f[3]).record(home,away);result.team(f[4]).record(away,home);
            result.date=f[1];
            if(seen.size()>500)throw new IOException();
        }
        if(result.teams.isEmpty())throw new IOException();
        return result;
    }
    List<Row> sorted(){
        List<Row> sorted=new ArrayList<>(teams.values());
        sorted.sort(Comparator.comparingInt(Row::points).thenComparingInt(r->r.gd).thenComparingInt(r->r.goals)
            .reversed().thenComparing(r->r.name));
        return sorted;
    }
    static String fullName(int index,String name){
        if(index!=0)return name;
        switch(name){
            case "Man City":return "Manchester City";
            case "Man United":return "Manchester United";
            case "Nott'm Forest":return "Nottingham Forest";
            case "Brighton":return "Brighton & Hove Albion";
            case "Bournemouth":return "AFC Bournemouth";
            case "Coventry":case "Hull":return name+" City";
            case "Leeds":case "Newcastle":return name+" United";
            case "Ipswich":return "Ipswich Town";
            case "Tottenham":return "Tottenham Hotspur";
            default:return name;
        }
    }
    static JSONObject load(int index){
        try{
            JSONObject data=Api.get("https://site.api.espn.com/apis/v2/sports/"+SportsCalendar.ALL[index].path+"/standings",4500,6000);
            JSONArray rows=data.getJSONArray("children").getJSONObject(0).getJSONObject("standings").getJSONArray("entries");
            if(rows.length()>0)return new JSONObject().put("rows",rows);
        }catch(Exception ignored){}
        if(CODES[index].isEmpty())return null;
        Calendar now=Calendar.getInstance();
        int year=now.get(Calendar.YEAR)-(now.get(Calendar.MONTH)<Calendar.JULY?1:0);
        String season=String.format(Locale.US,"%02d%02d",year%100,(year+1)%100);
        try{
            HttpURLConnection conn=Api.open("https://www.football-data.co.uk/mmz4281/"+season+"/"+CODES[index]+".csv");
            conn.setReadTimeout(10000);
            try(BufferedReader in=new BufferedReader(new InputStreamReader(conn.getInputStream(),"UTF-8"))){
                LeagueResults table=parse(in,CODES[index]);
                JSONArray rows=new JSONArray();
                for(Row row:table.sorted()){
                    int[] values={row.played,row.wins,row.draws,row.losses,row.gd,row.points()};
                    JSONArray stats=new JSONArray();
                    for(int i=0;i<values.length;i++)stats.put(new JSONObject().put("name",FIELDS[i]).put("displayValue",""+values[i]));
                    rows.put(new JSONObject().put("team",new JSONObject().put("displayName",fullName(index,row.name))).put("stats",stats));
                }
                return new JSONObject().put("rows",rows).put("date",table.date);
            }finally{conn.disconnect();}
        }catch(Exception unavailable){return null;}
    }
}
