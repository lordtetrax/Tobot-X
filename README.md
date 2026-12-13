# X 0.4

Telefonda yaşayan dijital **Tobot**: siyah zeminde beyaz çizgiyle kask, altında klavye ve mikrofon.
Yalnızca sana özel; yayınlanmayacak. Ana beyin Gemini (ücretsiz anahtar), isteğe bağlı yedek Groq.
Samsung Galaxy A06 / Android 16 için yazıldı. Paket adı `com.tobot.x`; Titan'dan ayrı kurulur, hafızaları karışmaz.

> **Dürüst durum:** Bu kod gerçek Android SDK ile **derlenmedi** ve telefonda **denenmedi**
> (kodu yazdığım ortamda SDK yok). Yapılan denetimler: tüm Kotlin kaynağı, elle yazdığım taklit Android
> sınıflarına karşı Kotlin derleyicisiyle tür denetiminden geçti (0 hata; taklitler gerçek SDK değildir,
> gerçek SDK'daki bir farkı kaçırabilir). Saf mantık katmanı (hafıza ve gizli bilgi süzgeci, kota ve model
> seçimi, kişilik oturması, özetler, hatırlatıcı zamanları, takvim ve özet, hava, uygulama eşleştirme,
> çekirdek dosyası ve .zip) 442 testten, Gemini bağlantı katmanı yerel bir sahte sunucuya karşı 74 testten,
> araçlar (hatırlatıcı, takvim onayı, izin isteme, web) sahte bir telefona karşı 73 testten geçti.
> Ekranlar, gerçek Gemini bağlantısı, model adları, asistan kaydı ve alarmlar telefonda denenmedi.
> İlk derlemede hata çıkabilir: Actions'taki kırmızı adımın ilk `error:` satırlarını gönder, düzeltiriz.

## Bu sürümde (0.1 → 0.4)

**0.1 Çekirdek ve arayüz**
- İlk açılışta tanışma sorusu yok: yalnızca **Zihin Çekirdeği** küresi ve serbest bir **renk çarkı**.
  Seçtiğin renk camın içinde parlar; sonradan **Ayarlar > Zihin Çekirdeği > Rengi değiştir** ile değişir.
- Ana ekran: kask çizimi (rengi hiç değişmez). Sol üst ☰ **sohbetler**, sağ üst ⚙ **ayarlar**, sol alt ⌨ **yazılı
  iletişim**, sağ alt 🎤 **sesli iletişim** (şimdilik pasif, 0.5'te). X konuşurken kaskta hafif animasyon olur.
- Kendini X'e sen tanıtırsın; adını, hitabını, ton ve cevap uzunluğunu konuşarak öğrenir.
- Sohbetin adı o günün tarihidir; gün 00:00'da yenilenir. Eski günleri ☰ içinden açıp devam edebilirsin.
- **Zihin Çekirdeği** (hafıza + kişilik + renk) tek dosyadır; **.zip olarak indirilir ve geri yüklenir**.
  API anahtarı ve ham sohbetler zip'e girmez.

**0.2 Araçlar** (X kendisi çağırır; sen doğal konuşursun)
- Hatırlatıcı ve alarm: "yarın 7'de uyandır", "20 dakika sonra çamaşırı hatırlat", tekrarlı olabilir; listele ve iptal et.
  Bunlar X'in kendi alarmlarıdır, telefonun saat uygulamasına dokunmaz.
- Takvim: "bugün neler var?" ve "salı 14:30 diş randevusu ekle". Ekleme için X önce özet gösterip **onay ister**.
- Hava durumu (Open-Meteo), web araması ve sayfa özeti (Gemini'nin Google Arama ve URL bağlamı araçları), uygulama açma,
  müzik ve video açma (müzik uygulamanda, yoksa YouTube Music'te; video YouTube'da).
- **Web araması ücretsiz Gemini anahtarında çalışmayabilir.** Google'ın güncel fiyat sayfasına göre Google Arama dayanağı
  ücretsiz katmanda yok (ücretli hesapta var). X bunu anlayınca aramayı birkaç saatliğine kapatır ve sana söyler; sohbet ve
  öbür araçlar etkilenmez. Sayfa özeti ücretsiz anahtarda çalışabilir.
- İzinler (bildirim, takvim) ilk gerektiğinde sohbette bir düğmeyle istenir; verince istek kendiliğinden yinelenir.

**0.3 Telefon entegrasyonu**
- **Varsayılan dijital asistan** olabilir: asistan hareketi X'in yazılı sohbetini klavye açık başlatır.
- **Paylaş > X** ile başka uygulamadan metin ya da bağlantı gönder; X sohbette sorar ne yapmasını istediğini.
- **Hızlı ayarlar kutucuğu** ve ana ekran simgesine basılı tutunca **"X'e yaz"** kısayolu.
- **Günlük özet** bildirimi (varsayılan kapalı): seçtiğin saatte bugünün takvimi, hatırlatıcıları ve hava durumu.
  Yapay zekâ isteği harcamaz.

**0.4 Kişilik olgunlaşması**
- X bir şeyi birkaç ayrı günde görürse ya da sen açıkça söylersen özellik **oturur**; oturmayanlar 30 günde silinir.
  Günlük bir **öğrenme turu** hafıza ve kişilik çıkarır, eski günleri uzun dönem özetine çevirir
  (günde birkaç ücretsiz istek harcar). Hepsini **Zihin Çekirdeği** ekranında görür, silebilirsin.
  Sağlık, din, siyaset gibi hassas konular kişilik ve hafızaya yazılmaz.

## Kurulum (telefondan)

### 1. Yeni depo ve Codespace
1. GitHub'da **+ > New repository**: ad `x`, **Private**, **Add a README file** işaretli > **Create**.
   (README işaretli olmazsa depo boş kalır ve Codespace açılmaz.) Titan'ın deposunu kullanma: yeni depo aç.
2. Depoda **Code > Codespaces > Create codespace on main**.

### 2. Dosyaları koy
1. `x-0.4.zip` dosyasını Codespaces'in sol dosya listesine yükle. Olmazsa depo sayfasında
   **Add file > Upload files** ile yükle, Codespaces terminalinde `git pull` çalıştır.
2. Terminalde:
   ```
   unzip -o x-0.4.zip
   rm x-0.4.zip
   ```

### 3. İmza anahtarı (bir kez)
```
bash scripts/imza-olustur.sh
```
Anahtar `~/x-imza` klasöründe oluşur; depoya girmez. GitHub'da depoda
**Settings > Secrets and variables > Actions > New repository secret** ile iki secret ekle
(adları aynen böyle):

| Secret | Değer |
|---|---|
| `KEYSTORE_BASE64` | `~/x-imza/KEYSTORE_BASE64.txt` dosyasının içeriği |
| `KEYSTORE_PASSWORD` | `~/x-imza/KEYSTORE_PASSWORD.txt` dosyasının içeriği |

İçeriği görmek için: `code ~/x-imza/KEYSTORE_BASE64.txt` (editörde açılır, hepsini seç ve kopyala).
Ya da `cat ~/x-imza/KEYSTORE_PASSWORD.txt`.

**Yedek al:** iki dosyanın içeriğini ve `x.p12`'yi kendi güvenli yerine (şifre yöneticin ya da
yalnızca senin erişebildiğin bir not) kaydet, kimseye gönderme. Codespace silinirse anahtar da gider;
anahtarsız yeni APK eskisinin üstüne kurulmaz, uygulama silinince de X'in hafızası gider
(önce **Zihin Çekirdeği > .zip indir** ile yedek al).

### 4. Gönder ve derle
```
git add -A
git status
git commit -m "X 0.4"
git push
```
`git status` listesinde `.p12`, `KEYSTORE_` dosyası ya da `.zip` **olmamalı**.
Depoda **Actions** sekmesini aç: **X APK** çalışır. İlk derleme birkaç dakika sürer.
Yeşil tik olunca çalışmanın altından **x-apk**'yı indir.
Secret'ları push'tan sonra eklediysen: **Actions > X APK > Run workflow**.

### 5. Telefona kur
İnen zip'i **Dosyalarım** ile aç, `app-release.apk`'ya dokun. Play Protect uyarırsa **Taramadan yükle**.
Samsung "Otomatik Engelleyici" kurulumu engellerse **Ayarlar > Güvenlik ve gizlilik** altından
geçici kapatıp kurulumdan sonra yeniden aç.

## İlk açılış

1. Küre ve renk çarkı gelir. Bir ton seç, onayla; kask ekranı açılır.
2. **Konuşabilmem için bir Gemini anahtarı gerekiyor** yazısına dokun (ya da ⚙):
   - **Anahtar nasıl alınır?** > Siteyi aç (aistudio.google.com/app/apikey) > Google hesabınla gir >
     **Create API key** > anahtarı kopyala.
   - **Gemini anahtarını gir** > yapıştır > **Kaydet**.
3. **Bağlantıyı dene ve modelleri yenile** ile doğrula; kaç model bulunduğunu yazar.
4. ⌨'a dokun, kendini tanıt ("Ben Koyun, bana Koyun de"). Hepsi bu.

## Asistan, kısayollar, özet

**Ayarlar > Asistan ve kısayollar** durumu gösterir.
- *Varsayılan asistan:* düğme telefonun ayarını açar; **Varsayılan dijital asistan uygulaması** olarak X'i seç.
  Samsung'da güç (yan) tuşuna basılı tutmanın asistanı açması için Yan tuş ayarlarında
  **Dijital asistanı uyandır** seçili olmalı. Asistan hareketi X'i yalnızca yazılı sohbetle açar; sesli asistan 0.5'te.
- *Hızlı ayarlar:* bildirim panelini aç, düzenle (kalem) simgesine dokun, **X** kutucuğunu panele sürükle.
- *Günlük özet:* **Ayarlar > Günlük özet** > aç (bildirim izni ister), saati ve hava için şehri seç, **Şimdi dene** ile bak.
- *Müzik uygulaması:* **Ayarlar > Araçlar ve izinler**. "Otomatik" adı MYT ile başlayan uygulamayı, yoksa YouTube Music'i kullanır.

## Gizlilik

- API anahtarı Android Keystore ile şifrelenir; koda, yedeğe, zip'e, GitHub'a girmez. Sohbete yapıştırma.
- Sohbet, hafıza ve çekirdek yalnızca telefonda durur; bulut yedeği kapalı.
- Mesajların cevap üretmek için **Gemini'ye** gider. Google'ın ücretsiz (ödemesiz) Gemini API şartlarına göre
  insan gözden geçirenler girdiyi ve cevabı okuyabilir ve Google ürünlerini geliştirmek için işleyebilir;
  Google, ücretsiz hizmete hassas, gizli ya da kişisel bilgi göndermemeni ister. X şifre, doğrulama kodu,
  kart, IBAN ve kimlik numarası gibi değerleri süzer (ne kaydedilir ne gönderilir; web araması ve sayfa
  okumada da), ama neyin hassas olduğuna sen karar verirsin: yazmak istemediğini yazma.
- **Web araması** sorduğun metni, **sayfa özeti** bağlantıyı Google'a gönderir. **Hava durumu** için şehir adı
  ve koordinatı Open-Meteo'ya gider (hesap ya da anahtar yok). Takvim ve hatırlatıcılar telefondan çıkmaz;
  yalnızca sen sorunca ilgili kısmı modele gider.
- **Groq** yalnızca sen açarsan ve Gemini çalışmazsa devreye girer; Groq'un kendi koşulları geçerlidir.

## Sorun giderme

| Belirti | Ne yap |
|---|---|
| Actions kırmızı | Kırmızı adıma dokun, ilk `error:` satırlarını gönder. "secret'ları eksik" yazıyorsa 3. adımı kontrol et. |
| "API anahtarı geçersiz" | Ayarlar > Bağlantı > anahtarı yeniden gir; başına/sonuna boşluk ya da tırnak girmemeli. |
| "Kullanım sınırına ulaşıldı" | Ücretsiz sınır doldu; X başka modele geçer, hepsi doluysa ne zaman denenebileceğini yazar. |
| Web araması "yapılamıyor" | Google, Google Arama dayanağını ücretsiz anahtarlarda sunmuyor (fiyat sayfasına göre yalnızca ücretli katmanda). X bunu anlayınca aramayı birkaç saat kapatır; Ayarlar > Bağlantıyı dene kapalı araçları yeniden açar. Sayfa özeti ücretsiz anahtarda çalışabilir, kotası dolunca o da kapanır. |
| Alarm/hatırlatıcı bildirmiyor | Ayarlar > Araçlar ve izinler: bildirim izni verildi mi? Telefon ayarlarında X için bildirimler açık olmalı. Samsung'da uygulama uzun süre açılmazsa "uyutulabilir" ve alarmları düşer: telefon Ayarları > Pil > Arka plan kullanım sınırları bölümünde X'i "Uyutulmayacak uygulamalar"a ekle (menü adları One UI sürümüne göre biraz değişir). |
| Takvime ekleyemedi | Takvim izni ver; telefonda yazılabilir bir takvim (Google ya da Samsung hesabı) olmalı. |
| Asistan hareketi X'i açmıyor | Ayarlar > Asistan ve kısayollar: X varsayılan asistan mı? Samsung'da Yan tuş ayarını kontrol et. |
| Müzik uygulaması "ara"yı anlamıyor | X uygulamayı açar ama çalmaya başlamayabilir; kesin çalıyor demez. Ayarlardan müzik uygulamasını seç. |
| Çöktü ya da garip davrandı | Ayarlar > **Hata kaydı** > Kaydı kopyala > bana gönder (içinde sohbet metnin yok). |

## Güncelleme

Sonraki sürümler yalnızca değişen dosyalarla gelir:
```
unzip -o x-guncelleme.zip
rm x-guncelleme.zip
git add -A
git commit -m "X guncelleme"
git push
```
Aynı imza anahtarı ve aynı secret'lar kalır; yeni APK eskisinin üstüne kurulur ve hafıza korunur.

## Yol haritası

0.1 çekirdek ve arayüz · 0.2 araçlar · 0.3 telefon entegrasyonu · 0.4 kişilik olgunlaşması (burası)
· 0.5 ses (klonlanabilir, izinli bir ses) · 0.6 arkadaş/grup sohbeti · 0.7 görüntü · 0.8 çevrimdışı ·
1.0 kararlı sürüm. İkiz **Y** sonra yapılacak.
