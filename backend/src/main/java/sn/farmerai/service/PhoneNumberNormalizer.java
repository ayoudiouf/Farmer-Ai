package sn.farmerai.service;

import java.util.ArrayList;
import java.util.List;

public final class PhoneNumberNormalizer {

    private PhoneNumberNormalizer() {}

    /**
     * Normalise un numéro de téléphone sénégalais en format standard 9 chiffres (ex: 771234567).
     * Supprime les espaces, tirets, points, parenthèses et préfixes pays (+221, 00221, 221).
     */
    public static String normalize(String telephone) {
        if (telephone == null) return null;
        String t = telephone.replaceAll("[\\s.\\-()]", "").trim();
        if (t.startsWith("+221")) {
            t = t.substring(4);
        } else if (t.startsWith("00221")) {
            t = t.substring(5);
        } else if (t.startsWith("221") && t.length() == 12) {
            t = t.substring(3);
        }
        return t;
    }

    /**
     * Retourne toutes les variantes possibles d'un numéro pour garantir la compatibilité
     * ascendante avec les comptes existants en base sans risquer de compte introuvable.
     */
    public static List<String> getVariants(String telephone) {
        List<String> variants = new ArrayList<>();
        if (telephone == null || telephone.isBlank()) {
            return variants;
        }
        String norm = normalize(telephone);
        if (norm != null && !norm.isBlank()) {
            variants.add(norm);
            variants.add("+221" + norm);
            variants.add("00221" + norm);
            variants.add("221" + norm);
        }
        String rawTrimmed = telephone.trim();
        if (!variants.contains(rawTrimmed)) {
            variants.add(rawTrimmed);
        }
        return variants;
    }
}
