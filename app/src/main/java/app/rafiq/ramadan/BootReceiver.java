package app.rafiq.ramadan;

import android.content.*;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) { Adhan.scheduleNext(c); }
}
