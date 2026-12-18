package com.micmax1000.flashcard;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.content.FileProvider;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Controllo aggiornamenti dalle GitHub Releases del repo (stile web-launcher / Fase 1). */
public final class Updater {
    private Updater() {}

    public static final String REPO = "micmax1000-afk/flashcard2";
    public static final String EXTRA_UPDATE = "flashcard_update";
    private static final String CHANNEL = "aggiornamenti";
    private static final String WORK = "flashcard_update_check";
    private static final String PREFS = "flashcard_update";
    private static final int NOTIF_ID = 4402;

    public interface Progress {
        void onProgress(int percent);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static long installedCode(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) {
            return 0L;
        }
    }

    public static String installedName(Context c) {
        try {
            String n = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
            return n != null ? n : "?";
        } catch (Exception e) {
            return "?";
        }
    }

    public static boolean autoCheck(Context c) {
        return prefs(c).getBoolean("auto", true);
    }

    public static void setAutoCheck(Context c, boolean on) {
        prefs(c).edit().putBoolean("auto", on).apply();
        schedule(c);
    }

    /** Chiamata di rete: da eseguire fuori dal thread principale. */
    public static UpdateLogic.Release fetchLatest(Context c) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(
                "https://api.github.com/repos/" + REPO + "/releases?per_page=15").openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("User-Agent", "Flashcard-Updater");
        try {
            int status = conn.getResponseCode();
            if (status == 404) return null;
            if (status < 200 || status > 299) {
                throw new IOException("GitHub ha risposto HTTP " + status);
            }
            String body;
            try (InputStream in = conn.getInputStream()) {
                body = new String(readAll(in), StandardCharsets.UTF_8);
            }
            prefs(c).edit().putLong("last", System.currentTimeMillis()).apply();
            return UpdateLogic.pickBest(body);
        } finally {
            conn.disconnect();
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) >= 0) out.write(buf, 0, n);
        return out.toByteArray();
    }

    /** Scarica l'APK nella cache (update/). progress riceve 0..100, o -1 se la dimensione è ignota. */
    public static File download(Context c, UpdateLogic.Release r, Progress progress) throws IOException {
        File dir = new File(c.getCacheDir(), "update");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        File[] old = dir.listFiles();
        if (old != null) {
            for (File f : old) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
        File out = new File(dir, "flashcard2-" + r.code + ".apk");
        String url = r.apkUrl;
        HttpURLConnection conn;
        int hops = 0;
        while (true) { // GitHub rimanda al suo server dei file: seguiamo i rimandi a mano
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", "Flashcard-Updater");
            int status = conn.getResponseCode();
            if (status >= 300 && status <= 399 && hops++ < 5) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null) throw new IOException("Download non riuscito (HTTP " + status + ")");
                url = location;
                continue;
            }
            if (status != 200) {
                conn.disconnect();
                throw new IOException("Download non riuscito (HTTP " + status + ")");
            }
            break;
        }
        long total = conn.getContentLengthLong();
        if (total <= 0) total = r.size;
        try (InputStream in = conn.getInputStream(); FileOutputStream fos = new FileOutputStream(out)) {
            byte[] buf = new byte[64 * 1024];
            long done = 0;
            int last = -2;
            int n;
            while ((n = in.read(buf)) >= 0) {
                fos.write(buf, 0, n);
                done += n;
                int p = total > 0 ? (int) (done * 100 / total) : -1;
                if (p != last) {
                    last = p;
                    if (progress != null) progress.onProgress(p);
                }
            }
        } finally {
            conn.disconnect();
        }
        return out;
    }

    /** True se l'APK scaricato è firmato con la stessa chiave dell'app installata. Null se non verificabile. */
    @SuppressWarnings("deprecation")
    public static Boolean sameSignature(Context c, File apk) {
        try {
            PackageManager pm = c.getPackageManager();
            Set<String> a;
            Set<String> b;
            if (Build.VERSION.SDK_INT >= 28) {
                PackageInfo archive = pm.getPackageArchiveInfo(apk.getPath(), PackageManager.GET_SIGNING_CERTIFICATES);
                PackageInfo installed = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
                if (archive == null || archive.signingInfo == null || installed.signingInfo == null) return null;
                a = signatureSet(archive.signingInfo.getApkContentsSigners());
                b = signatureSet(installed.signingInfo.getApkContentsSigners());
            } else {
                PackageInfo archive = pm.getPackageArchiveInfo(apk.getPath(), PackageManager.GET_SIGNATURES);
                PackageInfo installed = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNATURES);
                if (archive == null) return null;
                a = signatureSet(archive.signatures);
                b = signatureSet(installed.signatures);
            }
            if (a == null || b == null) return null;
            return a.equals(b);
        } catch (Exception e) {
            return null;
        }
    }

    private static Set<String> signatureSet(Signature[] signatures) {
        if (signatures == null) return null;
        Set<String> set = new HashSet<>();
        for (Signature s : signatures) set.add(s.toCharsString());
        return set;
    }

    public static boolean canInstall(Context c) {
        return c.getPackageManager().canRequestPackageInstalls();
    }

    public static Intent installPermissionIntent(Context c) {
        return new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + c.getPackageName()));
    }

    public static void install(Context c, File apk) {
        Uri uri = FileProvider.getUriForFile(c, c.getPackageName() + ".files", apk);
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(intent);
    }

    /** Controllo periodico ogni 12 ore (se l'avviso è acceso); da chiamare all'apertura dell'app. */
    public static void schedule(Context c) {
        WorkManager wm = WorkManager.getInstance(c);
        if (!autoCheck(c)) {
            wm.cancelUniqueWork(WORK);
            return;
        }
        PeriodicWorkRequest req = new PeriodicWorkRequest.Builder(UpdateWorker.class, 12, TimeUnit.HOURS)
                .setConstraints(new Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build())
                .build();
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req);
    }

    /** Avvisa di una nuova versione una sola volta per build; toccando la notifica si apre il controllo. */
    public static void notifyIfNew(Context c, UpdateLogic.Release r) {
        SharedPreferences p = prefs(c);
        if (p.getInt("notified", 0) >= r.code) return;
        p.edit().putInt("notified", r.code).apply();
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel(
                CHANNEL, "Aggiornamenti", NotificationManager.IMPORTANCE_DEFAULT));
        Intent i = new Intent(c, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_UPDATE, true);
        PendingIntent pi = PendingIntent.getActivity(c, NOTIF_ID, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        android.app.Notification n = new NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Nuova versione di Flashcard")
                .setContentText(r.name + ": tocca per aggiornare")
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build();
        try {
            nm.notify(NOTIF_ID, n);
        } catch (SecurityException ignored) {
            // permesso notifiche negato: nessun avviso, il controllo manuale resta disponibile
        }
    }

    /** Note della versione in installazione, da mostrare una volta dopo l'aggiornamento («Novità»). */
    public static void rememberNotes(Context c, UpdateLogic.Release r) {
        prefs(c).edit()
                .putInt("notesCode", r.code)
                .putString("notes", r.notes)
                .putString("notesName", r.name)
                .apply();
    }

    /** Restituisce {nome, note} se l'app è appena stata aggiornata e le novità non sono ancora state mostrate. */
    public static String[] pendingNews(Context c) {
        SharedPreferences p = prefs(c);
        int now = (int) installedCode(c);
        int seen = p.getInt("seenCode", 0);
        p.edit().putInt("seenCode", now).apply();
        if (seen == 0 || seen >= now) return null;
        String notes = p.getString("notes", null);
        if (notes == null || notes.trim().isEmpty() || p.getInt("notesCode", 0) != now) return null;
        String name = p.getString("notesName", null);
        return new String[]{name != null ? name : installedName(c), notes};
    }
}
