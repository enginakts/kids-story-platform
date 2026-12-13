# Masal Dünyası — Mobil Uygulama Planı

Hedef cihaz: **1080 × 2340 px** telefon (19.5:9). Android'de bu ekran yaklaşık **411 × 891 dp** demektir
(yoğunluk ≈ 2.625); tasarım dp üzerinden yapılır, piksel üzerinden değil. Diğer boyutlar (küçük telefon,
büyük telefon, tablet) aynı ölçüler ekran genişliğinden türetilerek desteklenir.

Web sitesi birebir kopyalanmaz: **işleyiş** (akışlar, kurallar, veriler) aynen taşınır, **görünüm** mobile
göre yeniden tasarlanır. Web'deki renk kimliği korunur.

---

## 1. Kullanılan skill'ler (`.claude/skills/`)

| Skill | Kaynak | Ne için |
|---|---|---|
| `react-native-best-practices` | Callstack | Performans: FPS, açılış süresi, listeler, bellek, gereksiz yeniden çizim |
| `vercel-react-native-skills` | Vercel | React Native kod kuralları: liste, animasyon, UI kalıpları, platform farkları |
| `ui-ux-pro-max` | (önceden kurulu) | Dokunma hedefi, güvenli alan, erişilebilirlik, mobil teslim öncesi kontrol listesi |
| `emilkowalski-motion` | (önceden kurulu) | Ölçülü mikro etkileşim ve geçişler |
| `design-system` | (önceden kurulu) | Tasarım belirteçleri (renk, boşluk, yazı, köşe, gölge) |

Callstack ve Vercel skill'leri MIT lisanslı; indirildikten sonra incelendi (zararlı komut yok).
Expo'ya özel skill'ler proje saf React Native olduğu için kaldırıldı.

---

## 2. Teknik temel

- **Saf React Native (React Native CLI) + TypeScript**, React Native 0.89, klasör: `mobile/`.
  `android/` ve `ios/` klasörleri projede durur ve elle yönetilir.
- **Gezinme:** React Navigation — alt sekmeler (`@react-navigation/bottom-tabs`, ortadaki kubbeli düğme
  için özel sekme çubuğu) + yığın (`@react-navigation/native-stack`) + tam ekran modal (sihirbaz, okuyucu).
- **Temel paketler:** `react-native-safe-area-context` (kurulu), `react-native-screens`,
  `react-native-svg` (kubbe ve ikonlar), `react-native-reanimated` + `react-native-gesture-handler`
  (hareket ve kaydırma), ses çalma için bir oynatıcı paketi, güvenli depo için `react-native-keychain`.
  Her paket eklenmeden önce React Native 0.89 uyumu ve web önizlemesinde çalışıp çalışmadığı kontrol edilir.
- Klasör düzeni:
  ```
  mobile/
  ├── App.tsx            # sağlayıcılar + gezinme kökü
  ├── index.js           # telefon giriş noktası
  ├── src/navigation/    # sekme ve yığın tanımları
  ├── src/screens/       # ekranlar (her ekran bir klasör)
  ├── src/components/    # ortak bileşenler (alt çubuk, kart, düğme…)
  ├── src/api/           # backend istemcisi + oturum
  ├── src/hooks/
  ├── src/theme.ts       # tasarım belirteçleri
  └── web/               # yalnızca masaüstü önizlemesi (react-native-web + webpack)
  ```
- **Önizleme penceresi:** `npm run web` → `http://localhost:8081`, masaüstünde 411 × 891 telefon penceresi
  (react-native-web). Yalnızca telefonda çalışan paketler için önizlemede `*.web.ts` karşılıkları yazılır;
  telefon kodu bunlardan etkilenmez.
- **Gerçek cihaz:** Android Studio + Android SDK kurulunca `npx react-native run-android` (USB ile telefon
  ya da emülatör). Bu makinede şu an Android SDK yok ve emülatör için bellek yetersiz.
- **Veri:** backend'deki hazır REST API (`/api/v1`), JWT ile. Erişim belirteci 15 dk, yenileme belirteci
  30 gün → belirteçler cihazın güvenli deposunda (Android Keystore / iOS Keychain, `react-native-keychain`)
  tutulur, süresi dolunca sessizce yenilenir. Telefondan bilgisayardaki backend'e erişim: Android
  emülatöründe `10.0.2.2:8080`, gerçek telefonda bilgisayarın yerel ağ IP'si.

---

## 3. Web'deki işleyiş → mobil karşılığı

| Web akışı | API'de var mı | Mobilde |
|---|---|---|
| Kayıt, giriş, çıkış, e-posta doğrulama, şifre sıfırlama | ✅ `/api/v1/auth/*` | Giriş / Kayıt / Şifremi unuttum ekranları |
| Çocuk profilleri (liste, ekle, düzenle, sil) | ✅ `/api/v1/children` | "Çocuklarım" sekmesi + düzenleme sayfası |
| Masal sihirbazı (çocuk, ana karakter, ≤2 yan karakter, mekân, tema, anlatım, uzunluk, çocuğu masala kat) | ✅ `POST /api/v1/stories`, `/options`, `/characters`, `/locations` | Ortadaki kubbeli **Hikaye oluştur** düğmesi → adım adım sihirbaz |
| Masal listesi | ✅ `GET /api/v1/stories` | "Masallarım" |
| Masal okuyucu (sahne metni, görsel, ses) | ✅ `GET /stories/{id}`, sahne görsel/ses uçları | Tam ekran okuyucu, kaydırmalı sahneler, ses çalar |
| Görsel / ses üretimini başlatma | ✅ `POST /{id}/images`, `/{id}/audio` | Okuyucuda düğmeler + ilerleme |
| Üretim ilerlemesi (`media-status`) | ⚠️ yalnızca web | API'ye eklenecek (ya da detaydaki `progress` alanı kullanılacak) |
| Masalı kaydet / kaydetme (24 saat sonra silinir) | ❌ yalnızca web | API'ye `save` / `discard` eklenecek |
| Başlık değiştirme | ❌ yalnızca web | API'ye eklenecek |
| Profil: ad, şifre, kullanım, veri dışa aktarma, hesap silme | ❌ yalnızca web | API'ye `/api/v1/account/*` olarak eklenecek |
| Tanıtım sayfaları (nasıl çalışır, kahramanlar, mekân ve tema, örnek masal, güvenlik) | — | Uygulamada gerekmez; giriş öncesi kısa tanıtım ekranları ile sınırlı |

> Backend'e eklenecek uçlar, web'deki mevcut servis metotlarını çağıran ince `@RestController`
> metotları olur; iş kuralı tekrar yazılmaz.

---

## 4. Ekran haritası (öneri)

**Giriş öncesi:** Karşılama (2–3 kısa tanıtım kartı) → Giriş / Kayıt / Şifremi unuttum.

**Giriş sonrası — alt çubuk (en fazla 5 öğe):**

| Sol | | Orta | | Sağ |
|---|---|---|---|---|
| Ana sayfa | Masallarım | **Hikaye oluştur** (kubbeli, çubuktan taşan) | Çocuklarım | Profil |

- **Ana sayfa:** son masal, çocuk kısayolları, kalan hak.
- **Hikaye oluştur:** tam ekran sihirbaz (her adım tek ekran, büyük seçim kartları, ilerleme çubuğu).
- **Okuyucu:** alt çubuk gizlenir; sahneler yatay kaydırma, oynat/duraklat, sahne noktaları.

---

## 5. Tasarım ilkeleri

- **Renkler (web'den):** zemin `#f2f0e4`, koyu `#0e0d0d`, vurgu `#f24405`, yumuşak vurgu `#ff8c00`,
  yüzey `#e6e3d4`, çizgi `#dcd8c6` → `src/theme.ts` içinde belirteç; bileşenlerde ham renk yok.
- **Ölçüler:** 4/8 dp boşluk ızgarası, dokunma hedefi ≥ 48 dp, gövde yazısı ≥ 16 dp.
- **Duyarlılık:** ölçüler ekran genişliğinden türetilir; güvenli alanlar (çentik, alt çizgi) her ekranda.
- **Hareket:** kısa (150–250 ms), yalnızca transform/opacity, "hareketi azalt" ayarına uyum.
- **Erişilebilirlik:** her düğmede ekran okuyucu etiketi, yeterli kontrast, odak sırası görsel sırayla aynı.
- **İkonlar:** tek bir vektör ikon ailesi; emoji ikon olarak kullanılmaz.

---

## 6. Mimari ayrıntılar

- **Gezinme ağacı**
  ```
  RootStack
  ├── (oturum yok)  Giriş · Kayıt · Şifremi unuttum
  └── (oturum var)
      ├── Sekmeler (özel alt çubuk, ekranda sabit; içerik altından kayar)
      │   ├── Ana sayfa · Masallarım · [Hikaye oluştur] · Çocuklarım · Profil
      ├── Hikaye oluştur (tam ekran modal, adım adım)
      ├── Masal okuyucu (tam ekran)
      └── Çocuk ekle / düzenle
  ```
- **Alt çubuk:** sekme çubuğu ekranın altına sabitlenir (konumu mutlak); her ekran kayan içeriğinin altına
  çubuk yüksekliği kadar boşluk bırakır. Kubbeli orta düğme sekme değildir, oluşturma ekranını açar.
- **API istemcisi (`src/api/`):** tek `fetch` sarmalayıcısı. Her isteğe `Authorization: Bearer …` ekler,
  401'de yenileme belirteciyle bir kez yeniler ve isteği tekrarlar; yenileme de başarısızsa oturumu kapatır.
  Hatalar backend'in `ProblemDetail` biçiminden (`detail`, `errors{alan: mesaj}`) okunur ve alanın altında gösterilir.
- **Adres:** web önizlemesinde `/api` istekleri webpack üzerinden `localhost:8080`'e aktarılır (CORS gerekmez);
  Android emülatöründe `10.0.2.2:8080`; gerçek telefonda bilgisayarın yerel IP'si (`src/config.ts`).
- **Belirteç deposu:** telefonda `react-native-keychain`; web önizlemesinde `localStorage` (`*.web.ts`).
- **Ortak bileşenler:** `Screen` (güvenli alan + zemin + kaydırma), `Button` (birincil/ikincil/metin),
  `TextField` (etiket, hata, parola göster/gizle), `Checkbox`, `ScreenHeader`, `EmptyState`, `BottomNav`.
- **İkonlar:** `lucide-react-native` (tek ikon ailesi, çizgi stili, `react-native-svg` üzerinde).

---

## 7. Aşamalar

1. **Proje iskeleti:** ✅ React Native CLI + telefon önizlemesi + tema belirteçleri.
2. ✅ **Gezinme + sabit alt çubuk:** React Navigation; 4 sekme + kubbeli orta düğme; çubuk kaydırmada sabit.
3. ✅ **Oturum:** giriş, kayıt (ebeveyn onayı), şifremi unuttum; belirteç saklama ve sessiz yenileme; çıkış.
4. **Çocuklarım:** liste, ekle, düzenle, sil (3–7 yaş, ilgi alanları, uyku saati).
5. **Hikaye oluştur sihirbazı:** çocuk → ana karakter → yan karakterler (≤2) → mekân → tema → anlatım →
   uzunluk → özet ve oluştur; üretim sırasında bekleme ekranı.
6. **Masallarım + okuyucu:** liste (kaydedilmemişlerde kalan süre), okuyucu (sahne görseli, metin, ses,
   sahne geçişi), görsel/ses üretimini başlatma ve ilerleme.
7. **Backend eksikleri:** `/api/v1` altına kaydet/kaydetme, başlık, medya durumu, profil (ad, parola,
   dışa aktarma, hesap silme) uçları + testleri.
8. **Ana sayfa:** son masallar, çocuk kısayolları, kalan hak.
9. **Profil:** hesap bilgileri, kullanım, gizlilik, çıkış, hesap silme.
10. **Cila:** boş/yükleme/hata durumları, hareket, erişilebilirlik ve performans denetimi, farklı ekran boyutları.
11. **Gerçek cihaz ve yayın** (istenirse): Android SDK ile telefonda deneme, simge, açılış ekranı,
    imzalı Android derlemesi (APK/AAB); iOS için Xcode (Mac gerekir).
