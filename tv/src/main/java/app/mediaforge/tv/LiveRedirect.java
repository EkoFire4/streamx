package app.mediaforge.tv;

import android.net.Uri;
import androidx.media3.datasource.*;
import java.net.URI;
import java.io.IOException;
import java.util.*;

final class LiveRedirect implements DataSource {
    private final DataSource upstream;
    LiveRedirect(DataSource upstream){this.upstream=upstream;}
    static String target(String base,String location)throws IOException{
        try{
            if(location==null||location.trim().isEmpty())throw new IOException();
            URI next=URI.create(base).resolve(location.trim());
            String url=next.toString();
            if("http".equalsIgnoreCase(next.getScheme())){
                if(next.getPort()==80)url="https://"+next.getHost()+next.getRawPath()+
                    (next.getRawQuery()==null?"":"?"+next.getRawQuery());
                else url="https"+url.substring(4);
                if(next.getRawUserInfo()!=null||next.getHost()==null||next.getRawFragment()!=null)throw new IOException();
            }
            if(LiveList.secure(url))return url;
        }catch(IllegalArgumentException ignored){}
        throw new IOException("Invalid channel redirect");
    }
    @Override public long open(DataSpec spec)throws IOException{
        Set<String> seen=new HashSet<>();
        for(int hop=0;;hop++){
            String url=spec.uri.toString();
            if(!LiveList.secure(url)||!seen.add(url))throw new IOException("Invalid channel redirect");
            try{return upstream.open(spec);}
            catch(HttpDataSource.InvalidResponseCodeException error){
                int code=error.responseCode;
                if(hop>=4||spec.httpMethod!=DataSpec.HTTP_METHOD_GET||
                    !(code==301||code==302||code==303||code==307||code==308))throw error;
                String location=null;
                for(Map.Entry<String,List<String>> entry:error.headerFields.entrySet()){
                    if("Location".equalsIgnoreCase(entry.getKey())&&!entry.getValue().isEmpty())
                        location=entry.getValue().get(0);
                }
                String next;
                try{next=target(url,location);}catch(IOException invalid){throw error;}
                upstream.close();
                spec=spec.buildUpon().setUri(Uri.parse(next)).setHttpRequestHeaders(Collections.emptyMap()).build();
            }
        }
    }
    @Override public void addTransferListener(TransferListener listener){upstream.addTransferListener(listener);}
    @Override public Uri getUri(){return upstream.getUri();}
    @Override public Map<String,List<String>> getResponseHeaders(){return upstream.getResponseHeaders();}
    @Override public int read(byte[] buffer,int offset,int length)throws IOException{return upstream.read(buffer,offset,length);}
    @Override public void close()throws IOException{upstream.close();}
}
