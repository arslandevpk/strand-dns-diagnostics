package app.strand.dns;

import android.app.Application;
import io.bitdrift.capture.Capture.Logger;
import io.bitdrift.capture.providers.session.SessionConfiguration;

public final class StrandApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        if (!BuildConfig.BITDRIFT_SDK_KEY.isEmpty()) {
            Logger.start(BuildConfig.BITDRIFT_SDK_KEY, new SessionConfiguration());
        }
    }
}
