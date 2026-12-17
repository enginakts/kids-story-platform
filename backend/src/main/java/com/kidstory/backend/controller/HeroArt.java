package com.kidstory.backend.controller;

import com.kidstory.backend.service.CharacterCatalog;
import org.springframework.stereotype.Component;

/**
 * Karakter türü için ana sayfadaki iki renkli kahraman resmini bulur (static/img/heroes).
 * Şablonlarda kullanılır: th:src="@{'/img/heroes/' + ${@heroArt.of(c.species)}}". Eşleşme yoksa null döner;
 * şablon o zaman elma avatarını gösterir.
 */
@Component("heroArt")
public class HeroArt {

    public String of(String species) {
        return CharacterCatalog.heroArt(species);
    }
}
