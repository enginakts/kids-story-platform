package com.kidstory.backend.service;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Yasaklı bir kök içerdiği hâlde masum olan ifadeler ("kurşun kalem", "kapıyı itti", "silahsız"). Sözlük denetiminden önce
 * metinden çıkarılır; çevresindeki kelimeler denetlenmeye devam eder. Kural: ifade tek başına hiçbir bağlamda şiddet,
 * korku ya da argo anlatmamalı. Kuşkulu olan eklenmez.
 */
final class InnocentPhrases {

    private static final Locale TR = Locale.forLanguageTag("tr");
    private static final String THINGS = "(?:kapıyı|kapısını|pencereyi|penceresini|perdeyi|salıncağı|salıncağını|kızağı|kızağını|arabayı|arabasını|topu|topunu"
            + "|sandalyeyi|sandalyesini|kutuyu|sepeti|taşı|kayayı|kayığı|tekneyi|dalı|dalları)";

    private static final Pattern PHRASES = Pattern.compile("(?<!\\p{L})(?:"
            + String.join("|",
            "kurşun\\s*kalem\\p{L}*",
            "silahsız\\p{L}*", "zehirsiz\\p{L}*", "alkolsüz\\p{L}*", "kansız\\p{L}*", "acıtma(?:dan|z)\\p{L}*",
            THINGS + "\\s+(?:(?:hafifçe|yavaşça|nazikçe|usulca|birlikte|sevinçle)\\s+)?(?:itti|itip)\\p{L}*",
            "kaçırılan\\s+(?:top|balon|uçurtma|otobüs|tren|vapur|gemi|fırsat)\\p{L}*",
            "kaçırılmayacak\\s+\\p{L}+",
            "(?:kar\\s*topu|yastık)\\s+savaş\\p{L}*",
            "mısır(?:ları|ı)?\\s+patlat\\p{L}*",
            "(?:muz|patates|havuç|çilek|hurma)\\p{L}*\\s+(?:ezip|ezdi)\\p{L}*",
            "şeytan\\s*minaresi\\p{L}*", "ittifak\\p{L}*")
            + ")(?!\\p{L})");

    private InnocentPhrases() {
    }

    /** Küçük harfe çevrilmiş metin; masum ifadelerin yerinde noktalama kalır (iki yandaki kelimeler birleşmez). */
    static String strip(String text) {
        return PHRASES.matcher(text.toLowerCase(TR)).replaceAll(" · ");
    }
}
