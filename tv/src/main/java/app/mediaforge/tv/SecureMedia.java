package app.mediaforge.tv;

import android.content.Context;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.ResolvingDataSource;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import java.io.IOException;

/** Keep HTTP out of movies, trailers and their nested playlists. */
final class SecureMedia {
    static DefaultMediaSourceFactory factory(Context context){
        return new DefaultMediaSourceFactory(new ResolvingDataSource.Factory(
            new DefaultDataSource.Factory(context),spec->{
                if("http".equalsIgnoreCase(spec.uri.getScheme()))throw new IOException("HTTPS required");
                return spec;
            }));
    }
}
