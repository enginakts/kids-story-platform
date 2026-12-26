# Masal Dünyası AI

3-7 yaş çocuklar için yapay zekâ ile kişiselleştirilmiş, resimli ve sesli masallar üreten, ebeveyn denetimli Türkçe platform.

Proje tek bir Spring Boot uygulamasıdır. Web arayüzü Thymeleaf ile sunucuda üretilir, mobil uygulama aynı iş mantığını REST API üzerinden kullanır.

## Mimari kararlar

| Konu | Karar | Uygulaması |
| :--- | :--- | :--- |
| Arka uç | Spring Boot 4.1, Java 21 | Tek uygulama, özelliğe göre paketler |
| Web | Thymeleaf | `/`, `/app/**`, `/admin/**`; oturum ve CSRF korumalı |
| Mobil | REST API | `/api/v1/**`; JWT, oturumsuz. Mobil istemci `mobile/` klasöründe (React Native) |
| Veritabanı | PostgreSQL 16 | Şema yalnızca Flyway ile yönetilir |
| Masal metni | Groq (`openai/gpt-oss-120b`); yedek: Trendyol LLM (`Trendyol-LLM-8B-T1`), Featherless AI | `AiRouter`, `ai_providers_config` (`LLM`) öncelik sırasıyla sağlayıcı dener |
| Sahnelere bölme | Google Gemini Flash (`gemini-3.6-flash`) | Aynı yönlendirici, `SCENE` rolü; JSON şemalı çıktı |
| Seslendirme (TTS) | Google Gemini TTS (`gemini-3.8-flash-lite-tts`, ücretsiz kota); yedekler: Murf AI (`en-US-natalie`, Türkçe konuşur), Azure AI Speech (`tr-TR-EmelNeural`, ücretsiz F0) | `TtsClient`, `GeminiTtsClient`, `MurfTtsClient`, `AzureSpeechTtsClient`; `ai_providers_config` (`TTS`) |
| Sahne resimleri | Cloudflare Workers AI, FLUX.2 [klein] 4B (günde yaklaşık 90 ücretsiz resim) | `ImageClient`, `CloudflareImageClient`; `ai_providers_config` (`IMAGE`); karakter referans portreleri |
| Üretim kuyruğu | Veritabanı kuyruğu | `generation_jobs`; ücretsiz katmanda Redis gerektirmez |
| Giriş | E-posta ve parola | Ebeveyn ve yönetici ayrı tablo, ayrı giriş |
| Dağıtım | Önce yerel, sonra bulut | `dev` ve `prod` profilleri |

## Proje yapısı

```text
kids-story-platform/
├── backend/                                   # Spring Boot (Java 21)
│   ├── src/main/java/com/kidstory/backend/
│   │   ├── config/                            # Güvenlik zincirleri, ilk yönetici kurulumu
│   │   ├── controller/                        # REST API (AuthController vb.) ve Thymeleaf sayfa controller'ları
│   │   ├── dto/                               # Request/Response sınıfları
│   │   ├── entity/                            # tabloların JPA entity modelleri
│   │   ├── exception/                         # Hata sınıfları ve API hata yönetimi
│   │   ├── repository/                        # Spring Data JPA repository arayüzleri
│   │   ├── security/                          # JWT üretimi/doğrulaması, kullanıcı yükleme
│   │   └── service/                           # İş mantığı (AuthService vb.)
│   │       └── ai/                            # Değiştirilebilir LLM, görsel ve TTS katmanı
│   ├── src/main/resources/
│   │   ├── db/migration/                      # Flyway şeması (sıra numaralı; uygulama açılırken işlenir)
│   │   ├── templates/                         # Thymeleaf sayfaları
│   │   ├── static/css/                        # Arayüz stilleri
│   │   └── application*.properties            # dev / prod profilleri
│   └── pom.xml
├── mobile/                                    # React Native uygulaması
├── deploy/                                    # Sunucu kurulumu: Caddy, yedekleme, ayar şablonu
├── docker-compose.yml                         # İsteğe bağlı yerel PostgreSQL
├── docker-compose.prod.yml                    # Tek sunuculu yayın kurulumu
├── .github/workflows/tests.yml                # Her gönderimde testler (yalnızca uyarır)
├── platform_mimari_ve_veritabani_rehberi.md   # Tablo ve ilişki rehberi
├── kullanilan_modeller_rehberi.md             # Yapay zekâ sağlayıcı adayları
└── adim_adim_gelistirme_plani.md              # Yol haritası
```

`exception/` ve `service/ai/` eski yapıya eklenen iki yeni klasördür. Arayüz kuralları [tasarim_sistemi.md](./tasarim_sistemi.md) dosyasındadır. Web arayüzü Thymeleaf ile sunucuda üretildiği için ayrı bir React `frontend/` uygulaması yoktur; sayfalar `backend/src/main/resources/templates` altındadır.

Şema `backend/src/main/resources/db/migration` altındadır ve 41 tablodan oluşur. Tablo açıklamaları için [platform_mimari_ve_veritabani_rehberi.md](./platform_mimari_ve_veritabani_rehberi.md) dosyasına bakın.

## Çalıştırma

Gereksinim: Java 21. Docker zorunlu değildir.

### Docker olmadan (gömülü PostgreSQL)

```bash
cd backend
./mvnw spring-boot:test-run -Dspring-boot.run.main-class=com.kidstory.backend.LocalDevApplication
```

Veriler `backend/.devdb` klasöründe kalıcıdır. Sıfırlamak için uygulamayı kapatıp bu klasörü silin.

### Ses servisi (masal seslendirme)

Masalların sesi bulut servisleriyle üretilir; ayrı bir servis kurmak gerekmez. Sıra `ai_providers_config` (`TTS`) tablosundadır ve yönetim panelinden değiştirilebilir:

1. **Gemini TTS:** `GEMINI_API_KEY` yeterlidir (sahnelere bölmeyle aynı anahtar). Ses adı `GEMINI_TTS_VOICE` ile seçilir (varsayılan `Kore`). Ücretsiz kota dolunca (HTTP 429) sıradaki sağlayıcıya geçilir.
2. **Murf AI (yedek):** `MURF_API_KEY` (murf.ai > API > API Keys). Murf'te yerli Türkçe ses yoktur; çok dilli sesler `tr-TR` ile Türkçe konuşur. Ses kimliği tablodaki model adıdır (varsayılan `en-US-natalie`), tarz `MURF_STYLE` (varsayılan `Narration`). Murf kelime zamanlamalarını da döndürür; sahneye kaydedilir.
3. **Azure AI Speech (son yedek):** `AZURE_SPEECH_KEY` ve `AZURE_SPEECH_REGION` (portal.azure.com > Speech kaynağı > Keys and Endpoint; ücretsiz F0 katmanı ayda 0,5 milyon karakter). Türkçe ses, tablodaki model adıdır (`tr-TR-EmelNeural` veya `tr-TR-AhmetNeural`).

İki anahtar da yoksa geliştirmede sessiz taslak ses kullanılır. Ses hazırlanamazsa masal yine okunur, sesler birkaç kez yeniden denenir ve masal sayfasında "Sesi yeniden hazırla" düğmesi çıkar. Ses dosyaları `backend/media` klasörüne yazılır (git'e girmez).

### Sahne resimleri (Cloudflare)

Gerçek resimler için `backend/.env` dosyasına `CLOUDFLARE_ACCOUNT_ID` ve `CLOUDFLARE_API_TOKEN` ekleyin (Cloudflare panelinde AI > Workers AI > "REST API kullan"; ücretsiz hesap yeterli). Anahtar yoksa geliştirmede düz renkli taslak resimler çizilir. Eski masallar için masal sayfasındaki "Resimleri çiz" düğmesi kullanılır.

### Google ile giriş

Web'de ve Android uygulamasında giriş ve kayıt ekranlarında çıkar; `GOOGLE_CLIENT_ID` ve `GOOGLE_CLIENT_SECRET` tanımlı değilse düğmeye basana girişin henüz açılmadığı söylenir.

1. [Google Cloud Console](https://console.cloud.google.com/) > **Google Auth Platform**: uygulama adı ve destek e-postasıyla kurun, kitle **Harici**. Yayımlanana kadar yalnızca **Test kullanıcıları** listesindeki adresler girebilir.
2. **İstemciler > İstemci oluştur > Web uygulaması**. Yetkili yönlendirme URI'si: `http://localhost:8080/auth/google/callback` (canlıda `https://ALAN-ADI/auth/google/callback`). Uygulama da aynı istemciyi kullanır, ayrıca Android istemcisi gerekmez.
3. İki değeri `backend/.env` dosyasına yazıp sunucuyu yeniden başlatın.

İlk gelişte ebeveyn onayı alınmadan hesap açılmaz. Aynı e-postayla hesap varsa ona bağlanır; o hesabın e-postası hiç doğrulanmamışsa eski parolası kapatılır (adresi başkası yazmış olabilir). Google ile açılan hesapta parola yoktur: profilden belirlenebilir, hesap silme parola yerine son 10 dakikada yapılmış Google girişi ister. Uygulamada giriş telefonun tarayıcısında yapılır ve `masaldunyasi://giris` ile geri dönülür.

### Kredi satışı (iyzico)

Paketler web'de `/app/credits` sayfasındadır; ödeme iyzico'nun sayfasında yapılır, kart bilgisi bize hiç gelmez. Satın alma şu üç koşul sağlanana kadar kapalıdır ve sayfada "Satış yakında" yazar:

1. `backend/.env` içinde `IYZICO_API_KEY` ve `IYZICO_SECRET_KEY` (deneme: sandbox-merchant.iyzipay.com).
2. `IYZICO_IDENTITY_NUMBER`: iyzico alıcı kimlik numarasını zorunlu tutar, biz ebeveynden istemeyiz. Buraya yalnızca iyzico'nun yazılı bildirdiği değer yazılır.
3. En az bir paketin açık olması (o zamana kadar üç paket web'de ve mobilde fiyatlarıyla, "Yakında" düğmesiyle görünür): `UPDATE credit_packages SET is_active = TRUE WHERE code IN ('STARTER','ECONOMY','ADVANCED');`

Varsayılan adres deneme ortamıdır; canlı için `IYZICO_BASE_URL=https://api.iyzipay.com`. Bildirim (webhook) adresi iyzico paneline `APP_BASE_URL/payments/iyzico/webhook` olarak yazılır; bildirim gelmezse bekleyen siparişler dakikada bir sorgulanır, ödenmeyenler 30 dakika sonra kapanır. Üstü çizili fiyat `PAYMENTS_SHOW_LIST_PRICE=true` ile açılır (yasal onaydan sonra).

Elle deneme (sandbox): başarılı kart `5528790000000008`, yetersiz bakiye `4111111111111129`, son kullanma ileri bir tarih, CVV herhangi; 3D parolası `283126`. Sırayla başarılı ödeme, reddedilen kart, sayfayı kapatma ve ödedikten sonra tarayıcıyı kapatma denenir.

Mobil uygulamada satın alma `MOBILE_WEB_CHECKOUT` ile açılır (geliştirmede açık, üretimde kapalı). **Google Play'e yüklenen uygulamada kapalı kalmalıdır:** Play, dijital ürünlerde kendi ödeme sistemini şart koşar; Türkiye'de kendi ödeme sistemini kullanma izni 31 Aralık 2026'ya kadar açılacak programa kayıt ister.

### Docker ile

```bash
docker compose up -d
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

### Adresler

| Adres | Açıklama |
| :--- | :--- |
| `http://localhost:8080/` | Ana sayfa |
| `http://localhost:8080/register` | Ebeveyn kaydı |
| `http://localhost:8080/admin/login` | Yönetici girişi (`backend/.env` içindeki `ADMIN_USERNAME` / `ADMIN_PASSWORD`) |
| `http://localhost:8080/admin` | Yönetim paneli: genel bakış, masallar ve içerik onayı, ebeveynler (kredi ekleme, askıya alma), karakter ve mekân kütüphanesi (yalnızca yöneticiler ekler; ebeveynler masal oluştururken seçer). Süper yönetici ayrıca yapay zekâ sağlayıcılarını ve yönetici hesaplarını yönetir. Her değişiklik `admin_audit_logs` tablosuna yazılır |

Depoda hazır hesap ya da parola yoktur. `backend/.env` içinde `JWT_SECRET` zorunludur; etkin süper yönetici yoksa `ADMIN_USERNAME`, `ADMIN_EMAIL` ve `ADMIN_PASSWORD` ile oluşturulur (şablon: `backend/.env.example`). Profil (`dev` ya da `prod`) açıkça seçilmezse uygulama başlamaz.

### Testler

```bash
cd backend
./mvnw test
```

Testler Docker olmadan gerçek PostgreSQL üzerinde çalışır. Mobil denetimler: `cd mobile`, ardından `npx tsc --noEmit`, `npm run lint`, `npm test`.

Aynı denetimler GitHub'da her gönderimde çalışır; hata gönderimi engellemez, yalnızca kırmızı görünür.

## Üretim ortamı

`SPRING_PROFILES_ACTIVE=prod` ile çalıştırılır. Şu değişkenler zorunludur; eksikse uygulama başlamaz:

* Veritabanı: `DB_HOST`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`
* Güvenlik: `JWT_SECRET` (en az 32 bayt)
* Bağlantılar: `APP_BASE_URL` (örn. `https://masaldunyasi.com`)
* E-posta (herhangi bir SMTP sağlayıcısı): `MAIL_HOST`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`; isteğe bağlı `MAIL_PORT` (587)

Geliştirmede e-posta gönderilmez; doğrulama ve sıfırlama bağlantıları konsol log'una yazılır.

Masal üretimi iki aşamalıdır: metni **Groq** (`openai/gpt-oss-120b`) yazar, **Gemini Flash** sahnelere böler; Featherless (Trendyol LLM) anahtarı verilirse yedektir. Üretimde `GROQ_API_KEY` ve `GEMINI_API_KEY` zorunludur. Geliştirmede anahtarı olmayan aşama için sabit bir taslak kullanılır. Yerelde gerçek sağlayıcılarla denemek için `backend/.env.example` dosyasını `backend/.env` adıyla kopyalayıp anahtarları yazın (`GROQ_API_KEY=...` biçiminde). `.env` git'e girmez ve uygulama `backend` klasöründen çalıştırıldığında kendiliğinden okunur. Aynı adlı ortam değişkenleri `.env`'deki değerleri ezer.

Sahne resimleri için `CLOUDFLARE_ACCOUNT_ID` ve `CLOUDFLARE_API_TOKEN` zorunludur (Cloudflare panelinde AI > Workers AI > REST API; token yalnızca Workers AI iznine sahip olmalıdır). Seslendirme `GEMINI_API_KEY` ile çalışır; `MEDIA_DIR` (ses dosyalarının kalıcı klasörü) zorunludur. Yedekler için isteğe bağlı `MURF_API_KEY`, `AZURE_SPEECH_KEY` ve `AZURE_SPEECH_REGION` verilir.

İlk yönetici için `ADMIN_USERNAME`, `ADMIN_EMAIL` ve `ADMIN_PASSWORD` verilir. Taslak yapay zekâ adaptörleri `prod` profilinde yüklenmez.

### Sunucuya kurulum (Docker)

Tek sunucuda HTTPS (Caddy), uygulama, PostgreSQL ve günlük yedek birlikte çalışır. Alan adının DNS kaydı sunucuyu göstermeli, 80 ve 443 kapıları açık olmalıdır.

```bash
cp deploy/.env.example deploy/.env   # doldurun
docker compose --env-file deploy/.env -f docker-compose.prod.yml up -d --build
docker compose --env-file deploy/.env -f docker-compose.prod.yml ps
```

`https://ALAN_ADI/health` uygulama ve veritabanı çalışıyorsa 200 döner. Kendi ters vekilinizi kullanırsanız `TRUSTED_PROXIES` onun IP adresine uymalıdır; yoksa bütün ziyaretçiler tek IP sayılır ve istek sınırına birlikte takılır.

**Yedek:** Her gün `backups/` klasörüne veritabanı (`db-*.dump`) ve medya (`media-*.tar.gz`) yazılır, 14 günden eskiler silinir. Bu klasörü ayrıca başka bir makineye kopyalayın; sunucu kaybolursa aynı diskteki yedek de kaybolur. Elle yedek: `docker compose --env-file deploy/.env -f docker-compose.prod.yml exec backup sh /backup.sh`.

**Yedekten dönme** (mevcut verinin üzerine yazar; `TARIH` dosya adındaki damgadır):

```bash
C="docker compose --env-file deploy/.env -f docker-compose.prod.yml"
$C stop app
$C exec backup sh -c 'PGPASSWORD=$POSTGRES_PASSWORD pg_restore -h postgres -U $POSTGRES_USER -d $POSTGRES_DB --clean --if-exists --no-owner --single-transaction /backups/db-TARIH.dump'
$C run --rm --no-deps -u root -v ./backups:/backups:ro --entrypoint sh app -c 'tar -C /media -xzf /backups/media-TARIH.tar.gz'
$C start app
```

## REST API

| Yöntem | Yol | Açıklama |
| :--- | :--- | :--- |
| POST | `/api/v1/auth/register` | Ebeveyn kaydı; erişim ve yenileme token'ı döner |
| GET | `/api/v1/payments/packages` | Kredi paketleri; `available: false` ise uygulamada satın alma kapalıdır |
| POST | `/api/v1/payments/orders` | Sipariş açar (`packageCode`), ödeme sayfasının adresini döner |
| GET | `/api/v1/payments/orders` · `/orders/{no}` | Satın alma geçmişi ve sipariş durumu |
| POST | `/api/v1/auth/login` | Giriş; erişim ve yenileme token'ı döner |
| POST | `/api/v1/auth/refresh` | Yenileme token'ını yenisiyle değiştirir |
| POST | `/api/v1/auth/logout` | Yenileme token'ını iptal eder |
| POST | `/api/v1/auth/verify-email` | E-posta doğrulama |
| POST | `/api/v1/auth/password/forgot` | Parola sıfırlama bağlantısı ister |
| POST | `/api/v1/auth/password/reset` | Yeni parolayı kaydeder |
| POST | `/api/v1/account/verify-email/resend` | Doğrulama bağlantısını yeniden gönderir |
| GET | `/api/v1/account` | Hesap bilgisi, çocuk ve masal sayısı, kalan krediler |
| PUT | `/api/v1/account/name` | Ad ve soyadı günceller |
| POST | `/api/v1/account/password` | Parolayı değiştirir (204); bütün cihazlarda oturum kapanır |
| GET | `/api/v1/account/export` | Hesap verilerini JSON olarak verir (KVKK) |
| POST | `/api/v1/account/delete` | Hesabı kalıcı olarak siler (`confirmWord`: `SİL`, `password`) |
| GET, POST | `/api/v1/children` | Çocukları listeler, ekler |
| PUT, DELETE | `/api/v1/children/{id}` | Çocuğu günceller, kalıcı olarak siler (kayıtlı masallar kalır). Plan sınırında ekleme 409 ve `code: PLAN_LIMIT` döner |
| GET, POST | `/api/v1/characters` | Ebeveynin karakterleri ve hazır karakterler; yeni karakter |
| PUT, DELETE | `/api/v1/characters/{id}` | Karakteri günceller, pasife alır |
| GET | `/api/v1/characters/options` | Tür, renk, kıyafet ve aksesuar seçenekleri |
| GET | `/api/v1/locations` | Sistem mekân şablonları |
| POST | `/api/v1/stories` | Masal ister (1 kredi); 202 döner, masal arka planda hazırlanır. Aynı `requestId` ile yinelenen istek ikinci kredi harcamaz. Kredi yoksa 409 ve `code: NO_CREDITS` |
| GET | `/api/v1/stories` | Kaydedilmiş masallar, 20'şer (`page`, `childId`, `favorites`) |
| GET | `/api/v1/stories/counts` | Kayıtlı ve favori masal sayısı |
| DELETE | `/api/v1/stories/{id}` | Masalı kalıcı olarak siler; kredi iade edilmez |
| POST, DELETE | `/api/v1/stories/{id}/share` | Keşfet'te paylaşma isteği (`showRealName`, varsayılan `false`: ad gizli); paylaşımı kaldırma |
| GET | `/api/v1/reels` | Keşfet akışı; yalnızca kredi paketi almış hesaplara açık, diğerlerine 409 `PLAN_REQUIRED` |
| GET | `/api/v1/stories/latest` | Kaydedilmemiş en yeni masal (isteğe bağlı `childId`); yoksa 204 |
| POST | `/api/v1/stories/{id}/save` | Masalı kaydeder (isteğe bağlı `title`); kaydedilmeyen masal 24 saat sonra silinir |
| POST | `/api/v1/stories/{id}/discard` | Kaydedilmemiş masalı siler |
| PUT | `/api/v1/stories/{id}/title` | Başlığı değiştirir; masal paylaşılıyorken 409 |
| GET | `/api/v1/stories/{id}` | Masalın sahneleri, resim ve ses durumu (`images.status`, `audio.status`: `NONE`, `PREPARING`, `READY`, `PARTIAL`, `FAILED`) |
| GET | `/api/v1/stories/{id}/scenes/{n}/audio` | Sahne sesi (MP3, Range destekli); yalnızca masalın sahibi |
| POST | `/api/v1/stories/{id}/audio` | Hazırlanamamış sahne seslerini yeniden ister; 202 döner |
| GET | `/api/v1/stories/{id}/scenes/{n}/image` | Sahne resmi; 1. sahnenin resmi kapaktır (`coverReady`) |
| POST | `/api/v1/stories/{id}/images` | Hazırlanamamış sahne resimlerini yeniden ister; 202 döner |
| GET | `/api/v1/stories/options` | Tema, anlatım biçimi ve uzunluk seçenekleri |

Ebeveyn kimliği her zaman token'dan okunur, istekten alınmaz. Erişim token'ı 15 dakika, yenileme token'ı 30 gün geçerlidir.

Giriş güvenliği: aynı hesaba 5 hatalı denemede hesap 15 dakika kilitlenir. Giriş, kayıt ve parola uçlarına IP başına dakikada 20 istek sınırı uygulanır. Bu sayaçlar bellektedir; birden fazla sunucuya geçildiğinde paylaşımlı depoya taşınmalıdır.

## Yol haritası

Durum ve sıradaki adımlar için [adim_adim_gelistirme_plani.md](./adim_adim_gelistirme_plani.md) dosyasına bakın.
