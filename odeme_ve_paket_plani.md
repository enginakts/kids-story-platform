# Masal Dünyası — Paket ve Ödeme Planı

Hazırlanma tarihi: 17 Aralık 2026. **Durum:** P1 (veri ve kredi defteri) ve P2 (web ödeme) kodlandı;
satış kapalı. Gerçek sandbox anahtarıyla deneme henüz yapılmadı.
Fiyatlar ve oranlar **öneri**dir. Satış açılmadan önce iyzico, Google Play, Apple, mali müşavir ve
(gerekirse) avukatla doğrulanır. Doğrulanamayan her şey bölüm 11'de açık madde olarak durur.

---

## 1. Verilen kararlar

| Konu | Karar |
|---|---|
| Gelir modeli | **Yalnızca kredi paketleri** (abonelik yok) |
| Ödeme sağlayıcı | **iyzico** |
| Pazar ve para birimi | **Yalnızca Türkiye, TL** |
| Satış kanalı | **Hem web hem mobil** |

Sonuçları:
- Abonelik (otomatik yenileme, plan değişimi, dönem sonu iptali) **kapsam dışı**. Tekrarlayan ödeme
  karmaşıklığı yoktur.
- Her satış tek seferlik, geri alınabilir bir **kredi yüklemesi**dir.
- Mobilde dijital ürün satıldığı için **mağaza kuralları** zorunlu olarak devreye girer (bölüm 5).
  Bu, planın en riskli parçasıdır.

---

## 2. Projedeki mevcut durum

Projedeki dokümanlardan (`README.md`, `platform_mimari_ve_veritabani_rehberi.md`,
`adim_adim_gelistirme_plani.md`, `yeni_gorevler.md`) çıkarılanlar:

- **Kredi cüzdanı hazır:** `credit_wallets` (normal ve etkileşimli masal bakiyesi, `version` ile eşzamanlı
  çift harcama koruması, negatif bakiye kısıtı) ve `credit_transactions` (harcama, yükleme, iade;
  masala bağlı).
- **1 masal = 1 kredi.** `POST /api/v1/stories` bir kredi harcar. Kayıtta **3 masal hediye**, yanında
  1 etkileşimli masal kredisi görünüyor (etkileşimli masal özelliği henüz yok, `yeni_gorevler.md`'de
  "var olmayan özellik vaadi" olarak açık).
- **Abonelik tabloları var ama kullanılmayacak:** `subscription_plans` ve `parent_subscriptions`
  (Ücretsiz / Standart / Aile VIP). Ücretli planlar zaten kapalı. Kredi paketi modelinde bu tablolar
  gereksizdir (bölüm 11'de karar maddesi).
- **Üretim hatasında kredi iade edilmiyor:** Resim veya ses üretimi 3 denemede başarısız olursa masal
  geçerli kalır, kredi iade edilmez; ebeveyn "yeniden çiz / sesi yeniden hazırla" ile yalnızca eksik
  parçayı üretir. Para alınacağı için bu kural yeniden değerlendirilmeli (bölüm 8).
- **Yönetici kredi ekleme:** Gerekçe ve onay adımı yok, çift gönderim görülmüş (`yeni_gorevler.md`).
  Parayla kredi verilecekse bu düzeltilmeden bırakılmamalı.
- **Ebeveyn kilidi kaydı** (`parental_gate_attempts`) mimaride tanımlı: çocukların yanlışlıkla kredi
  harcamasını önlemek için.
- **Gerçek sağlayıcı maliyeti şu an ~0:** Metin, resim ve ses ücretsiz kotalarla çalışıyor (örneğin
  Cloudflare resim kotası günde yaklaşık 90 resim). Paket fiyatlandırması için **gerçek birim maliyet
  ölçülmeli**; ücretli kotaya geçildiğinde değişir.

---

## 3. Paket planı (onaylandı, 17 Aralık 2026)

### 3.1 Ürünler
| Kod | Ürün | İçerik | Satış fiyatı (KDV dahil) | Üstü çizili fiyat | Rozet | Masal başına | Tasarruf |
|---|---|---|---|---|---|---|---|
| — | **Hediye** | Kayıtta 3 kredi, bir kez | 0 TL | — | — | — | — |
| `STARTER` | **1. Başlangıç Paketi** | 10 kredi · 10 masal | **99 TL** | — | — | 9,90 TL | — |
| `ECONOMY` | **2. Ekonomik Paket** | 30 kredi · 30 masal | **255 TL** | 300 TL | "%15 İndirim" | 8,50 TL | 45 TL |
| `ADVANCED` | **3. Gelişmiş Paket** | 50 kredi · 50 masal | **400 TL** | 500 TL | "En Avantajlı" | 8,00 TL | 100 TL |

Fiyat listesi: 99 TL – 255 TL – 400 TL. **1 kredi = 1 masal.**

İlkeler:
- **Süre:** Başlangıç 3 ay, Ekonomik 6 ay, Gelişmiş 12 ay. Süre bitince paketten kalan krediler silinir, Keşfet kapanır, çocuk sınırı ücretsiz plana döner; masallar ve ekli çocuklar kalır. Yeni paket kalan kredilerin süresini de uzatır. Hediye krediler süresizdir.
- Etkileşimli masal kredisi **satılmaz**; özellik çıkana kadar pakette yer almaz.
- Mobil uygulamadaki **Keşfet yalnızca paket alanlara açıktır**; hediye krediler yetmez, iade edilen ya da süresi biten paket erişimi kapatır. Başlangıç ve Ekonomik pakette Keşfet **reklamlı**, Gelişmiş pakette **reklamsızdır**. Şimdilik reklam yerinde kendi tanıtımımız çıkar; reklam ağı seçilmedi.
- Paketler miktar, birim fiyat, süre, çocuk sınırı ve Keşfet reklamında ayrışır.
- Fiyat, üstü çizili fiyat ve rozet veritabanında durur; değiştirmek kod gerektirmez.
- "Masal başına" ve "tasarruf" değerleri ekranda **hesaplanır**, elle yazılmaz.

**Dikkat edilecek iki nokta (görseldeki tasarımdan):**
1. **Üstü çizili fiyat yasal risk taşıyabilir.** 300 TL ve 500 TL, kredi başına 10 TL varsayımıyla
   hesaplanmış referans fiyatlardır; bu paketler hiç bu fiyattan satılmadı. Türkiye'de indirimli satış
   kuralları, "önceki fiyat" olarak gösterilen tutarın belirli bir süre içinde gerçekten uygulanmış
   olmasını isteyebilir. Mali müşavir/avukat onayı gelene kadar üstü çizili fiyat **yerine**
   "Masal başına 8,50 TL · 45 TL tasarruf" ifadesi kullanılabilir. Uygulama bunu bir ayarla açıp
   kapatabilmelidir (`list_price_kurus` boşsa üstü çizili fiyat gösterilmez).
2. **Referans birim fiyat tutarsız.** Başlangıç paketinde masal başına 9,90 TL, indirim hesabında ise
   10 TL kullanılmış. Gelişmiş paketteki indirim %20'dir (rozette yüzde yok). Tasarruf metni
   Başlangıç paketine göre hesaplanırsa: Ekonomik 30 × 9,90 − 255 = **42 TL**, Gelişmiş
   50 × 9,90 − 400 = **95 TL** olur. Görseldeki 45 TL / 100 TL korunacaksa referans 10 TL/kredi
   olarak açıkça tanımlanır (bölüm 11, madde 10).

### 3.2 Net gelir örneği (web, iyzico)
Varsayımlar: KDV %20 dahil fiyattan ayrılır; iyzico komisyonu **%2,49 + 0,25 TL** (kaynaklarda
"başlayan" oran olarak geçiyor, gerçek oran iyzico teklifine bağlıdır; komisyon üzerindeki vergi
ayrıca doğrulanacak).

| Paket | Satış | KDV | KDV hariç | iyzico | Net | Net / kredi |
|---|---|---|---|---|---|---|
| Başlangıç | 99,00 | 16,50 | 82,50 | 2,72 | 79,78 | 7,98 |
| Ekonomik | 255,00 | 42,50 | 212,50 | 6,60 | 205,90 | 6,86 |
| Gelişmiş | 400,00 | 66,67 | 333,33 | 10,21 | 323,12 | 6,46 |

Net/kredi değerleri, bir masalın gerçek üretim maliyetinin (metin + resim + ses) **üstünde** kalmalıdır.
Mobil mağaza satışlarında mağaza payı ek olarak düşer ve net gelir daha azdır (bölüm 5); bu tablo
yalnızca web içindir.

---

## 4. Web ödeme akışı (iyzico)

**Önerilen yöntem: iyzico Ödeme Formu (Checkout Form, CF).** Kart bilgisi iyzico'nun barındırdığı
sayfada girilir; bizim sunucumuza ve veritabanımıza **hiç kart verisi gelmez** (PCI yükü yok).

### 4.1 Akış
1. Ebeveyn bir paket seçer → **Satın al**.
2. Backend bir **sipariş** (`payment_orders`) oluşturur: durum `PENDING`, paket, tutar, benzersiz
   `conversationId` (siparişle eşleşir).
3. Backend iyzico'da **CF Başlatma** isteği yapar; dönen ödeme sayfası bağlantısı/formu ebeveynin
   ekranında açılır. Açılış biçimi (yönlendirme, iframe, açılır pencere, duyarlı form) iyzico'nun
   sunduğu seçeneklerden biridir.
4. Ebeveyn kartla öder, 3D doğrulama iyzico sayfasında yapılır.
5. iyzico ebeveyni önceden verdiğimiz **callback adresine** yönlendirir ve bir `token` gönderir.
6. Backend bu `token` ile **CF Sorgulama** yapar; ödemenin gerçekten başarılı olduğunu iyzico'dan
   doğrular, **imzayı** kontrol eder, tutarın siparişle aynı olduğunu denetler.
7. Doğrulama başarılıysa sipariş `PAID` olur ve **tek bir veritabanı işleminde** krediler
   cüzdana yazılır (`credit_transactions`: tür `PURCHASE`).
8. Ebeveyn "Ödeme alındı, +N kredi" ekranına döner.

### 4.2 Güvenlik kuralları
- **Krediyi yalnızca sunucu doğrulaması verir.** Tarayıcıdan veya mobilden gelen "ödeme başarılı"
  bilgisine güvenilmez.
- **Çift sayım yok:** Aynı sipariş ikinci kez işlenirse kredi ikinci kez verilmez (siparişin
  durumu ve benzersiz iyzico ödeme kimliği üzerinde kısıt).
- **Webhook yedeği:** Ebeveyn callback'e dönmeden tarayıcıyı kapatırsa kredi kaybolmasın diye iyzico
  **webhook** bildirimi de dinlenir. İmzalı başlık (`X-IYZ-SIGNATURE-V3`) için iyzico'nun hesapta
  özelliği açması gerekir (iyzico entegrasyon ekibine başvuru).
- **Zamanaşımı:** `PENDING` siparişler 30 dakika sonra `EXPIRED` olur; geç gelen webhook yine de
  işlenir (ödeme gerçekten alındıysa kredi verilir).
- **Tutar ve paket sunucuda belirlenir;** istemci fiyat gönderemez.
- API anahtarları yalnızca `backend/.env` dosyasında durur, git'e girmez, loglara yazılmaz.
- Başarısız ödeme kredi vermez; hata mesajı iyzico'dan dönen nedene göre sadeleştirilmiş gösterilir.
- Ödeme uçlarına mevcut hız sınırı (IP başına dakikada) uygulanır; sipariş oluşturma ayrıca hesap başına
  sınırlanır.

### 4.3 Başvuru ve ortam
- iyzico üyeliği ve **başvurusu** gerekir (kimlik/şirket belgeleri). Bireysel (şahıs) başvuru
  seçeneği kaynaklarda anılıyor; ancak bu projede uygulamanın **kendi sitesinde sürekli satış** yapılacağı
  için hangi başvuru türünün uygun olduğu iyzico ile netleştirilmeli (bölüm 11).
- Geliştirme ve test için iyzico **sandbox** kullanılır; canlı anahtarlar yalnızca üretimde.
- Ödeme sonuçları ve hata kodları **sipariş olay günlüğüne** (`payment_events`) yazılır, kart verisi yazılmaz.

### 4.4 iyzico istek nesneleri ve projedeki karşılıkları

iyzico'ya gönderilen **CF Başlatma isteği** birkaç parçadan kurulur. Her parça projedeki bir veriden
beslenir. (Şema: Options → istek ← BasketItem, Buyer, Address → CheckoutFormInitialize → ödeme URL'si.)

| iyzico nesnesi | Ne işe yarar | Projedeki kaynağı | Not |
|---|---|---|---|
| **Options** (iletişim ayarı) | iyzico'ya bağlanma: API anahtarı, gizli anahtar, adres (`https://api.iyzipay.com`; test için sandbox adresi) | `backend/.env` ve yapılandırma | Yalnızca sunucuda durur; kimlik doğrulama başlığı `IYZWSv2` ve imzalı özet ile kurulur |
| **BasketItem** (sepet ürünü) | Satılan kalem | `credit_packages` (satır) | Her kalemde: kimlik, ad, kategori, fiyat, **tür**. Kredi dijital olduğu için tür **VIRTUAL** |
| **Buyer** (müşteri) | Alıcı bilgisi | `parents` (ebeveyn hesabı) + ödeme formunda istenenler | Zorunlu alanlar aşağıda; **projenin bugün toplamadığı alanlar var** |
| **Address** (fatura / teslimat adresi) | Fatura ve teslimat adresi | Ödeme öncesi ebeveynden istenen fatura adresi | Fiziksel teslimat yok; teslimat adresi, fatura adresiyle aynı gönderilir |
| **CreateCheckoutFormInitializeRequest** | Hepsini birleştiren istek: sipariş no, toplam tutar, para birimi, geri dönüş adresi | `payment_orders` (sipariş) | `basketId` = sipariş no; `conversationId` = sipariş eşleştirme kodu |
| **CheckoutFormInitialize** (yanıt) | iyzico'nun döndürdüğü ödeme formu, `token`, ödeme sayfası adresi | `payment_orders` (token ve durum kaydı) | Yanıtta imza da gelir; doğrulanır |

**Alan zorunlulukları** (iyzico CF Başlatma sayfasına göre):

| Nesne | Zorunlu | İsteğe bağlı |
|---|---|---|
| İstek | tutar, ödenen tutar, para birimi (TRY), geri dönüş adresi, alıcı, adresler, sepet | dil, eşleştirme kodu, sepet no, taksit seçenekleri |
| **Buyer** | kimlik, ad, soyad, **kimlik numarası (TC)**, e-posta, **GSM numarası**, kayıt adresi, şehir, ülke | kayıt tarihi, son giriş tarihi, posta kodu, IP |
| **Address** | adres, kişi adı, şehir, ülke | posta kodu |
| **BasketItem** | kimlik, fiyat, ad, kategori, tür | ikinci kategori |

Sayfaya göre: teslimat adresi, yalnızca **tüm ürünler VIRTUAL** ise gönderilmeyebilir; yine de şemada
zorunlu görünür, bu yüzden güvenli yol fatura adresini teslimat adresi olarak da göndermektir.
Sepet kalemlerinin toplamının istek tutarına eşit olması gerektiği sayfada yazmıyor; yine de eşit
tutulur (tek kalem + tek tutar ile sorun çıkmaz).

**Projeyle ilgili açık sorun — kişisel veri:**
Proje bugün ebeveynden yalnızca ad, soyad, e-posta ve parola alıyor. iyzico alıcı için ayrıca
**kimlik numarası, GSM numarası ve adres** istiyor. Bunlar KVKK açısından **ek veri**dir ve projenin
"mümkün olduğunca az veri" ilkesiyle çelişebilir. Karar gerekir (bölüm 11):
- Ödeme öncesi bir **"fatura bilgileri"** adımı eklenip bu alanlar orada mı istensin?
- Kimlik numarası için iyzico'nun kabul ettiği kural (gerçek TC mi, doğrulanmayan değer mi) iyzico ile
  netleştirilmeli; **uydurma değer gönderilmeden önce** iyzico'nun yazılı cevabı alınmalı.
- Toplanan veri yalnızca ödeme ve fatura için kullanılır, aydınlatma metnine yazılır, mümkünse
  **saklanmaz** (her ödemede yeniden istenir) ya da şifreli saklanır.

**Veri tabanı notu:** Verdiğiniz şemada veritabanı **MySQL** görünüyor; bu projede **PostgreSQL**
kullanılıyor (gömülü PostgreSQL 16, Flyway göçleri). Şemadaki `Musteri / Siparis / SiparisUrun` yapısı
bu projede şöyle karşılanır; MySQL'e geçilmez:

| Şemadaki varlık | Bu projede |
|---|---|
| Musteri | `parents` (ebeveyn) |
| Siparis | `payment_orders` |
| SiparisUrun | `payment_order_items` (yeni; bölüm 7.1) |

Sipariş kalemi ayrı tabloda tutulur ki ileride bir siparişte birden fazla ürün (örneğin paket + hediye
kredi) olabilsin ve fiyat **sipariş anında dondurulsun** (paket fiyatı sonradan değişse geçmiş sipariş
bozulmaz).

### 4.5 Uçtan uca veri akışı (özet)
1. Ebeveyn paketi seçer, fatura bilgilerini doldurur.
2. Backend `payment_orders` ve `payment_order_items` kayıtlarını oluşturur (durum `PENDING`).
3. Backend **Options** ile iyzico'ya bağlanır; sipariş verisinden **Buyer**, **Address** ve **BasketItem**
   nesnelerini kurar ve **CF Başlatma** isteğini gönderir.
4. iyzico `token` ve ödeme sayfası adresi döner; `token` siparişe yazılır.
5. Ebeveyn ödeme sayfasında öder; callback ve CF Sorgulama ile sonuç doğrulanır (bölüm 4.1, adım 5–7).
6. Sipariş `PAID` olur; krediler `credit_transactions` ile cüzdana yazılır.

---

## 5. Mobil satış ve mağaza kuralları

Kullanıcı kredi satın alıp bunu uygulamada masal üretmek için harcıyor. Bu, mağaza açısından
**uygulama içinde tüketilen dijital üründür.** Bu yüzden mobilde "iyzico ile ödeme" tek başına
varsayılamaz.

### 5.1 Google Play (Android)
- Google Play'in kendi ödeme sistemi, dijital ürün satan uygulamalar için **zorunludur**; uygulama
  içinde başka ödeme yöntemine yönlendirmek yasaktır (Ödemeler politikası).
- **Türkiye değişikliği:** Google, 20 Kasım 2026 tarihli duyurusunda, Türkiye'de değişikliklerin
  **31 Aralık 2026**'ya kadar yürürlüğe gireceğini yazıyor. Geliştiriciler Google Play ödemesine ek
  olarak **kendi ödeme sistemlerini** kullanabilecek ve kullanıcıları **kendi web sitelerine**
  yönlendirebilecek; asgari güvenlik ve müşteri desteği koşulu var. Google Play Billing'den geçen
  işlemlerde kullanıcıdan **%5 ek faturalandırma ücreti** alınacak. Hangi geliştiricilerin ve hangi
  ürünlerin yararlanacağı, alternatif ödemedeki ücret oranı ve ayrıntılı koşullar yazıda yok; bunlar
  Google'ın destek sayfasından doğrulanmalı.
- Sonuç: Bugün (17 Aralık) **Play Billing kullanmak güvenli yol**; alternatif ödeme/dış bağlantı ancak
  program Türkiye'de açıldıktan ve koşullar okunduktan sonra değerlendirilir. Play Billing ile iyzico
  **birlikte** sunulacaksa kullanıcıya seçim sunulması gerekebilir (program koşuluna göre).

### 5.2 Apple (iOS)
- App Store kuralları uygulama içinde tüketilen kredi/jeton türü "ara para birimlerini" **Uygulama İçi
  Satın Alma (IAP)** ile satmayı ister; benzer bir kredi satan uygulamanın IAP dışı ödeme yüzünden
  reddedildiği örnekler var (Apple geliştirici forumu).
- Dış bağlantı/web satışı serbestliği 2025'te yalnızca **ABD mağazası** için genişledi; Türkiye
  mağazası için geçerli olduğuna dair bir kaynak bulunamadı. **Türkiye için varsayılan: IAP zorunlu.**
- iOS uygulaması şu an planın dışında (iOS için Mac/Xcode gerekir, bölüm 11 ve
  `mobil_uygulama_plani.md` aşama 11). iOS çıkarken IAP eklenmeli.

### 5.3 Önerilen mobil strateji (kademeli)
| Aşama | Android | iOS |
|---|---|---|
| **İlk sürüm** | Giriş yapar, bakiyeyi görür, masal üretir. **Satın alma yok** ve uygulama içinde "web'den al" bağlantısı/metni yok (Google politikasına aykırı olmasın diye) | Uygulama yok |
| **Mobil satış** | **Google Play Billing** ile aynı üç paket (bölüm 3) | Çıkış zamanı gelince **IAP** (StoreKit) |
| **Sonra** | Türkiye'de alternatif ödeme programı açılır ve uygun bulunursa web ödemesine yönlendirme | Türkiye için dış satış izni doğrulanırsa değerlendirilir |

Kullanıcının "hem webde hem mobilde" isteği bu stratejiyle karşılanır: aynı hesap, aynı kredi cüzdanı;
mobilde satın alma **mağaza ödemesiyle**, web'de iyzico ile yapılır. Web'den alınan kredi mobilde,
mobilden alınan kredi web'de kullanılabilir (tek cüzdan).

**Fiyat tutarlılığı:** Mağaza payı ve %5 ek ücret nedeniyle mobil fiyat web'den yüksek olabilir.
Aynı paket iki kanalda farklı fiyatlıysa ürün sayfasında net gösterilir. Karar bölüm 11'de.

### 5.4 Mağazadan gelen satış nasıl doğrulanır
- **Google:** Uygulama satın alma sonrası bir **satın alma belirteci** alır; backend bunu Google Play
  Developer API ile doğrular, ürünü bir kez "tüketildi" olarak işaretler, sonra kredi yazar.
- **Apple:** Backend, App Store Server API ile işlemi doğrular (iOS gelince).
- Aynı doğrulama ilkeleri geçerli: kredi **yalnızca sunucu doğrulamasıyla** verilir, her işlem bir kez
  sayılır, tutar/ürün sunucuda eşlenir.

---

## 6. Kredi defteri (tek doğru kaynak)

Tüm kanallar aynı cüzdana yazar; hareketin **kaynağı** kayıtlıdır.

| `credit_transactions` türü | Ne zaman |
|---|---|
| `WELCOME_BONUS` | Kayıt hediyesi (3 kredi) |
| `PURCHASE` | Ödeme doğrulanınca (kaynak: iyzico / Google / Apple, sipariş kimliği ile) |
| `STORY_SPEND` | Masal oluşturma (mevcut) |
| `REFUND` | Masal başarısız veya yönetici iadesi (mevcut davranış, bölüm 8'e göre güncellenir) |
| `REVERSAL` | Ödeme iadesi/itirazı sonrası kredi geri alma |
| `ADMIN_ADJUSTMENT` | Yöneticinin elle ekleme/çıkarma (gerekçeli ve onaylı) |

İlkeler: Defter **silinmez, yalnızca eklenir**; bakiye defterden türetilebilir olmalı; her satırda kim/ne
neden vardır. İade sonrası bakiye yetmezse bakiye 0'a iner, fark cüzdana **borç** (`story_credit_debt`)
yazılır ve sonraki yüklemelerden kapanır. Defter toplamı her zaman bakiye eksi borca eşittir.

---

## 7. Veri modeli ve API (taslak, kod yok)

### 7.1 Yeni tablolar
| Tablo | Amaç | Ana alanlar |
|---|---|---|
| `credit_packages` | Satılan paketler | kod, ad, kredi miktarı, fiyat (kuruş), para birimi, aktif mi, sıra, mağaza ürün kodları |
| `payment_orders` | Her satın alma girişimi | ebeveyn, paket, tutar, kanal (`IYZICO`/`GOOGLE_PLAY`/`APPLE`), durum (`PENDING`/`PAID`/`FAILED`/`EXPIRED`/`REFUNDED`), sağlayıcı sipariş kimliği (benzersiz), oluşturma/ödeme zamanı |
| `payment_order_items` | Siparişin kalemleri (şemadaki SiparisUrun) | sipariş, paket, kredi miktarı, **sipariş anındaki birim fiyat**, adet |
| `billing_contacts` ✅ | Ödeme ve fatura için telefon ve adres; profilden eklenir, değiştirilir, silinir | ebeveyn, cep telefonu, il, adres (kimlik no **yok**) |
| `payment_events` | Sağlayıcıdan gelen her bildirim (webhook, sorgu yanıtı) | sipariş, olay türü, işlendi mi, özet veri (kart verisi yok) |
| `invoices` (isteğe bağlı) | Fatura/makbuz kaydı | sipariş, numara, tutar, KDV, belge bağlantısı |

Mevcut `credit_wallets` ve `credit_transactions` korunur. `subscription_plans` ve
`parent_subscriptions` **kullanılmaz** (kaldırma kararı bölüm 11).

### 7.2 API uçları (öneri)
**Ebeveyn:**
- Paketleri listele.
- Sipariş oluştur (web: iyzico ödeme sayfası bağlantısı döner).
- Sipariş durumunu sorgula (ödeme sonrası ekran yoklaması için).
- Satın alma geçmişi (sipariş ve kredi hareketleri).
- Mobil mağaza satın alması doğrulama (Google; sonra Apple).
- iyzico callback ve webhook uçları (kimlik doğrulaması imza iledir, oturum ile değil).

**Yönetici:**
- Sipariş listesi, arama ve filtre; sipariş ayrıntısı ve olay günlüğü.
- Manuel iade/ters kayıt (gerekçeli, onaylı).
- Paket yönetimi (fiyat ve aktiflik değişimi, **geçmiş siparişleri etkilemez**).
- Kredi ekleme: gerekçe alanı, onay adımı, çift gönderim koruması (`yeni_gorevler.md` açık maddesi).

---

## 8. İade, itiraz ve başarısız üretim

Para alındığı için kuralların açık olması gerekir. Öneri:

- **Başarısız ödeme:** Kredi verilmez, kullanıcıya nedeni gösterilir.
- **Masal hiç üretilemezse** (metin aşaması başarısız): kredi **otomatik iade edilir** (bu zaten
  mevcut davranışa yakın olmalı).
- **Resim/ses eksikse:** Masal geçerli sayılır, ebeveyn yeniden üretebilir; ek kredi gerekmez
  (mevcut davranış). Para alındığı için bu kural kullanıcıya **açıkça yazılır**.
- **Harcanmamış kredi için ödeme iadesi:** Politika kararı gerekli (bölüm 11). Öneri: kullanılmamış
  paketlerde makul süre içinde iade, **kısmen kullanılmış pakette orantılı iade**, destek talebiyle.
- **Kart sahibinin itirazı (chargeback):** iyzico bildirir; ilgili kredi geri alınır (`REVERSAL`).
  Kredi zaten harcanmışsa bakiye negatife düşer; bu durumda hesap **askıya alınır** ve yöneticiye düşer
  (otomatik negatif bakiye kısıtı mevcut; kısıta takılan işlem için ayrı bir "borç" durumu tasarlanır).
- **Mobil iade:** Mağaza iadesi (Google/Apple) bildirimi gelince aynı `REVERSAL` akışı işler.
- **Destek:** İade ve ödeme sorunları için ebeveyne bir iletişim adresi ve sipariş numarası gösterilir.

---

## 9. Yasal ve mali konular (doğrulanacak)

Bu bölüm hukuki tavsiye değildir; mali müşavir ve avukatla netleştirilecek maddeleri listeler.

- **KDV:** Fiyatlar KDV dahil gösterilir; dijital ürün/hizmetin KDV oranı ve **e-fatura / e-arşiv**
  yükümlülüğü mali müşavirle doğrulanır. Faturalar sipariş kapandığında oluşturulur.
- **Mesafeli satış:** Satın alma öncesi **ön bilgilendirme formu** ve **mesafeli satış sözleşmesi**
  gösterilir ve onaylatılır. Dijital içerikte **cayma hakkı** istisnası ve ebeveynin bu konudaki açık
  onayı için tüketici mevzuatı kontrol edilir.
- **KVKK:** Ödeme verisi yalnızca iyzico'da kalır. Biz yalnızca sipariş, tutar, durum ve işlem
  kimliğini saklarız. Aydınlatma metnine ödeme sağlayıcı ve saklama süresi eklenir.
- **Fatura/vergi bilgisi:** Gerçek kişi/şirket ayrımı ve fatura bilgisi toplama (ad, vergi no) ödeme
  öncesi isteğe bağlı bir adımdır; gerekirse zorunlu olur.
- **Çocuk güvenliği:** Satın alma **yalnızca ebeveyn oturumunda** yapılır; ödeme ekranından önce
  ebeveyn kilidi (basit bilişsel doğrulama) gösterilir. Çocuk profili hiçbir noktada ödeme göremez.
  Mağazalarda "aile/çocuk" kategorisi seçilirse ek kısıtlar (dış bağlantı ve satın alma kuralları)
  ayrıca okunur.
- **Politika sayfaları:** İade politikası, ödeme güvenliği sayfası, mesafeli satış sözleşmesi,
  ön bilgilendirme ve iletişim bilgileri yayınlanır (iyzico ve mağazalar bunları ister).

---

## 10. Aşamalar

Mevcut yol haritasındaki **Adım 13 (Abonelik ve ödeme)** bu plana göre güncellenir; "abonelik" kısmı
kalkar, "kredi paketi" olur.

| # | Aşama | Çıktı ve ölçüt |
|---|---|---|
| **P0** | **Ön koşullar** | Birim maliyet ölçümü; fiyatların onayı; iyzico başvurusu; mali müşavir görüşmesi (KDV, fatura). Ölçüt: fiyatlar onaylı, iyzico sandbox anahtarları elde |
| **P1** ✅ | **Veri ve kredi defteri** | Yeni tablolar (sipariş, sipariş kalemi, olaylar), işlem türleri, çift işlem koruması. Ölçüt: aynı sipariş iki kez işlenince tek kredi |
| **P2** ✅ kod | **Web ödeme (iyzico CF)** — sahte sağlayıcıyla test edildi; **sandbox denemesi anahtar ve kimlik değeri bekliyor** | Options yapılandırması; Buyer, Address ve BasketItem kuran sipariş-iyzico eşleyici (bölüm 4.4); paket sayfası, sipariş, ödeme, callback, sorgulama, webhook. Ölçüt: sandbox'ta başarılı, başarısız, iptal, tarayıcı kapanması senaryoları doğru kredi verir; istek alanları iyzico'nun zorunlu listesiyle birebir |
| **P3** kısmen | **Ebeveyn arayüzü** — paketler, sonuç ekranı ve sipariş geçmişi hazır; **kalan:** ebeveyn kilidi, kredi hareketleri listesi, politika sayfaları ve onay kutuları | Paketler, satın alma, "ödeme alındı" ekranı, satın alma geçmişi, politika sayfaları, ebeveyn kilidi. Ölçüt: telefonda ve masaüstünde sorunsuz |
| **P4** | **Yönetim paneli** | Siparişler, iade/ters kayıt, gerekçeli kredi ekleme, paket yönetimi. Ölçüt: iade bakiyeyi doğru düşürür |
| **P5** | **Fatura ve yasal metinler** | Sözleşme/ön bilgilendirme onayı, e-arşiv entegrasyon kararı. Ölçüt: avukat/mali müşavir onayı |
| **P6** | **Canlıya alma** | Canlı anahtarlar, küçük gerçek ödeme denemesi, izleme ve uyarılar. Ölçüt: gerçek 99 TL (Başlangıç) işlem başarılı, kredi geldi, fatura oluştu |
| **P7** | **Mobil satış (Android)** — mobil paket ekranı hazır ama web ödemesiyle ve varsayılan **kapalı** (`MOBILE_WEB_CHECKOUT`); mağaza için Play Billing eklenecek | Google Play Billing, sunucu doğrulaması, aynı cüzdan. Ölçüt: test hesabıyla satın alma kredi verir; iade krediyi geri alır |
| **P8** | **iOS IAP** | iOS uygulaması çıkarken StoreKit ve App Store Server API |
| **P9** | **Türkiye alternatif ödeme** (isteğe bağlı) | Google'ın Türkiye programı açılınca ve koşullar uygun bulunursa web ödemesine yönlendirme |

Bağımlılıklar: P2, P1'e bağlıdır. P3 ve P4, P2'den sonra paralel gider. P7, P6'dan sonra ve
`mobil_uygulama_plani.md` aşama 4–6 (çocuklar, sihirbaz, okuyucu) bittikten sonra anlamlıdır.

Her aşamada **test:** mevcut test düzeni gerçek PostgreSQL üzerinde çalışır; ödeme için iyzico
sandbox'ı ve sahte sağlayıcı (ağ olmadan) ile test yazılır. Testler gerçek anahtar kullanmaz.

---

## 11. Karar bekleyen ve doğrulanacak maddeler

**Kararlar (sizden):**
1. ~~Paket içerikleri ve fiyatlar~~ → **Karar verildi:** 99 / 255 / 400 TL (bölüm 3). Birim maliyet
   ölçümünde net/kredi değerinin altında kalınıp kalınmadığı yine kontrol edilecek.
2. ~~Krediler süresiz mi, yoksa süreli mi?~~ → **Karar verildi:** 3 / 6 / 12 ay (bölüm 3). Ücretli kredinin süreyle silinmesi hukuki incelemeden geçecek.
3. Mobil fiyat web fiyatıyla **aynı mı** olsun (mağaza payı eriyip net geliri düşürür) yoksa farklı mı?
4. Kayıt hediyesi: 3 kredi aynen kalsın mı? (Kötüye kullanım için bir kişi çok hesap açabilir; e-posta
   doğrulaması ve cihaz/IP sınırı düşünülmeli.)
5. İade politikası: bölüm 8'deki öneri kabul mü?
6. `subscription_plans` ve `parent_subscriptions` tabloları kaldırılsın mı, yoksa ileride abonelik
   ihtimali için kalsın mı?
7. iOS uygulaması düşünülüyor mu, ne zaman? (Apple Developer hesabı ve Mac gerekir.)
8. Satıcı kimliği: şahıs mı, şirket mi? (iyzico başvurusu ve fatura bundan etkilenir.)
9. ✅ **Alıcı verisi (karar, 17 Aralık 2026):** TC kimlik numarası **istenmeyecek**. Telefon ve adres profilde
   saklanır; ebeveyn ekler, değiştirir, siler. Kart bilgisi yalnızca iyzico'nun ödeme sayfasına girilir.
   **Açık kalan:** iyzico belgesinde `buyer.identityNumber` zorunlu. Kimlik numarası toplamadan ne
   gönderileceği için canlıya almadan önce iyzico'dan **yazılı cevap** alınmalı; uydurma değer gönderilmez.
10. **Üstü çizili fiyat ve tasarruf:** Üstü çizili 300/500 TL gösterilsin mi (yasal onaydan sonra)?
    Tasarruf 10 TL/kredi referansıyla mı (45/100 TL), Başlangıç fiyatıyla mı (42/95 TL) hesaplansın?

11. **"%15 İndirim" rozeti:** Üstü çizili fiyat kapalıyken de görünüyor ve aynı 300 TL referansına dayanıyor; üstü
    çizili fiyatla birlikte avukata sorulmalı.

**Doğrulandı (17 Aralık 2026):**
- Google (destek sayfaları 16954621 ve 17161464): Türkiye'de kendi ödeme sistemi ya da web bağlantısı **bugün
  kullanılamaz**; değişiklik 31 Aralık 2026'da başlıyor. Programa kayıt, yanında Play Billing seçeneği sunma ve
  işlemleri 24 saat içinde Google'a bildirme şartı var. Hizmet bedeli kendi ödeme sisteminde de alınır: tek seferlik
  satışlarda yeni kurulum %20, eski kurulum %25; ilk 1 milyon dolar kazançta %10 yazıyor. Türkiye'nin kesin koşulları ve çocuk
  uygulamalarına özel kısıtlar sayfalarda bulunamadı.
- iyzico: imza üretimi ve yanıt imzası sırası belgeden ve resmi Java SDK'sından (2.0.142) doğrulandı.

**Doğrulanacak (dış kaynak):**
- iyzico: gerçek komisyon ve vergi, başvuru türü, webhook imza özelliğinin açılması, ödeme sayfası
  seçeneklerinden hangisi, **alıcı kimlik numarası ve GSM için kabul edilen kural**, dijital üründe
  teslimat adresinin gerçekten atlanıp atlanamayacağı, sandbox adresi ve imza üretimi.
- Google Play: Türkiye alternatif ödeme programının kapsamı, ücret oranları (Play Billing ve alternatif),
  başlangıç tarihi (**31 Aralık 2026'ya kadar** deniyor), uygulamanın aile/çocuk kategorisi için ek
  kısıtlar.
- Apple: Türkiye mağazasında dış ödeme izni olup olmadığı; IAP komisyon oranı.
- Mali müşavir: KDV, e-fatura/e-arşiv, gelir kaydı.
- Avukat: mesafeli satış, cayma hakkı, iade ve KVKK metinleri.

---

## 12. Riskler

| Risk | Etki | Önlem |
|---|---|---|
| Mobilde iyzico ile satış mağaza kurallarına aykırı sayılır | Uygulama reddi veya kaldırılması | Mobilde mağaza ödemesi (bölüm 5); web yönlendirmesi yalnızca izin verilen yerde |
| Kredi doğrulama açığı (sahte "ödendi") | Bedava kredi | Yalnızca sunucu doğrulaması, imza ve tutar kontrolü |
| Aynı ödeme iki kez işlenir | Fazla kredi | Benzersiz sağlayıcı sipariş kimliği ve durum kısıtı |
| Webhook kaçarsa ebeveyn ödemesi karşılıksız kalır | Şikayet | Webhook + callback + yoklama; `PENDING` siparişi periyodik yeniden sorgulama |
| Chargeback | Kredi harcanmış, para geri gitmiş | Askıya alma ve manuel inceleme akışı |
| Üretim maliyeti fiyatın üstüne çıkar | Zarar | P0'da maliyet ölçümü; fiyat gözden geçirme |
| Ücretsiz sağlayıcı kotaları (≈90 resim/gün) ücretli kullanıcıyı bekletir | Memnuniyetsizlik | Ücretli sağlayıcıya geçiş planı; kuyruk ve sağlayıcı sağlığı paneli (`yeni_gorevler.md` Y1) |
| Çocuğun kredi harcaması/satın alma | Güven kaybı | Ebeveyn kilidi, yalnızca ebeveyn oturumu |
| Kur/enflasyon nedeniyle TL fiyat eskir | Marj erimesi | Paketler veritabanında; fiyat değişimi kod gerektirmez |

---

## Kaynaklar
- iyzico, Ödeme Formu (CF) entegrasyonu: https://docs.iyzico.com/odeme-metotlari/odeme-formu/cf-entegrasyonu
- iyzico, CF Sorgulama (callback'te `token`): https://docs.iyzico.com/en/payment-methods/checkoutform/cf-implementation/cf-retrieve
- iyzico, Webhook (imza başlığı): https://docs.iyzico.com/v/en/advanced/webhook
- iyzico komisyon örneği (üçüncü taraf, doğrulanacak): https://www.ticimax.com/blog/iyzico-komisyon-oranlari
- Google Play Ödemeler politikası: https://support.google.com/googleplay/android-developer/answer/10281818
- Google, Türkiye'de Play ödeme seçeneklerini genişletiyor (20 Kasım 2026): https://blog.google/intl/tr-tr/sirket-haberleri/google-play-is-modeli-ile-ilgili-guncellemeler/
- Apple App Review Guidelines (3.1.1): https://developer.apple.com/app-store/review/guidelines/
- Apple ABD mağazası dış bağlantı değişikliği (Mayıs 2025): https://www.macrumors.com/2025/05/01/apple-updates-u-s-app-review-guidelines-epic/
- Apple forumu, kredi satan uygulamanın 3.1.1 reddi örneği: https://developer.apple.com/forums/thread/835487

---

## 13. Claude Code için uygulama promptu (P1 güncellemesi + P2–P4)

Aşağıdaki metin olduğu gibi Claude Code'a verilir. P1 (V23 göçü, sipariş tabloları, kredi defteri)
kodlanmış durumdadır; bu prompt onun üzerine kurar.

````text
Görev: Masal Dünyası projesinde kredi paketi satışının web tarafını kur (odeme_ve_paket_plani.md, P2–P4)
ve paketleri onaylanan fiyatlara güncelle. Mobil (Google Play / Apple) satışı bu görevin DIŞINDA.

ÖNCE OKU:
- odeme_ve_paket_plani.md (özellikle bölüm 3, 4, 4.4, 4.5, 6, 7, 8, 11)
- README.md, platform_mimari_ve_veritabani_rehberi.md, tasarim_sistemi.md, yeni_gorevler.md
- backend/src/main/resources/db/migration/V23__credit_packages_and_orders.sql ve P1'de yazılan
  kredi defteri servisleri (WELCOME_BONUS, PURCHASE, STORY_SPEND, REFUND, REVERSAL, ADMIN_ADJUSTMENT,
  story_credit_debt). Bunları yeniden yazma, kullan.
Kod yazmadan önce kısa bir uygulama planı çıkar ve bana göster; onaydan sonra başla.

1) PAKETLERİ GÜNCELLE (yeni Flyway göçü, V23'e DOKUNMA — zaten çalıştırıldı)
   - Sıradaki sürümle yeni göç yaz (ör. V24__approved_credit_packages.sql).
   - credit_packages tablosuna ekle: list_price_kurus INT NULL (üstü çizili fiyat; NULL ise gösterilmez,
     CHECK list_price_kurus > price_kurus), badge VARCHAR(40) NULL.
   - Eski SMALL / MEDIUM / LARGE satırlarını SİLME (siparişler bağlanmış olabilir): is_active = FALSE yap.
   - Yeni satırlar (hepsi is_active = FALSE başlar; satış açma ayrı bir yönetici işlemi):
       STARTER  | Başlangıç Paketi | 10 kredi | 9900 kuruş  | list NULL  | badge NULL           | sort 1
       ECONOMY  | Ekonomik Paket   | 30 kredi | 25500 kuruş | list 30000 | badge '%15 İndirim'  | sort 2
       ADVANCED | Gelişmiş Paket   | 50 kredi | 40000 kuruş | list 50000 | badge 'En Avantajlı' | sort 3
   - Üstü çizili fiyatın gösterimi bir ayara bağlı olsun (ör. app.payments.show-list-price=false varsayılan).
     Kapalıyken list_price gösterilmez, yerine "Masal başına X TL · Y TL tasarruf" yazar.
   - "Masal başına" = fiyat / kredi; "tasarruf" = (referans birim fiyat × kredi) − fiyat. Referans birim
     fiyat bir ayardır (app.payments.reference-unit-price-kurus, varsayılan 1000 = 10 TL). Değerleri
     ekranda hesapla, metin olarak veritabanına yazma. Tutarlar kuruş tam sayıdır; float kullanma.

2) iyzico YAPILANDIRMASI (Options)
   - Resmi iyzico Java SDK'sını (iyzipay-java) kullan; sürümünü Maven Central'dan doğrula, Java 21 ve
     Spring Boot 4.1 ile derlendiğini kontrol et. Uymuyorsa bana sor, kendi HTTP istemcisini yazma.
   - Ortam değişkenleri: IYZICO_API_KEY, IYZICO_SECRET_KEY, IYZICO_BASE_URL (varsayılan sandbox).
     Anahtarlar yalnızca backend/.env'de; .env.example'a boş anahtar ekle; loglara yazma.
   - Anahtar yoksa ödeme özelliği kapalı olsun ve paket sayfası "Satış yakında" göstersin (uygulama
     açılmaya devam etsin; mevcut sağlayıcılardaki "anahtar yoksa taslak" yaklaşımı gibi).

3) SİPARİŞ → iyzico İSTEĞİ (bölüm 4.4 tablosu)
   - Sipariş oluştururken payment_orders (PENDING) + payment_order_items (fiyat dondurulmuş) yaz.
   - Bir eşleyici sınıf (ör. IyzicoCheckoutRequestMapper) siparişten şunları kurar:
     CreateCheckoutFormInitializeRequest (locale TR, conversationId, price = paidPrice = sipariş tutarı,
     currency TRY, basketId = order_no, paymentGroup PRODUCT, callbackUrl),
     Buyer (ebeveyn + fatura bilgileri), Address (fatura adresi; teslimat adresi aynı gönderilir),
     BasketItem (paket kodu, ad, kategori "Dijital içerik", itemType VIRTUAL, fiyat).
   - Sepet toplamı istek tutarına birebir eşit olmalı; birim testle doğrula.
   - Fiyatı ve paketi SUNUCU belirler; istemciden yalnızca paket kodu gelir.

4) FATURA BİLGİLERİ ADIMI (bölüm 11, madde 9 — kesin karar bende değil)
   - Ödeme öncesi bir "Fatura bilgileri" formu: ad soyad, GSM, adres, şehir, TC kimlik no (iyzico zorunlu).
   - Bu verileri VERİTABANINA KAYDETME; yalnızca o istekte iyzico'ya gönder. Siparişte yalnızca ad soyad
     ve şehir tutulabilir. Loglara yazma.
   - TC kimlik no için ASLA uydurma/sabit değer gönderme. Basit biçim denetimi (11 hane, algoritma) yap.
   - KVKK aydınlatma metnine eklenecek cümle için bir TODO ve kısa taslak bırak; metni yayımlama.

5) ÖDEME AKIŞI (bölüm 4.1–4.2)
   - CF Başlatma → token'ı siparişe yaz → ebeveyni iyzico ödeme sayfasına yönlendir (responsive/redirect).
   - Callback ucu (POST, iyzico token gönderir): CSRF muafiyeti yalnızca bu uçta; token ile CF Sorgulama
     yap, imzayı doğrula, tutar ve conversationId'yi siparişle karşılaştır.
   - Başarılıysa TEK işlemde: sipariş PAID + provider_payment_id + paid_at, kredi defterine PURCHASE
     (order_id ile; P1'deki benzersiz indeks çift yüklemeyi engeller), varsa story_credit_debt'i kapat.
   - Aynı callback/webhook ikinci kez gelirse kredi ikinci kez verilmez; testle kanıtla.
   - Webhook ucu: imza başlığı varsa doğrula; yoksa webhook'u yalnızca "yeniden sorgulama tetikleyicisi"
     olarak kullan (krediyi her zaman CF Sorgulama sonucu verir).
   - 30 dk'dan eski PENDING siparişleri periyodik iş EXPIRED yapar; öncesinde iyzico'da bir kez sorgular.
   - Her adımı payment_events'e yaz (kart verisi yok).
   - Ödeme uçlarına mevcut hız sınırını uygula; hesap başına dakikada sipariş sayısını sınırla.

6) EBEVEYN ARAYÜZÜ (Thymeleaf, tasarim_sistemi.md'ye uy)
   - /app/credits: bakiye + üç paket kartı (görsel düzen: sırayla Başlangıç, Ekonomik, Gelişmiş; rozet;
     satış fiyatı büyük; "10 Kredi · 10 Masal"; masal başına ve tasarruf satırı). Telefonda tek sütun,
     yatay taşma yok, dokunma hedefi ≥ 48 px.
   - Satın al → ebeveyn kilidi (basit bilişsel soru) → fatura bilgileri → ön bilgilendirme ve mesafeli
     satış onay kutuları (metinler TODO yer tutucu) → iyzico.
   - Dönüş ekranı: "Ödeme alındı, +N kredi" / "Ödeme tamamlanmadı" / "Ödeme kontrol ediliyor" (yoklama).
   - /app/credits/history: siparişler ve kredi hareketleri.
   - Üst menüdeki kredi göstergesi bu sayfaya bağlansın.
   - REST karşılıkları /api/v1 altında (paketler, sipariş oluştur, sipariş durumu, geçmiş) — mobil sonra
     kullanacak; ödeme başlatma ucu şimdilik yalnızca web'de çağrılır.

7) YÖNETİM PANELİ (P4)
   - Siparişler listesi (filtre: durum, tarih, e-posta), ayrıntı + olay günlüğü.
   - Paket yönetimi: fiyat, üstü çizili fiyat, rozet, aktif/pasif. Fiyat değişikliği geçmiş siparişi
     değiştirmez.
   - İade (REVERSAL) ve elle kredi ekleme: gerekçe zorunlu, onay adımı, çift gönderim koruması
     (yeni_gorevler.md'deki açık madde).

8) TESTLER
   - Mevcut test düzeni (gerçek PostgreSQL, Docker yok). iyzico'yu ağ olmadan taklit eden bir sahte
     istemci yaz; gerçek anahtar kullanma.
   - Senaryolar: başarılı ödeme; başarısız ödeme; tutar uyuşmazlığı; aynı callback iki kez; webhook
     callback'ten önce gelir; tarayıcı kapanır, iş EXPIRED'dan önce sorgular ve kredi verir; pasif paket
     satın alınamaz; istemci fiyat gönderse de yok sayılır; iade sonrası borç; tasarruf/birim fiyat hesabı.

9) KAPSAM DIŞI / YAPMA
   - Google Play Billing, Apple IAP, abonelik, mobil uygulama ekranları.
   - subscription_plans / parent_subscriptions tablolarını silme (karar bekliyor).
   - Paketleri aktif etme, canlı anahtar ekleme, gerçek ödeme deneme.
   - Yasal metinleri gerçekmiş gibi yazma; yer tutucu ve TODO bırak.

BİTİNCE:
- odeme_ve_paket_plani.md'de P2, P3, P4'ü işaretle; yapılmayan/açık kalan maddeleri bölüm 11'e yaz.
- README.md'ye iyzico ortam değişkenlerini ve sandbox ile test adımlarını ekle.
- Tüm testleri çalıştır ve sonucu raporla; sandbox ile elle deneme adımlarını bana listele.
````
