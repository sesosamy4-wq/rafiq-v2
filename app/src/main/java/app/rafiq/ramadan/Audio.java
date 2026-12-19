package app.rafiq.ramadan;

import android.content.Context;
import android.util.Base64;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;

/** Per-surah offline audio: files live in the app's private storage, one mp3 per ayah. */
final class Audio {
    interface Progress { void on(int done, int total, String status); }
    static volatile boolean stop = false;
    private static volatile boolean busy = false;

    private static boolean okFolder(String f) { return f != null && f.matches("[A-Za-z0-9_./-]+") && !f.contains(".."); }
    private static File dir(Context c, String folder) { return new File(c.getFilesDir(), "audio/" + folder.replace('/', '_')); }
    private static String name(int s, int a) { return String.format("%03d%03d.mp3", s, a); }

    /** JSON {"2":[ayahsDownloaded,bytes],...} */
    static String list(Context c, String folder) {
        if (!okFolder(folder)) return "{}";
        File[] fs = dir(c, folder).listFiles();
        java.util.TreeMap<Integer, long[]> m = new java.util.TreeMap<>();
        if (fs != null) for (File f : fs) {
            String n = f.getName();
            if (!n.endsWith(".mp3") || n.length() != 10) continue;
            int s = Integer.parseInt(n.substring(0, 3));
            long[] v = m.containsKey(s) ? m.get(s) : new long[2];
            v[0]++; v[1] += f.length(); m.put(s, v);
        }
        StringBuilder b = new StringBuilder("{");
        for (java.util.Map.Entry<Integer, long[]> e : m.entrySet()) {
            if (b.length() > 1) b.append(',');
            b.append('"').append(e.getKey()).append("\":[").append(e.getValue()[0]).append(',').append(e.getValue()[1]).append(']');
        }
        return b.append('}').toString();
    }

    static String b64(Context c, String folder, int s, int a) {
        if (!okFolder(folder)) return "";
        File f = new File(dir(c, folder), name(s, a));
        if (!f.isFile() || f.length() == 0) return "";
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] d = new byte[(int) f.length()];
            int off = 0, r;
            while (off < d.length && (r = in.read(d, off, d.length - off)) > 0) off += r;
            return Base64.encodeToString(d, Base64.NO_WRAP);
        } catch (IOException e) { return ""; }
    }

    static void delete(Context c, String folder, int s) {
        if (!okFolder(folder)) return;
        File[] fs = dir(c, folder).listFiles();
        if (fs != null) for (File f : fs) if (f.getName().startsWith(String.format("%03d", s))) f.delete();
    }

    static void download(Context c, String folder, int sura, int count, Progress p) {
        if (!okFolder(folder) || busy) return;
        busy = true; stop = false;
        new Thread(() -> {
            String status = "done";
            try {
                File d = dir(c, folder); d.mkdirs();
                for (int a = 1; a <= count; a++) {
                    if (stop) { status = "cancel"; break; }
                    File out = new File(d, name(sura, a));
                    if (!out.isFile() || out.length() == 0) {
                        boolean ok = false;
                        for (int t = 0; t < 3 && !ok && !stop; t++) ok = fetch("https://everyayah.com/data/" + folder + "/" + name(sura, a), out);
                        if (!ok) { status = stop ? "cancel" : "err"; break; }
                    }
                    p.on(a, count, "run");
                }
            } catch (Exception e) { status = "err"; }
            busy = false;
            p.on(0, count, status);
        }).start();
    }

    private static boolean fetch(String u, File out) {
        File tmp = new File(out.getPath() + ".part");
        try {
            HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection();
            h.setConnectTimeout(15000); h.setReadTimeout(20000);
            if (h.getResponseCode() != 200) return false;
            try (InputStream in = h.getInputStream(); FileOutputStream o = new FileOutputStream(tmp)) {
                byte[] b = new byte[16384]; int r;
                while ((r = in.read(b)) > 0) o.write(b, 0, r);
            }
            return tmp.length() > 0 && tmp.renameTo(out);
        } catch (Exception e) { tmp.delete(); return false; }
    }
}
