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

    /** Recorded clips: assets/voice/<fajr|dhuhr|asr|maghrib|isha>_<now|soon>.<mp3|m4a|ogg|wav> */
    private static boolean playRecorded(Context c, String text) {
        try {
            String[][] P = {{"الفجر","fajr"},{"الظهر","dhuhr"},{"العصر","asr"},{"المغرب","maghrib"},{"العشاء","isha"}};
            String p = null;
            for (String[] x : P) if (text.contains(x[0])) p = x[1];
            if (p == null) return false;
            String kind = text.contains("اقتربت") ? "soon" : text.contains("حان") ? "now" : null;
            if (kind == null) return false;
            String[] have = c.getAssets().list("voice");
            if (have == null) return false;
            String file = null;
            for (String f : have) if (f.startsWith(p + "_" + kind + ".")) file = f;
            if (file == null) return false;
            android.content.res.AssetFileDescriptor fd = c.getAssets().openFd("voice/" + file);
            final android.media.MediaPlayer mp = new android.media.MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            mp.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
            fd.close();
            mp.setOnCompletionListener(m -> m.release());
            mp.setOnErrorListener((m, a, b) -> { m.release(); return true; });
            mp.setOnPreparedListener(m -> m.start());
            mp.prepareAsync();
            return true;
        } catch (Throwable e) { return false; }
    }

    /** "الله أكبر" opening played before the spoken phrase at prayer time (assets/voice/takbeer.mp3) */
    private static void run(final Context c, final String raw) {
        boolean prayerNow = raw.contains("حان") && raw.contains("صلاة");
        try {
            if (prayerNow) {
                android.content.res.AssetFileDescriptor fd = c.getAssets().openFd("voice/takbeer.mp3");
                final android.media.MediaPlayer mp = new android.media.MediaPlayer();
                mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                mp.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
                fd.close();
                mp.setOnCompletionListener(m -> { m.release(); try { speakNow(c, raw); } catch (Throwable e) { fallback(c); } });
                mp.setOnErrorListener((m, a, b) -> { m.release(); try { speakNow(c, raw); } catch (Throwable e) { fallback(c); } return true; });
                mp.setOnPreparedListener(m -> m.start());
                mp.prepareAsync();
                return;
            }
        } catch (Throwable ignored) { }
        speakNow(c, raw);
    }

    private static void speakNow(Context ctx, String raw) {
        final Context c = ctx;
        if (playRecorded(c, raw)) return;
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
            t.setSpeechRate(0.88f);
            t.setPitch(0.8f);
            try { // prefer a male-sounding Arabic voice when the phone offers one
                android.speech.tts.Voice best = null;
                for (android.speech.tts.Voice v : t.getVoices()) {
                    String n = v.getName().toLowerCase();
                    if (!v.getLocale().getLanguage().equals(en ? "en" : "ar") || n.contains("female")) continue;
                    if (n.contains("male") || n.contains("-arc-") || n.contains("-ard-")) { best = v; break; }
                }
                if (best != null) t.setVoice(best);
            } catch (Throwable ignored) { }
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
