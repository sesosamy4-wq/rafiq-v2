package app.rafiq.ramadan;

import android.app.*;
import android.content.*;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import org.json.JSONArray;

/** Keeps a list of [time, text, sound, tab], arms one alarm for the next entry and shows notifications. */
final class Adhan {
    private static final String[][] SOUNDS = {{"n1","جرس هادئ"},{"n2","قطرات"},{"n3","هلال"},{"n4","ناي"},{"n5","قيثارة"},{"n6","نسيم"},{"def","نغمة الموبايل"}};

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("adhan", Context.MODE_PRIVATE); }
    private static AlarmManager alarms(Context c) { return (AlarmManager) c.getSystemService(Context.ALARM_SERVICE); }

    static void save(Context c, String json) { prefs(c).edit().putString("list", json).putLong("last", System.currentTimeMillis()).apply(); scheduleNext(c); }

    static void cancel(Context c) {
        prefs(c).edit().remove("list").apply();
        alarms(c).cancel(pending(c, 1, null));
    }

    private static PendingIntent pending(Context c, int code, Intent extras) {
        Intent i = new Intent(c, AlarmReceiver.class);
        if (extras != null) i.putExtras(extras);
        return PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void arm(Context c, long at, int code, Intent extras) {
        AlarmManager am = alarms(c);
        PendingIntent p = pending(c, code, extras);
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, open), p);
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
        }
    }

    /** One-off test notification a few seconds from now. */
    static void test(Context c, String text, String sound) {
        Intent e = new Intent().putExtra("direct", true).putExtra("text", text).putExtra("sound", sound).putExtra("tab", "today");
        arm(c, System.currentTimeMillis() + 10000, 2, e);
    }

    static void scheduleNext(Context c) {
        try {
            SharedPreferences p = prefs(c);
            JSONArray list = new JSONArray(p.getString("list", "[]"));
            long after = Math.max(p.getLong("shown", 0), System.currentTimeMillis());
            for (int i = 0; i < list.length(); i++) {
                long at = list.getJSONArray(i).getLong(0);
                if (at > after) { arm(c, at, 1, null); return; }
            }
        } catch (Exception ignored) { }
    }

    /** Shows every entry that is due (and not older than 10 minutes), then arms the next one. */
    static void fire(Context c) {
        try {
            SharedPreferences p = prefs(c);
            JSONArray list = new JSONArray(p.getString("list", "[]"));
            long now = System.currentTimeMillis(), shown = p.getLong("shown", 0), top = shown;
            for (int i = 0; i < list.length(); i++) {
                JSONArray it = list.getJSONArray(i);
                long at = it.getLong(0);
                if (at > now + 5000) break;
                if (at > shown && at >= now - 600000) { show(c, it.getString(1), it.getString(2), it.getString(3), it.length() > 4 ? it.getString(4) : "رفيق رمضان", at); }
                if (at > top) top = at;
            }
            p.edit().putLong("shown", top).apply();
        } catch (Exception ignored) { }
        scheduleNext(c);
    }

    static int rawId(Context c, String sound) { return c.getResources().getIdentifier(sound, "raw", c.getPackageName()); }

    static void show(Context c, String text, String sound, String tab) { show(c, text, sound, tab, "رفيق رمضان", System.currentTimeMillis()); }

    static void show(Context c, String text, String sound, String tab, String title, long when) {
        boolean en = !title.contains("رفيق");
        String clock = new java.text.SimpleDateFormat("h:mm a", en ? java.util.Locale.ENGLISH : new java.util.Locale("ar", "EG")).format(new java.util.Date(when));
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        int raw = "def".equals(sound) ? 0 : rawId(c, sound);
        String label = "نغمة الموبايل";
        for (String[] s : SOUNDS) if (s[0].equals(sound)) label = s[1];
        // a channel's sound is fixed once created, so each tone has its own channel
        String id = raw != 0 ? "tone_" + sound : "tone_def";
        Uri uri = raw != 0 ? Uri.parse("android.resource://" + c.getPackageName() + "/" + raw)
                : RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        NotificationChannel ch = new NotificationChannel(id, "تنبيهات رفيق رمضان - " + label, NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(uri, new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        ch.enableVibration(true);
        nm.createNotificationChannel(ch);
        int nid = (int) (System.currentTimeMillis() % 100000000);
        Intent open = new Intent(c, MainActivity.class).putExtra("tab", tab).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, nid, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        nm.notify(nid, new Notification.Builder(c, id)
                .setSmallIcon(R.drawable.ic_moon)
                .setContentTitle(title + " · " + clock)
                .setWhen(when).setShowWhen(true).setUsesChronometer(true)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build());
    }
}
