package com.kidstory.backend.controller;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HeroArtTests {

    private final HeroArt art = new HeroArt();

    @Test
    void mapsCatalogueAndPresetSpeciesToPictures() {
        assertThat(art.of("Tavşan")).isEqualTo("tavsan.webp");
        assertThat(art.of("Yavru Aslan")).isEqualTo("aslan.webp");
        assertThat(art.of("Yavru Fil")).isEqualTo("fil.webp");
        assertThat(art.of("Ayıcık")).isEqualTo("ayi.webp");
        assertThat(art.of("Baykuş")).isEqualTo("baykus.webp");
        assertThat(art.of("Robot")).isEqualTo("robot.webp");
    }

    @Test
    void placesFallBackToDrawingByTypeOrName() {
        assertThat(com.kidstory.backend.dto.LocationResponse.art("Orman", "Çiçekli Orman")).isEqualTo("/img/places/orman-800.webp");
        assertThat(com.kidstory.backend.dto.LocationResponse.art("Gökyüzü", "Bulut Şatosu")).isEqualTo("/img/places/bulut-800.webp");
        assertThat(com.kidstory.backend.dto.LocationResponse.art("Deniz kıyısı", "Kumsal Köyü")).isEqualTo("/img/places/kumsal-800.webp");
        assertThat(com.kidstory.backend.dto.LocationResponse.art("Çöl", "Kum Tepeleri")).isNull();
        // Örnek resim yüklenmişse o gösterilir
        var withPhoto = new com.kidstory.backend.dto.LocationResponse(1L, "Çiçekli Orman", "Orman", "", java.util.List.of("/library/images/9"),
                "/img/places/orman-800.webp");
        assertThat(withPhoto.picture()).isEqualTo("/library/images/9");
    }

    @Test
    void unknownOrEmptySpeciesHasNoPicture() {
        assertThat(art.of("Zürafa")).isNull();
        assertThat(art.of("  ")).isNull();
        assertThat(art.of(null)).isNull();
    }
}
