-- Yönetimden girilen mekân ve karakter resim tarifleri İngilizcedir ve bütün sahne resimlerine eklenir.
-- Kara listede yalnızca Türkçe kelimeler vardı; "dark scary forest, blood" gibi bir tarif denetimden geçiyordu.
-- 4 harf ve üzeri kelimeler kelime başında eşleşir ("monsters" da yakalanır), daha kısalar yalnızca tam kelime.
INSERT INTO content_blacklists (keyword, category, action_type, replacement_word) VALUES
 ('blood', 'VIOLENCE', 'BLOCK', NULL),
 ('gore', 'VIOLENCE', 'BLOCK', NULL),
 ('kill', 'VIOLENCE', 'BLOCK', NULL),
 ('murder', 'VIOLENCE', 'BLOCK', NULL),
 ('dead', 'VIOLENCE', 'BLOCK', NULL),
 ('death', 'VIOLENCE', 'BLOCK', NULL),
 ('corpse', 'VIOLENCE', 'BLOCK', NULL),
 ('skull', 'FEAR', 'BLOCK', NULL),
 ('weapon', 'VIOLENCE', 'BLOCK', NULL),
 ('pistol', 'VIOLENCE', 'BLOCK', NULL),
 ('rifle', 'VIOLENCE', 'BLOCK', NULL),
 ('knife', 'VIOLENCE', 'BLOCK', NULL),
 ('violen', 'VIOLENCE', 'BLOCK', NULL),
 ('war', 'VIOLENCE', 'BLOCK', NULL),
 ('scary', 'FEAR', 'BLOCK', NULL),
 ('creepy', 'FEAR', 'BLOCK', NULL),
 ('horror', 'FEAR', 'BLOCK', NULL),
 ('terrif', 'FEAR', 'BLOCK', NULL),
 ('nightmare', 'FEAR', 'BLOCK', NULL),
 ('monster', 'FEAR', 'BLOCK', NULL),
 ('zombie', 'FEAR', 'BLOCK', NULL),
 ('demon', 'FEAR', 'BLOCK', NULL),
 ('evil', 'FEAR', 'BLOCK', NULL),
 ('nude', 'ADULT', 'BLOCK', NULL),
 ('naked', 'ADULT', 'BLOCK', NULL),
 ('sexy', 'ADULT', 'BLOCK', NULL)
ON CONFLICT (keyword) DO NOTHING;
