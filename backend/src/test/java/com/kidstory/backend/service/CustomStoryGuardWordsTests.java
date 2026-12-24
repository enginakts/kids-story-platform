package com.kidstory.backend.service;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Sıkı sözlük: masum ifadeler geçer, yasaklı kök başka yerde geçiyorsa yine yakalanır. */
class CustomStoryGuardWordsTests {

    @ParameterizedTest
    @ValueSource(strings = {
            "Kurşun kalemiyle güneş çizdi.", "Pamuk kapıyı itti ve içeri girdi.", "Leo salıncağı hafifçe itip güldü.",
            "Silahsız, barışçı bir şövalye vardı.", "Kaçırılan topu birlikte aradılar.", "Kar topu savaşı yaptılar.",
            "Birlikte mısır patlattılar.", "Muzları ezip kek yaptılar.", "Kumsalda şeytan minaresi buldu.",
            "Kuş kanatlarını açtı, biraz uçtu."})
    void innocentPhrasesPass(String text) {
        assertThat(CustomStoryGuard.strictWord(text)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Kurşun sesi duyuldu.", "Arkadaşını itti ve kaçtı.", "Silahsız adam silahı aldı.", "Kaçırılan çocuk ağladı.",
            "Büyük bir savaş başladı.", "Kurşun kalemi bıraktı, bıçağı aldı.", "Balonu patlattı.", "Kılıcını çekti.", "Yumruğunu sıktı.", "Kapıyı itti, kavga etti."})
    void harmfulWordsAreStillCaught(String text) {
        assertThat(CustomStoryGuard.strictWord(text)).isPresent();
    }
}
