package com.kidstory.backend.service;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Çocuğun adı LLM'e gönderilmez. Model çocuk için uydurma bir yer tutucu ad kullanır; burada gerçek adla değiştirilir.
 * Kesme işaretinden sonraki hal eki, gerçek adın ünlü uyumuna göre yeniden çekimlenir:
 * "Kiko'nun" → "Ada'nın", "Kiko'ya" → "Can'a", "Kiko'da" → "Burak'ta".
 */
public final class ChildNamePersonalizer {

    private static final Locale TR = Locale.forLanguageTag("tr");
    private static final String BACK = "aıou";
    private static final String FRONT = "eiöü";
    private static final String ROUND = "ouöü";
    private static final String HARD = "çfhkpsşt";

    private ChildNamePersonalizer() {
    }

    public static String apply(String text, String placeholder, String name) {
        Pattern p = Pattern.compile("(?<!\\p{L})" + Pattern.quote(placeholder)
                + "(?:(['’])(\\p{L}+))?(?!\\p{L})(?:(\\s+)(da|de|DA|DE|mı|mi|mu|mü|mısın|misin|musun|müsün)(?!\\p{L}))?");
        Matcher m = p.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String word = m.group(2) == null ? name : name + "'" + inflect(name, m.group(2));
            String replacement = m.group(4) == null ? word : word + m.group(3) + particle(word, m.group(4));
            m.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(out);
        return out.toString();
    }

    public static boolean mentions(String text, String placeholder) {
        return Pattern.compile("(?<!\\p{L})" + Pattern.quote(placeholder) + "(?!\\p{L})").matcher(text).find();
    }

    /** Ek, biçimine göre sınıflanır ve gerçek ada göre yeniden kurulur. Tanınmayan ek olduğu gibi bırakılır. */
    static String inflect(String name, String suffix) {
        String s = suffix.toLowerCase(TR);
        String word = name.trim().toLowerCase(TR);
        word = word.substring(word.lastIndexOf(' ') + 1);
        char last = word.isEmpty() ? 'e' : word.charAt(word.length() - 1);
        boolean endsVowel = (BACK + FRONT).indexOf(last) >= 0;
        boolean hard = HARD.indexOf(last) >= 0;
        char vowel = lastVowel(word);
        boolean back = BACK.indexOf(vowel) >= 0;
        boolean round = ROUND.indexOf(vowel) >= 0;
        String i4 = back ? (round ? "u" : "ı") : (round ? "ü" : "i");
        String a2 = back ? "a" : "e";
        String d = hard ? "t" : "d";

        if (s.matches("n?[ıiuü]n")) {
            return endsVowel ? "n" + i4 + "n" : i4 + "n";
        }
        if (s.matches("[dt][ae]n")) {
            return d + a2 + "n";
        }
        if (s.matches("[dt][ae]")) {
            return d + a2;
        }
        if (s.matches("y?l[ae]")) {
            return endsVowel ? "yl" + a2 : "l" + a2;
        }
        if (s.matches("y?[ae]")) {
            return endsVowel ? "y" + a2 : a2;
        }
        if (s.matches("y?[ıiuü]")) {
            return endsVowel ? "y" + i4 : i4;
        }
        return suffix;
    }

    /** Ayrı yazılan "da/de" ve soru eki "mı/mi/mu/mü" önündeki kelimenin son ünlüsüne uyar ("Ada da", "Can mı", "Ömür mü"). */
    static String particle(String word, String particle) {
        String w = word.toLowerCase(TR).replace("'", "");
        char vowel = lastVowel(w);
        boolean back = BACK.indexOf(vowel) >= 0;
        boolean round = ROUND.indexOf(vowel) >= 0;
        String p = particle.toLowerCase(TR);
        String out;
        if (p.equals("da") || p.equals("de")) {
            out = back ? "da" : "de";
        } else {
            String i4 = back ? (round ? "u" : "ı") : (round ? "ü" : "i");
            out = "m" + i4 + (p.length() > 2 ? "s" + i4 + "n" : "");
        }
        return particle.equals(particle.toUpperCase(TR)) ? out.toUpperCase(TR) : out;
    }

    private static char lastVowel(String word) {
        for (int i = word.length() - 1; i >= 0; i--) {
            char c = word.charAt(i);
            if ((BACK + FRONT).indexOf(c) >= 0) {
                return c;
            }
        }
        return 'e';
    }
}
