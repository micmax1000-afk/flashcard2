package com.micmax1000.flashcard;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.Locale;

/** Dialoghi dell'aggiornamento: controllo, note, download con progresso, installazione. */
public final class UpdateUi {
    private UpdateUi() {}

    public static void check(Activity activity, boolean manual) {
        if (manual) Toast.makeText(activity, "Controllo aggiornamenti…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            UpdateLogic.Release release = null;
            Exception error = null;
            try {
                release = Updater.fetchLatest(activity);
            } catch (Exception e) {
                error = e;
            }
            final UpdateLogic.Release r = release;
            final Exception err = error;
            activity.runOnUiThread(() -> {
                if (activity.isFinishing()) return;
                if (err != null) {
                    if (manual) showMessage(activity, "Aggiornamenti",
                            "Controllo non riuscito: verifica la connessione e riprova.");
                } else if (r == null) {
                    if (manual) showMessage(activity, "Aggiornamenti",
                            "Non ci sono ancora versioni pubblicate.");
                } else if (!UpdateLogic.isNewer(r, Updater.installedCode(activity))) {
                    if (manual) showMessage(activity, "Sei aggiornato",
                            "Hai già l'ultima versione (" + Updater.installedName(activity)
                                    + ", build " + Updater.installedCode(activity) + ").");
                } else {
                    String notes = r.notes == null || r.notes.trim().isEmpty()
                            ? "Miglioramenti e correzioni."
                            : r.notes.substring(0, Math.min(1200, r.notes.length()));
                    String message = notes + (r.size > 0
                            ? String.format(Locale.ITALIAN, "\n\nDimensione: %.1f MB", r.size / 1048576.0)
                            : "");
                    new AlertDialog.Builder(activity)
                            .setTitle("Nuova versione: " + r.name)
                            .setMessage(message)
                            .setPositiveButton("Aggiorna", (d, w) -> download(activity, r))
                            .setNegativeButton("Più tardi", null)
                            .show();
                }
            });
        }).start();
    }

    private static void download(Activity activity, UpdateLogic.Release r) {
        if (!Updater.canInstall(activity)) {
            new AlertDialog.Builder(activity)
                    .setTitle("Permesso necessario")
                    .setMessage("Per installare l'aggiornamento Android chiede di consentire a Flashcard "
                            + "di installare app sconosciute. Attivalo nella pagina che si apre, "
                            + "poi torna qui e tocca di nuovo «Aggiorna».")
                    .setPositiveButton("Apri impostazioni", (d, w) -> {
                        try {
                            activity.startActivity(Updater.installPermissionIntent(activity));
                        } catch (Exception ignored) {
                        }
                    })
                    .setNegativeButton("Annulla", null)
                    .show();
            return;
        }

        int pad = (int) (24 * activity.getResources().getDisplayMetrics().density);
        TextView label = new TextView(activity);
        label.setText("Download in corso…");
        ProgressBar bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setIndeterminate(true);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(label);
        box.addView(bar);
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Aggiornamento " + r.name)
                .setView(box)
                .setCancelable(false)
                .show();

        new Thread(() -> {
            File apk = null;
            Exception error = null;
            try {
                apk = Updater.download(activity, r, p -> activity.runOnUiThread(() -> {
                    if (p >= 0) {
                        bar.setIndeterminate(false);
                        bar.setProgress(p);
                        label.setText("Download " + p + "%");
                    }
                }));
            } catch (Exception e) {
                error = e;
            }
            final File downloaded = apk;
            final Exception err = error;
            activity.runOnUiThread(() -> {
                try {
                    dialog.dismiss();
                } catch (Exception ignored) {
                }
                if (activity.isFinishing()) return;
                if (downloaded == null) {
                    showMessage(activity, "Download non riuscito",
                            "Verifica la connessione e riprova. ("
                                    + (err != null && err.getMessage() != null ? err.getMessage() : "errore sconosciuto")
                                    + ")");
                    return;
                }
                if (Boolean.FALSE.equals(Updater.sameSignature(activity, downloaded))) {
                    showMessage(activity, "Firma diversa",
                            "Questa versione è firmata con una chiave diversa da quella installata: "
                                    + "Android chiederà di disinstallare l'app, e i dati andrebbero persi.\n\n"
                                    + "Prima esporta il backup (Impostazioni → «Esporta backup»), "
                                    + "poi disinstalla Flashcard e installa la nuova versione.");
                } else {
                    Updater.rememberNotes(activity, r);
                    try {
                        Updater.install(activity, downloaded);
                    } catch (Exception e) {
                        Toast.makeText(activity, "Impossibile avviare l'installazione", Toast.LENGTH_LONG).show();
                    }
                }
            });
        }).start();
    }

    /** «Novità» una volta sola dopo un aggiornamento. */
    public static void showNewsAfterUpdate(Activity activity) {
        String[] news = Updater.pendingNews(activity);
        if (news == null) return;
        String notes = news[1].substring(0, Math.min(2500, news[1].length()));
        new AlertDialog.Builder(activity)
                .setTitle("🎉 Novità di " + news[0])
                .setMessage(notes)
                .setPositiveButton("OK", null)
                .show();
    }

    private static void showMessage(Activity activity, String title, String message) {
        new AlertDialog.Builder(activity)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }
}
