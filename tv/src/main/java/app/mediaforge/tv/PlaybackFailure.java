package app.mediaforge.tv;

import androidx.media3.common.PlaybackException;
import androidx.media3.datasource.HttpDataSource;

// Never expose provider messages, request URLs or response bodies.
final class PlaybackFailure {
    static String describe(PlaybackException error){
        if(error==null)return "Playback stalled. Try another source.";
        Throwable cause=error;
        for(int i=0;i<12&&cause!=null;i++,cause=cause.getCause()){
            if(cause instanceof HttpDataSource.InvalidResponseCodeException)
                return http(((HttpDataSource.InvalidResponseCodeException)cause).responseCode);
        }
        int code=error.errorCode;
        switch(code){
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED:
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT:
                return "Connection failed ("+code+"). Check the network or try another source.";
            case PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE:
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED:
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED:
                return "Unreadable media ("+code+"). Try a different source.";
            case PlaybackException.ERROR_CODE_DECODING_FAILED:
            case PlaybackException.ERROR_CODE_DECODER_INIT_FAILED:
            case PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED:
                return "Decoder failed ("+code+"). Try a different video or audio format.";
            default:return "Player error "+code+". Try another source.";
        }
    }
    static String http(int code){
        String action=code==429?"Rate limited. Wait before retrying.":
            code==401||code==403?"Access denied. Refresh sources and check your provider account.":
            code==404||code==410?"Link unavailable. Refresh sources.":
            code>=500?"Server error. Try another source or retry later.":"Request failed. Try another source.";
        return "HTTP "+code+" · "+action;
    }
}
