# Flashcards — Ripetizione dilazionata

Web app **offline-first** per studiare flashcard di vocabolario con **ripetizione dilazionata (SRS)**. Nessun backend, nessun account: tutti i dati restano nel browser.

## Funzionalità

- **SRS SM-2 semplificato** — ogni carta ha `ease`, `interval`, `repetitions`, `lapses`, `due`. Le risposte sono `again` / `hard` / `good` / `easy`.
- **Coda di sessione intelligente** — 5 ripassi ogni nuova carta, con limiti giornalieri configurabili.
- **Modalità Quiz** — scelta multipla con distrattori pescati dallo stesso mazzo.
- **Statistiche** — totale carte, nuove/in apprendimento/consolidate, precisione, streak giornaliera, heatmap ultime 8 settimane, attività ultimi 7 giorni.
- **Gestione mazzi e carte** — CRUD completo con dialog accessibili.
- **Backup JSON** — export e import (merge o replace) da Impostazioni.
- **PWA** — installabile, con service worker e cache versionata.
- **Tema chiaro/scuro** — toggle manuale + rispetto di `prefers-color-scheme`.
- **Accessibilità** — focus visibile, tastiera (Spazio/Invio per girare, 1–4 per rispondere, Esc per uscire), dialog con focus trap, `aria-live` sulle notifiche.

## Stack

- Vanilla JS (ES modules), nessun framework
- IndexedDB con fallback trasparente a localStorage
- CSS custom properties, tema chiaro/scuro
- Vitest per i test
- Service worker con precache + stale-while-revalidate

## Avvio locale

```bash
npm install
npm run dev          # http://localhost:3000

```

## Aggiornamenti automatici (app Android)

L'app Android controlla da sola le nuove versioni pubblicate come
**GitHub Release** di questo repo (`micmax1000-afk/flashcard2`):

- controllo automatico ogni 12 ore (WorkManager), con notifica una sola
  volta per nuova build; toccando la notifica si apre il controllo;
- in **Impostazioni → Aggiornamenti**: versione attuale, pulsante
  «Controlla aggiornamenti» e interruttore «Avvisami delle nuove versioni»;
- dialogo con le note della release, «Aggiorna» / «Più tardi», progresso
  del download, verifica che l'APK sia firmato con la stessa chiave prima
  di installare e dialogo «Novità» una volta dopo l'aggiornamento;
- bozze e prerelease vengono sempre ignorate (anche la vecchia release
  «latest»).

Il numero di build è nel tag della release (`v1.1.0-b<build>`) e coincide
con il `versionCode` dell'APK (`1000 + numero della run` di GitHub Actions,
vedi `android/app/build.gradle`).

### Passi manuali una tantum

1. **Workflow**: incolla il contenuto di `docs/workflow-build-apk.yml` in
   `.github/workflows/build-apk.yml`, sostituendo tutto il file attuale
   (su questo branch, così la CI della PR parte subito; la release viene
   pubblicata solo dai push su `main`).
2. **Keystore di firma**: aggiungi il file binario
   `resources/signing/flashcard2-debug.keystore` al repo. Senza, la build
   usa la firma debug temporanea del runner (con avviso nei log) e gli
   aggiornamenti non si installano sopra la versione precedente.
3. **Prima installazione con la nuova firma**: la prima APK firmata con il
   keystore fisso non si installa sopra le vecchie build (firma diversa):
   esporta prima il backup da Impostazioni, disinstalla la vecchia app,
   installa la nuova e reimporta il backup. Da lì in poi gli aggiornamenti
   arrivano da soli, conservando i dati.
