package com.micmax1000.flashcard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class UpdateLogicTest {
    private static final String JSON =
            "{\"tag_name\":\"v1.1.0-b1020\",\"name\":\"Flashcard 1.1.0 (build 1020)\",\"body\":\"Novità\","
                    + "\"assets\":[{\"name\":\"notes.txt\",\"browser_download_url\":\"https://x/notes.txt\",\"size\":10},"
                    + "{\"name\":\"flashcard2.apk\",\"browser_download_url\":\"https://x/flashcard2.apk\",\"size\":8765432}]}";

    @Test
    public void numeroDiBuildDalTag() {
        assertEquals(Integer.valueOf(1020), UpdateLogic.codeFromTag("v1.1.0-b1020"));
        assertEquals(Integer.valueOf(1019), UpdateLogic.codeFromTag(" v1.0.0-b1019 "));
        assertNull(UpdateLogic.codeFromTag("v1.1.0"));
        assertNull(UpdateLogic.codeFromTag("latest"));
        assertNull(UpdateLogic.codeFromTag("v1.1.0-beta"));
    }

    @Test
    public void leggeLaRelease() {
        UpdateLogic.Release r = UpdateLogic.parseRelease(JSON);
        assertEquals(1020, r.code);
        assertEquals("v1.1.0-b1020", r.tag);
        assertEquals("Flashcard 1.1.0 (build 1020)", r.name);
        assertEquals("https://x/flashcard2.apk", r.apkUrl);
        assertEquals(8765432L, r.size);
        assertEquals("Novità", r.notes);
    }

    @Test
    public void senzaApkONumeroNonCeAggiornamento() {
        assertNull(UpdateLogic.parseRelease("{\"tag_name\":\"v1-b5\",\"assets\":[]}"));
        assertNull(UpdateLogic.parseRelease(
                "{\"tag_name\":\"v1\",\"assets\":[{\"name\":\"a.apk\",\"browser_download_url\":\"u\"}]}"));
        assertNull(UpdateLogic.parseRelease("non è json"));
    }

    @Test
    public void confrontoVersioni() {
        UpdateLogic.Release r = UpdateLogic.parseRelease(JSON);
        assertTrue(UpdateLogic.isNewer(r, 1019));
        assertFalse(UpdateLogic.isNewer(r, 1020));
        assertFalse(UpdateLogic.isNewer(r, 2000));
        assertFalse(UpdateLogic.isNewer(null, 1));
    }

    @Test
    public void sceglieLaBuildPiuNuova() {
        String list = "["
                + "{\"tag_name\":\"v1.0.0-b1019\",\"prerelease\":false,\"assets\":[{\"name\":\"flashcard2.apk\",\"browser_download_url\":\"u1\"}]},"
                + "{\"tag_name\":\"v1.1.0-b1020\",\"prerelease\":false,\"assets\":[{\"name\":\"flashcard2.apk\",\"browser_download_url\":\"u2\"}]}"
                + "]";
        assertEquals(1020, UpdateLogic.pickBest(list).code);
        assertNull(UpdateLogic.pickBest("[]"));
        assertNull(UpdateLogic.pickBest("non è json"));
    }

    @Test
    public void vecchiaLatestEPrereleaseEscluse() {
        // La vecchia release «latest» (prerelease, senza numero di build) viene ignorata
        String list = "["
                + "{\"tag_name\":\"latest\",\"prerelease\":true,\"assets\":[{\"name\":\"Flashcard-debug.apk\",\"browser_download_url\":\"u0\"}]},"
                + "{\"tag_name\":\"v1.2.0-b1100\",\"prerelease\":true,\"assets\":[{\"name\":\"flashcard2.apk\",\"browser_download_url\":\"u1\"}]},"
                + "{\"tag_name\":\"v1.1.0-b1020\",\"prerelease\":false,\"assets\":[{\"name\":\"flashcard2.apk\",\"browser_download_url\":\"u2\"}]}"
                + "]";
        assertEquals(1020, UpdateLogic.pickBest(list).code);
    }

    @Test
    public void bozzeEVersioniProvaEscluse() {
        String list = "["
                + "{\"tag_name\":\"v1.3.0-b1200\",\"draft\":true,\"prerelease\":false,\"assets\":[{\"name\":\"flashcard2.apk\",\"browser_download_url\":\"u1\"}]},"
                + "{\"tag_name\":\"v1.2.0-prova-b1100\",\"draft\":false,\"prerelease\":false,\"assets\":[{\"name\":\"flashcard2.apk\",\"browser_download_url\":\"u2\"}]},"
                + "{\"tag_name\":\"v1.1.0-b1020\",\"draft\":false,\"prerelease\":false,\"assets\":[{\"name\":\"flashcard2.apk\",\"browser_download_url\":\"u3\"}]}"
                + "]";
        assertEquals(1020, UpdateLogic.pickBest(list).code);
        assertTrue(UpdateLogic.isProva("v1.2.0-prova-b1100"));
        assertFalse(UpdateLogic.isProva("v1.1.0-b1020"));
    }
}
