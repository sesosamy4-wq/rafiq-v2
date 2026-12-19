package app.rafiq.ramadan;

import android.content.*;

public class AlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (i.getBooleanExtra("direct", false)) Adhan.show(c, i.getStringExtra("text"), i.getStringExtra("sound"), i.getStringExtra("tab"));
        else Adhan.fire(c);
    }
}
