package app.rafiq.ramadan;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.util.Locale;

/** Speaks a short Arabic sentence with the phone's own text-to-speech voice. */
final class Speaker {
    private static TextToSpeech tts;

    static void say(Context ctx, String raw) {
        final Context app = ctx.getApplicationContext();
        final String r = raw;
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            try { run(app, r); } catch (Throwable e) { fallback(app); }
        });
    }

    private static void fallback(Context c) {
        try {
            android.media.Ringtone rt = android.media.RingtoneManager.getRingtone(c,
                    android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION));
            if (rt != null) rt.play();
        } catch (Throwable ignored) { }
    }

    private static void run(Context ctx, String raw) {
        final Context c = ctx;
        int cut = raw.indexOf(" (");
        final String text = (cut > 0 ? raw.substring(0, cut) : raw).replace("ﷺ", "صلى الله عليه وسلم");
        if (text.length() > 140) return;
        final boolean en = text.matches(".*[A-Za-z].*");
        final android.os.PowerManager.WakeLock wl = ((android.os.PowerManager) c.getSystemService(Context.POWER_SERVICE))
                .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "rafiq:tts");
        wl.acquire(20000);
        final TextToSpeech[] box = new TextToSpeech[1];
        box[0] = new TextToSpeech(c, status -> {
            TextToSpeech t = box[0];
            if (status != TextToSpeech.SUCCESS || t == null) { fallback(c); release(t, wl); return; }
            int r = t.setLanguage(en ? Locale.ENGLISH : new Locale("ar"));
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) { fallback(c); release(t, wl); return; }
            t.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            t.setSpeechRate(0.9f);
            t.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { }
                @Override public void onDone(String id) { release(t, wl); }
                @Override public void onError(String id) { release(t, wl); }
            });
            t.speak(text, TextToSpeech.QUEUE_FLUSH, new Bundle(), "rafiq");
        });
    }

    private static void release(TextToSpeech t, android.os.PowerManager.WakeLock wl) {
        try { if (t != null) { t.stop(); t.shutdown(); } } catch (Exception ignored) { }
        try { if (wl.isHeld()) wl.release(); } catch (Exception ignored) { }
    }
}
