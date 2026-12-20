package com.kidstory.backend.dto;

import com.kidstory.backend.entity.LocationBible;

import java.util.List;

/**
 * Ebeveynin gördüğü mekân bilgisi (Türkçe). Resim modeline giden İngilizce çevre bilgisi (tarif, ışık, sabit öğeler)
 * gösterilmez. images: yöneticinin yüklediği örnek resimlerin adresleri; ilki kapak olarak kullanılır.
 * artUrl: örnek resim yoksa gösterilen hazır çizim (mekân türüne göre; uygun çizim yoksa null).
 */
public record LocationResponse(Long id, String name, String environmentType, String atmosphereDescription,
                               List<String> images, String artUrl) {

    private static final java.util.Locale TR = java.util.Locale.forLanguageTag("tr");
    // Anahtar kelime → çizim (static/img/places). Sıra önemli: ilk eşleşen kazanır.
    private static final java.util.Map<String, String> ART = new java.util.LinkedHashMap<>();
    static {
        for (String k : List.of("gök", "bulut", "şato", "uzay", "yıldız")) ART.put(k, "bulut");
        for (String k : List.of("deniz", "kıyı", "kumsal", "sahil", "plaj", "göl", "koy")) ART.put(k, "kumsal");
        for (String k : List.of("orman", "çayır", "bahçe", "çiçek", "köy", "dağ", "park")) ART.put(k, "orman");
    }

    /** Türü ya da adı bilinen bir mekân çizimine denk geliyorsa adresini döner. */
    public static String art(String environmentType, String name) {
        for (String text : new String[] {environmentType, name}) {
            if (text == null) {
                continue;
            }
            String t = text.toLowerCase(TR);
            for (var e : ART.entrySet()) {
                if (t.contains(e.getKey())) {
                    return "/img/places/" + e.getValue() + "-800.webp";
                }
            }
        }
        return null;
    }

    public static LocationResponse from(LocationBible l, List<String> images) {
        return new LocationResponse(l.getId(), l.getName(), l.getEnvironmentType(), l.getAtmosphereDescription(), images,
                art(l.getEnvironmentType(), l.getName()));
    }

    /** Kapak resmi: ilk örnek resim; yoksa null. */
    public String cover() {
        return images == null || images.isEmpty() ? null : images.getFirst();
    }

    /** Gösterilecek resim: örnek resim, yoksa hazır çizim; ikisi de yoksa null. */
    public String picture() {
        String cover = cover();
        return cover != null ? cover : artUrl;
    }
}
