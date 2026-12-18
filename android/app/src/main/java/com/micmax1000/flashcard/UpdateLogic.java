package com.micmax1000.flashcard;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Logica pura dell'aggiornamento (niente classi Android): provata dai test unitari. */
public final class UpdateLogic {
    private UpdateLogic() {}

    public static final class Release {
        public final String tag;
        public final int code;
        public final String name;
        public final String notes;
        public final String apkUrl;
        public final long size;

        Release(String tag, int code, String name, String notes, String apkUrl, long size) {
            this.tag = tag;
            this.code = code;
            this.name = name;
            this.notes = notes;
            this.apkUrl = apkUrl;
            this.size = size;
        }
    }

    private static final Pattern CODE_PATTERN = Pattern.compile("-b(\\d+)$");

    /** "v1.1.0-b1020" -> 1020 */
    public static Integer codeFromTag(String tag) {
        if (tag == null) return null;
        Matcher m = CODE_PATTERN.matcher(tag.trim());
        if (!m.find()) return null;
        try {
            return Integer.parseInt(m.group(1));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Le versioni di prova non si propongono mai. */
    public static boolean isProva(String tag) {
        return tag != null && tag.contains("-prova");
    }

    /** Legge il JSON di una release GitHub. Null se manca l'APK o il numero di build. */
    public static Release parseRelease(String json) {
        try {
            return parseRelease(new JSONObject(json));
        } catch (Exception e) {
            return null;
        }
    }

    static Release parseRelease(JSONObject o) {
        try {
            String tag = o.optString("tag_name", null);
            if (tag == null) return null;
            Integer code = codeFromTag(tag);
            if (code == null) return null;
            JSONArray assets = o.optJSONArray("assets");
            if (assets == null) return null;
            JSONObject apk = null;
            for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.optJSONObject(i);
                if (a != null && a.optString("name", "").endsWith(".apk")) {
                    apk = a;
                    break;
                }
            }
            if (apk == null) return null;
            String url = apk.optString("browser_download_url", null);
            if (url == null || url.isEmpty()) return null;
            String name = o.isNull("name") ? tag : o.optString("name", tag);
            String notes = o.isNull("body") ? "" : o.optString("body", "");
            return new Release(tag, code, name, notes, url, apk.optLong("size", 0L));
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean isNewer(Release release, long installedCode) {
        return release != null && release.code > installedCode;
    }

    /**
     * Dall'elenco delle release GitHub: la build più nuova, escluse bozze,
     * prerelease (così la vecchia release «latest» viene ignorata) e versioni «prova».
     */
    public static Release pickBest(String jsonArray) {
        try {
            JSONArray arr = new JSONArray(jsonArray);
            Release best = null;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                if (o.optBoolean("prerelease", false)) continue;
                if (o.optBoolean("draft", false)) continue;
                if (isProva(o.optString("tag_name", ""))) continue;
                Release r = parseRelease(o);
                if (r != null && (best == null || r.code > best.code)) best = r;
            }
            return best;
        } catch (Exception e) {
            return null;
        }
    }
}
