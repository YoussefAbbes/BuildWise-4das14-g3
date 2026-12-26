package com.dynamika.buildwise.search.enums;

import java.text.Normalizer;
import java.util.Locale;

public enum AlertKind {
    TASK_DELAY("retard"),
    BUDGET_OVERRUN("dépassement"),
    MATERIAL_SHORTAGE("pénurie"),
    WORKER_SAFETY("sécurité");

    private final String label;   // le nom montré à l'écran

    AlertKind(String label) {
        this.label = label;
    }

    /** Le mot est-il le début du nom, avec ou sans accents ? */
    public boolean named(String word) {
        return word.length() > 1 && plain(label).startsWith(plain(word));
    }

    private static String plain(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
