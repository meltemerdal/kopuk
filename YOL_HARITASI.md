# Yol Haritası

Proje **tek sıra halinde** ilerler. İş bölümü yok: kim müsaitse **"Sıradaki adım"dan** devam eder.

**Kurallar**
- Adımlar sırayla yapılır, hiçbiri atlanmaz (sonraki adım genelde öncekine dayanır).
- Bir adıma başlamadan önce: `git pull`
- Adım bitince: kutuyu işaretle `[x]`, yanına kim yaptığını ve tarihi yaz, **"Sıradaki adım"** satırını güncelle, commit + push.
- Yarıda bırakırsan: adımın altına "nerede kaldım" notu yaz ve yine push'la. Diğer kişi oradan devam eder.

> **Sıradaki adım:** 7.3 — Gerçek telefonda baştan sona deneme, hataların düzeltilmesi
>
> _Veri ve yönetim:_ Çamaşırhaneler ve makineler artık **uygulamadaki Yönetici panelinden** yönetiliyor (Aşama 6B), konsoldan elle girmeye gerek yok.
> Yönetici hesabı: `yonetici@kopuk.test` ("Yurt Görevlisi"). Yeni yönetici eklemek için: Firebase konsolu → Firestore → `yoneticiler` → belge kimliği = kişinin Authentication **User UID**'si.
> Sunum QR çıktıları: [`docs/qr-kodlari/makine-qr-kodlari.html`](docs/qr-kodlari/makine-qr-kodlari.html) (panelden yeni makine eklenirse QR kartları güncellenmeli).

---

## Aşama 0 — Hazırlık ✅

- [x] 0.1 Proje fikri ve yönergenin incelenmesi — Meltem, 25.11.2026
- [x] 0.2 Arayüz tasarımı (Giriş, Ana Sayfa, Rezervasyon, Aktif Yıkama) → `tasarim/` — Meltem, 25.11.2026
- [x] 0.3 GitHub deposu, ortak çalışan, çalışma düzeni — Meltem, 26.11.2026
- [x] 0.4 Teknoloji kararı: Kotlin + XML layout + ViewBinding, veri için Firebase — Meltem, 26.11.2026
- [x] 0.5 Android Studio projesi (`android/`, paket `com.kopuk.app`, min API 26) — Meltem, 26.11.2026
- [x] 0.6 4 ekranın XML + Kotlin kodu, örnek veriyle çalışıyor (emülatörde denendi) — Meltem, 26.11.2026

## Aşama 1 — Firebase kurulumu

- [x] 1.1 Firebase konsolunda proje oluştur (proje adı `kopuk`, Spark plan, Analytics kapalı, Doğukan Editor olarak eklendi) — Meltem, 26.11.2026
- [x] 1.2 Android uygulamasını Firebase'e kaydet (paket adı `com.kopuk.app`), `google-services.json` dosyasını `android/app/` içine koy (proje id: `kopuk-d1434`) — Meltem, 26.11.2026
- [x] 1.3 Gradle'a Google Services eklentisini ve Firebase kütüphanelerini ekle, sync + derle — Meltem, 26.11.2026
  - Google Services 4.6.0, Firebase BoM 35.2.0 (Auth + Firestore)
  - Not: Firebase Kotlin 2.4 ile derlendiği için projenin Kotlin sürümü 2.2.10 → **2.3.21** yükseltildi (kök `build.gradle.kts`, `apply false`)
- [x] 1.4 Firestore veritabanını oluştur, başlangıç güvenlik kuralları — Meltem, 26.11.2026
  - Standard edition, `(default)`, konum **europe-west3 (Frankfurt)**, production mode
  - Kurallar: [`firebase/firestore.rules`](firebase/firestore.rules) (konsolda yayınlandı). Kural değişince dosyayı düzenle → konsola yapıştır → Publish → commit.
- [x] 1.5 Authentication'da E-posta/Şifre ile girişi aç (e-posta bağlantısıyla giriş kapalı) — Meltem, 26.11.2026

## Aşama 2 — Hesap ve giriş

- [x] 2.1 Kayıt ekranı (ad, kullanıcı adı, e-posta, şifre, blok/kat seçimi). Giriş e-posta + şifre ile yapılır. — Meltem, 26.11.2026
  - Firebase Auth ile hesap açılıyor; kayıttan sonra oturum kapatılıp giriş ekranına dönülüyor
  - Öğrenci numarası kaldırıldı (yurtta yok); giriş ekranındaki ilk kutu artık e-posta
- [x] 2.2 Kayıt olan kullanıcının bilgilerini Firestore `kullanicilar` koleksiyonuna yaz — Meltem, 26.11.2026
  - Belge: `kullanicilar/{uid}` → `ad`, `kullaniciAdi`, `eposta`, `blok`, `kat`, `kayitTarihi` (sunucu saati)
  - `model/Kullanici.kt`, `veri/KullaniciDeposu.kt`; profil yazılamazsa yarım kalan Auth hesabı siliniyor
  - Not: 2.2'den önce açılan deneme hesaplarının profili yok (Authentication → Users'tan silinebilir)
- [x] 2.3 Giriş ekranını Firebase Authentication'a bağla (hatalı şifre vb. mesajlar) — Meltem, 26.11.2026
  - `signInWithEmailAndPassword`; e-posta sızıntısı koruması açık olduğu için kayıtsız e-posta da "E-posta veya şifre hatalı" der
- [x] 2.4 Oturum açıksa uygulama doğrudan ana sayfadan açılsın (`auth.currentUser` kontrolü) — Meltem, 26.11.2026
- [x] 2.5 Profil ekranı ve çıkış yap (alt menü → Profil, çıkışta onay penceresi) — Meltem, 26.11.2026

## Aşama 3 — Makineler Firestore'dan

- [x] 3.1 Veri yapısını tasarla ve `docs/veri-yapisi.md` dosyasına yaz (koleksiyonlar, alanlar) — Meltem (taslak, 26.11.2026), Doğukan (onay, 27.11.2026)
  - 4 karar onaylandı: blok başına çamaşırhane (`a-blok`…), `SENIN`/kalan süre istemcide hesaplanır, rezervasyon ID `{camasirhaneId}_{makineId}_{yyyyMMdd-HHmm}`, QR `kopuk://makine/{camasirhaneId}/{makineId}`
- [x] 3.2 Örnek çamaşırhane ve makineleri Firestore'a ekle — Doğukan, 27.11.2026
  - [`firebase/firestore.rules`](firebase/firestore.rules) dosyasına `camasirhaneler` ve `makineler` okuma kuralları eklendi; örnek veri şeması [`firebase/ornek-veriler.json`](firebase/ornek-veriler.json) dosyasına yazıldı (konsoldan Publish + veri girişi yapılacak)
- [x] 3.3 `MakineDeposu`'nu Firestore'a bağla, ana sayfa listesi Firestore'dan gelsin — Doğukan, 27.11.2026
  - `model/Camasirhane.kt`, `model/Makine.kt` (`SENIN`, kalan dakika ve ilerleme yüzdesi hesapları), `veri/MakineDeposu.kt` Firestore entegrasyonu ve `MakineMantigiTest.kt` birim testleri eklendi
- [x] 3.4 Canlı güncelleme: makine durumu değişince liste kendiliğinden yenilensin — Doğukan, 27.11.2026
  - `MainActivity` `onStart`/`onStop` yaşam döngüsüne bağlı `addSnapshotListener` ile canlı güncelleme ve `AktifYikamaActivity` Firestore `bitisMs` desteği eklendi

## Aşama 4 — Rezervasyon (ekle / listele / sil / güncelle)

- [x] 4.1 Rezervasyon oluştur: Onayla → Firestore `rezervasyonlar`a kayıt (ekleme) — Doğukan, 27.11.2026
  - `model/Rezervasyon.kt`, `veri/RezervasyonDeposu.kt` ve [`firebase/firestore.rules`](firebase/firestore.rules) `rezervasyonlar` kuralları eklendi
- [x] 4.2 Dolu saatler Firestore'dan gelsin (örnek veri yerine) — Doğukan, 27.11.2026
  - `RezervasyonDeposu.doluSaatleriDinle` ile makinenin seçili gündeki dolu saatleri canlı dinleniyor; bugünün geçmiş saatleri otomatik pasif oluyor
- [x] 4.3 Aynı saate iki kişi rezervasyon yapamasın (transaction ile çakışma kontrolü) — Doğukan, 27.11.2026
  - Belirleyici belge kimliği (`{camasirhaneId}_{makineId}_{yyyyMMdd-HHmm}`) + Firestore transaction + `SlotDoluException` ile çakışma engellendi
- [x] 4.4 "Rezervasyonlarım" ekranı (listeleme) — Doğukan, 27.11.2026
  - `RezervasyonlarimActivity.kt`, `RezervasyonAdapter.kt`, `activity_rezervasyonlarim.xml`, `item_rezervasyon.xml`; alt menüdeki "Rezervasyon" sekmesinden açılır
- [x] 4.5 Rezervasyon iptali (silme) — Doğukan, 27.11.2026
  - Onay penceresiyle `RezervasyonDeposu.rezervasyonIptalEt` belgeyi Firestore'dan siler ve saati hemen boşa çıkarır
- [x] 4.6 Rezervasyon saatini değiştirme (güncelleme) — Doğukan, 27.11.2026
  - Atomik Firestore transaction ile yeni saat çakışma kontrolü yapılıp rezervasyon güncellenir; `RezervasyonMantigiTest.kt` birim testleri eklendi

## Aşama 5 — Cihaz özellikleri

- [x] 5.1 Bildirim izni (Android 13+) ve bildirim kanalı — Doğukan, 27.11.2026
  - `POST_NOTIFICATIONS` izni, `bildirim/BildirimYardimcisi.kt` (`NotificationChannel` + çalışma anı izin kontrolü)
- [x] 5.2 Yıkama bitmeden 5 dk önce ve bitince bildirim — Doğukan, 27.11.2026
  - `WorkManager` tabanlı `bildirim/YikamaBildirimIscisi.kt` ve `bildirim/BildirimPlanlayici.kt` (uygulama kapalıyken de çalışır)
- [x] 5.3 Kamera izni + QR kod okuma (makinenin üzerindeki QR) — Doğukan, 27.11.2026
  - `CAMERA` izni, ZXing tarayıcı ve `qr/QrKodYardimcisi.kt` (`kopuk://makine/{camasirhaneId}/{makineId}` doğrulaması)
- [x] 5.4 Makineler için QR kodlarını üret (sunumda kullanmak üzere çıktı alınabilir) — Doğukan, 27.11.2026
  - Yazdırılabilir A4 QR kartları: [`docs/qr-kodlari/makine-qr-kodlari.html`](docs/qr-kodlari/makine-qr-kodlari.html)

## Aşama 6 — Özgün özellikler

- [x] 6.1 Makineyi başlatma sadece QR okutarak (rezervasyon sahibi gerçekten makinede mi?) — Doğukan, 27.11.2026
  - `RezervasyonlarimActivity` "QR Okut & Başlat" + `RezervasyonDeposu.qrIleMakineyiBaslat` atomik transaction (rezervasyon → `BASLADI`, makine → `DOLU`)
- [x] 6.2 15 dakika kuralı: rezervasyondan sonra 15 dk içinde başlatılmazsa sıra boşa çıksın — Doğukan, 27.11.2026
  - `Rezervasyon.suresiDolduMu` istemci, transaction ve [`firebase/firestore.rules`](firebase/firestore.rules) içinde uygulanıyor
- [x] 6.3 Yıkama → kurutma zinciri: yıkama bitince boş kurutma makinesi ayırma önerisi — Doğukan, 27.11.2026
  - `AktifYikamaActivity` süre bitiminde `MakineDeposu.ilkBosKurutma()` ile tek tıkla kurutma ayırma önerisi gösterir
- [x] 6.4 Unutulan çamaşır: bittikten 10 dk sonra hatırlatma — Doğukan, 27.11.2026
  - `BildirimPlanlayici` üzerinden yıkama bitiminden 10 dk sonra üçüncü WorkManager bildirimi planlanır
- [x] 6.5 Arıza bildirimi (isteğe bağlı fotoğrafla), arızalı makine listede "Arızalı" görünsün — Doğukan, 27.11.2026
  - `ArizaBildirActivity.kt`, `activity_ariza_bildir.xml` ve `veri/ArizaDeposu.kt` atomik batch ile `arizaBildirimleri` kaydı ekler ve makineyi `ARIZALI` yapar; `Asama5Ve6MantigiTest.kt` birim testleri eklendi

- [x] 6.6 "Çamaşırlarımı aldım": yıkama bitince Aktif ekranında buton; makine `BOS`, rezervasyon `TAMAMLANDI`, bekleyen hatırlatmalar iptal (30.11.2026'da eklendi) — Meltem, 30.11.2026
  - `RezervasyonDeposu.yikamayiTamamla` (batch: makine → `BOS`, `BASLADI` rezervasyon → `TAMAMLANDI`); Aktif ekranında süre bitince "Çamaşırlarımı aldım" butonu; bildirimler iptal
  - Aktif ekranındaki sahte süre kaldırıldı: çalışan yıkama yoksa "Şu an çalışan bir yıkaman yok" + Rezervasyonlarım butonu
  - Denendi: konsoldan DOLU yapılan Yıkama 02 öğrenci tarafından boşaltıldı; boş durum ekranı göründü. Rezervasyonun `TAMAMLANDI` olması gerçek QR başlatmayla 7.3'te denenecek
- [x] 6.7 Unutulan çamaşır kuralı: bitişten 10 dk sonra makine ana sayfada "Bitti · çamaşır alınmadı" görünür, herhangi bir öğrenci "Çamaşırları çıkardım" diyerek boşaltabilir (30.11.2026'da eklendi) — Meltem, 30.11.2026
  - `Makine.bittiMi` / `unutulduMu` / `bitistenBeriDakika`; ana sayfa kartında "Bitti" ve turuncu "Alınmadı"; liste 30 sn'de bir yenileniyor; "Alınmadı" makinede "Çamaşırları çıkardım, boşalt" penceresi
  - Kural `doluMakineyiBosaltabilir`: DOLU → BOS sadece kullanan kişi ya da bitişten 10 dk sonra herkes (sunucu saatiyle); konsolda yayınlandı
  - Denendi: deneme4'ün 15 dk önce biten makinesini test1 boşalttı

## Aşama 6B — Yönetici paneli ✅

Makineleri ve çamaşırhaneleri Firebase konsolundan elle girmek yerine, yurt görevlisinin uygulama içinden yönetebilmesi için (30.11.2026'da eklendi).
Yöneticiler Firestore'daki `yoneticiler/{uid}` koleksiyonunda tutulur; bu koleksiyona **sadece konsoldan** belge eklenir.

- [x] 6B.1 Yönetici rolü: `yoneticiler/{uid}` koleksiyonu, güvenlik kuralları (makine/çamaşırhane yazma ve arıza kapatma sadece yöneticiye), uygulamada "yönetici mi?" kontrolü — Meltem, 30.11.2026
  - Kurallar konsolda yayında; yönetici hesabı `yonetici@kopuk.test` ("Yurt Görevlisi") konsoldan `yoneticiler`'e eklendi, profilde "Yönetici" rozeti görünüyor
  - Kurallar sıkılaştı: öğrenci makinede sadece `durum`/`kullananId`/`program`/`baslangic`/`bitis` alanlarını değiştirebilir, arızalı makineyi onaramaz
  - Kontrol edilecek: kural değişikliğinden sonra öğrenci hesabıyla rezervasyon, QR ile başlatma ve arıza bildirimi hâlâ çalışıyor mu (7.3'te de denenecek)
- [x] 6B.2 Yönetici paneline giriş: yönetici giriş yapınca profilde "Yönetici paneli" butonu, panel ana ekranı — Meltem, 30.11.2026
  - `YoneticiPaneliActivity` (açılışta ikinci yetki kontrolü), `activity_yonetici_paneli.xml`, `satir_panel_karti.xml`; kartlar 6B.3–6B.5'te bağlanacak
  - Öğrenci hesabında buton görünmüyor (denendi)
- [x] 6B.3 Makine yönetimi: çamaşırhanedeki makineleri listeleme, formdan ekleme, düzenleme (ad, kapasite), silme — Meltem, 30.11.2026
  - `MakineYonetimiActivity`, `YonetimMakineAdapter`, `dialog_makine.xml`; `MakineDeposu` yönetici fonksiyonları
  - Yeni makinenin kimliği (`y06`, `k04`…) ve sırası otomatik; ekleme transaction ile (üzerine yazma yok); tür sonradan değişmez; kullanımdaki makine silinemez
  - Ekleme, düzenleme ("Kurutma01" → "Kurutma 01" düzeltildi) ve silme denendi
- [x] 6B.4 Arıza yönetimi: arıza bildirimlerini listeleme, makineyi "onarıldı" yapıp tekrar `BOS`'a çevirme — Meltem, 30.11.2026
  - `ArizaYonetimiActivity`, `ArizaAdapter`, `model/ArizaBildirimi.kt`; `ArizaDeposu.makineyiOnar` batch ile makine → `BOS`, bildirimler → `cozuldu: true` (+ `cozenYoneticiId`, `cozulmeTarihi`)
  - Liste arızalı **makineler** üzerinden kurulu (bildirimsiz arızalı makine de görünür); bildirim açıklamaları ve fotoğraf gösteriliyor
  - Yıkama 05 (konsoldan arızalı yapılmıştı) uygulamadan onarıldı, ana sayfada tekrar Boş göründü
- [x] 6B.5 Çamaşırhane (blok) ekleme ve düzenleme — Meltem, 30.11.2026
  - `CamasirhaneYonetimiActivity`, `CamasirhaneAdapter`, `dialog_camasirhane.xml`; `MakineDeposu` çamaşırhane fonksiyonları
  - Blok kayıt ekranındaki listeden (`@array/bloklar`) seçilir, kimlik bloktan üretilir (`b-blok`); blok sonradan değişmez; makinesi olan çamaşırhane silinemez
  - Denendi: B Blok eklendi → Makineler ekranından B Blok'a makine eklendi → B Blok'lu öğrencinin ana sayfasında göründü

**Yöneticinin kendi görünümü** (30.11.2026'da eklendi): Yönetici giriş yapınca öğrenci ekranlarını görüyordu; Rezervasyon sekmesi "rezervasyon yok", Aktif sekmesi sahte bir süre gösteriyordu ve yönetici rezervasyon yapabiliyordu.

- [x] 6B.6 Yönetici ana sayfası: makineleri görür (öğrencilere bilgi verebilsin) ama **rezervasyon yapamaz**; makineye tıklayınca durum / kim kullanıyor / ne zaman biter / sıradaki rezervasyon bilgisi. Alt menü sekmeleri yöneticinin ekranlarına gider — Meltem, 30.11.2026
  - `MakineBilgiKarti.kt` + `sheet_makine_bilgi.xml` (alt pencere), `RezervasyonDeposu.siradakiRezervasyon`, `MainActivity` rol kontrolü; kurallara "yönetici `kullanicilar`'ı okuyabilir" eklendi ve konsolda yayınlandı; bilgi kartında öğrenci adı görünüyor (denendi)
  - Yöneticide makineye tıklayınca bilgi kartı açılıyor (denendi); Rezervasyon/Aktif sekmeleri şimdilik "sıradaki adımda" diyor
- [x] 6B.7 Rezervasyonlar sekmesi (yönetici): çamaşırhanedeki tüm yaklaşan rezervasyonlar — makine, gün/saat, durum, öğrenci adı (kural: yönetici `kullanicilar`'ı okuyabilir) — Meltem, 30.11.2026
  - `YoneticiRezervasyonlarActivity`, `YoneticiRezervasyonAdapter`, `RezervasyonDeposu.camasirhaneRezervasyonlariniDinle`; çamaşırhane seçimi, "Yaklaşan" / "Geçmiş ve iptal" filtresi, öğrenci adları; yönetici sadece görür
  - Yönetici hesabında Rezervasyon sekmesi denendi, test1'in rezervasyonu adıyla göründü
- [x] 6B.8 Aktif sekmesi (yönetici): şu an çalışan makineler — kim kullanıyor, başlangıç, bitiş, kalan süre; süresi bittiği halde `DOLU` kalanları işaretleme ve "Boşalt" — Meltem, 30.11.2026
  - `YoneticiAktifActivity`, `YoneticiAktifAdapter`, `MakineDeposu.doluMakineleriDinle` / `makineyiBosalt`; kalan süre 30 sn'de bir yenilenir, süresi dolanlar üstte
  - Denendi: konsoldan DOLU yapılan Yıkama 02 "Süresi doldu · 15 dk önce bitti" ve kullanan öğrenciyle göründü
  - Karar: boşaltmayı normalde **öğrenci** yapar (6.6, 6.7); yöneticinin "Boşalt"ı sadece istisnai durumlar için

## Aşama 7 — Toparlama

- [x] 7.1 Boş liste, internet yok, yükleniyor durumları — Meltem, 02.12.2026
  - ✅ Aktif sekmesindeki sahte süre (18:24, "Yıkama 03") 6.6 sırasında düzeltildi: çalışan yıkama yoksa "Şu an çalışan bir yıkaman yok" boş durumu gösteriliyor
  - `Baglanti.kt` + `KopukUygulamasi` (manifestte `android:name`, `ACCESS_NETWORK_STATE` izni): internet gidince **her ekranın altında** "İnternet yok · son bilinen bilgiler gösteriliyor" şeridi, gelince kalkıyor
  - Ana sayfa: ilk veri gelene kadar yükleniyor göstergesi; liste boşsa nedenine göre kart (internet yok / yüklenemedi / blokta makine yok / filtrede yıkama-kurutma yok); çevrimdışıyken başlıkta "Çevrimdışı · son bilinen durum"
  - Rezervasyonlarım ve yönetici listeleri: internet yokken önbellek boşsa "rezervasyonun yok" yerine "İnternet bağlantısı yok" yazıyor
  - Yazma işlemlerinden önce internet kontrolü (`internetGerekli()`): rezervasyon onayla/değiştir/iptal, QR ile başlat, Çamaşırlarımı aldım, unutulan makineyi boşalt, arıza bildir, yönetici ekle/düzenle/sil/onar/boşalt. (İnternetsiz batch yazma sessizce sıraya girip buton takılı kalıyordu.)
  - Hata mesajları tek yerde (`hataMesaji`): bağlantı hatasında İngilizce teknik metin yerine "İnternet bağlantısı yok, tekrar dene"
  - Derlendi, birim testler geçti. Denendi: uçak modu aç/kapat → şerit, ana sayfa boş durumu, rezervasyon onayla uyarısı çalışıyor
- [x] 7.2 Uygulama ikonu ve açılış görünümü — Meltem, 02.12.2026
  - İkon: giriş ekranındaki logo (üç köpük baloncuğu) lacivert zeminde; uyarlanabilir ikon (`ic_launcher_background` / `ic_launcher_foreground`), Android 13+ temalı ikon için `ic_launcher_monochrome`. Android Studio'nun varsayılan robot ikonları (`mipmap-*dpi/*.webp`) silindi (minSdk 26 olduğu için gerekmiyor)
  - Açılış ekranı: `core-splashscreen` 1.0.1, `Theme.Kopuk.Acilis` (lacivert zemin + logo), `GirisActivity`'de `installSplashScreen()`; oturum açıksa açılış ekranından doğrudan ana sayfaya geçiliyor
  - Derlendi, birim testler geçti. Denendi: ana ekrandaki ikon ve uygulama açılırken lacivert açılış ekranı çalışıyor
- [ ] 7.3 Gerçek telefonda baştan sona deneme, hataların düzeltilmesi
  - QR sayfası düzeltildi (14.12.2026): QR'lar internetten yüklenen kütüphaneyle (cdnjs) çiziliyordu, yüklenemeyince hiç QR çıkmıyor ve sadece ilk kart görünüyordu → 22 makinenin QR'ı ZXing ile üretilip sayfaya gömüldü (internet gerekmez); `docs/qr-kodlari/{blok}_{makine}.png` artık 22 makinenin hepsi için var. Hepsi ZXing ile geri okunup `kopuk://makine/{blok}/{makine}` olarak doğrulandı
  - Plan: Doğukan'ın Android telefonu (gerçek cihaz: QR, bildirimler, Çamaşırlarımı aldım) + Meltem'in emülatörü (ikinci öğrenci, yönetici) — 02.12.2026
  - Bulunan hata (02.12.2026): öğrenci arıza bildiremiyordu; "Arıza bildir" sadece çalışan yıkamanın Aktif ekranındaydı → Rezervasyon ekranının üstüne "Arıza bildir" butonu eklendi (kullanımdaki makine için uyarı verir, bildirim gidince ekran kapanır). Derlendi; emülatörde denenecek
  - Yeni kural (02.12.2026): arıza bildirilen makinenin bekleyen rezervasyonları otomatik **iptal** edilir (`iptalNedeni: ARIZA`), sahibine bildirim gider, Rezervasyonlarım'da "Makine arızalandığı için iptal edildi" notu görünür. Onarım ne zaman biter belli olmadığı için öğrenci boşuna beklemez, başka makineye rezervasyon yapar
    - `ArizaDeposu.arizaBildir` aynı batch'te iptal eder; [`firebase/firestore.rules`](firebase/firestore.rules): başkasının rezervasyonu sadece makine aynı batch'te `ARIZALI` oluyorsa ve sadece `IPTAL`/`ARIZA` olarak değiştirilebilir — **konsolda yayınlanmalı (Publish)**
    - Bildirim: Spark planda sunucudan push gönderilemediği için sahibinin uygulaması kontrol eder — ana sayfa açıkken canlı (`MainActivity`), kapalıyken `bildirim/ArizaIptalIscisi` ile ~15 dk'da bir; aynı iptal için bir kez (`ArizaIptalBildirici`). Bildirim izni yoksa sadece Rezervasyonlarım'daki not görünür
    - `ArizaIptalMantigiTest` eklendi; derlendi, 18 test geçti. **Denenecek:** A hesabıyla rezervasyon → B hesabıyla aynı makineye arıza → A'ya bildirim ve iptal notu
  - Bilinen eksik (30.11.2026): yıkama bitince makineyi tekrar `BOS` yapan kod yok; QR ile başlatılan makine Firestore'da `DOLU` kalıyor → ✅ 6.6 ve 6.7'de çözüldü
  - Yöneticinin "Boşalt"ı (6B.8) ve başka öğrencinin boşaltması (6.7) rezervasyonu `TAMAMLANDI` yapamıyor, sahibinin rezervasyonu `BASLADI` kalıyor (kural: rezervasyonu sadece sahibi değiştirir)
  - Bulunan hatalar ve düzeltmeler (Doğukan, 10.12.2026):
    - QR tarayıcı yatay açılıyordu (ZXing `CaptureActivity` varsayılanı `sensorLandscape`) → `qr/DikeyQrTarayiciActivity` (`screenOrientation="portrait"` + `setOrientationLocked(true)`) ile dikey moda sabitlendi; `RezervasyonlarimActivity`'de hedef rezervasyon `onSaveInstanceState` ile korunuyor ve makine `BOS` değilse `MakineMusaitDegilException` uyarısı veriliyor
    - Ana sayfadaki çamaşırhane başlığı (`camasirhaneAdi`) canlı blok seçiciye bağlandı; Yönetici → Çamaşırhaneler ekranına tek tıkla A, B, C Blok ve blok başına 7–8 örnek makine yükleme butonu eklendi (`MakineDeposu.ornekBlokVeMakineleriYukle`)
    - Yönetici → Makineler ekranında her makine için uygulama içi QR önizleme penceresi (`QrKodYardimcisi.qrBitmapUret`) ve [`docs/qr-kodlari/makine-qr-kodlari.html`](docs/qr-kodlari/makine-qr-kodlari.html) sayfasına A, B, C Blok sekmeleri eklendi
- [x] 7.4 Firestore güvenlik kurallarını sıkılaştır (herkes sadece kendi rezervasyonunu silebilsin vb.) — Doğukan, 10.12.2026
  - [`firebase/firestore.rules`](firebase/firestore.rules) tüm koleksiyonlar için sıkılaştırıldı: `kullanicilar` şema/e-posta/kat doğrulaması ve silme kapalı; `makineler` durum makinesi (`BOS→DOLU` kendi `uid` + ≤180 dk, `DOLU→BOS` sahibi/10 dk kuralı, `→ARIZALI` başkasının çalışan yıkamasını bozamaz); `rezervasyonlar` `!yonetici` + kimlik biçimi + durum geçişleri + QR `getAfter` + sadece `BEKLIYOR` silme; `arizaBildirimleri` gizli okuma (yönetici + bildiren) ve 350 KB fotoğraf sınırı
  - İstemci tarafı: `AndroidManifest.xml` `allowBackup="false"`, `KayitActivity` güvenli `kat` doğrulaması, [`docs/veri-yapisi.md`](docs/veri-yapisi.md) güvenlik tablosu güncellendi
  - Konsol adımı: güncel `firebase/firestore.rules` Firebase Console → Firestore → Rules sekmesinde Publish edilecek

## Aşama 8 — Teslim (24.12.2026)

- [x] 8.1 İmzalı APK oluştur — Doğukan, 10.12.2026
  - Kalıcı PKCS12 anahtar (`android/kopuk-release.jks`, `.gitignore`'da gizli) ve `android/app/build.gradle.kts` `signingConfigs.release` + R8 koruma kuralı (`rules.keep`) eklendi
  - `assembleRelease` derlendi ve `apksigner verify` ile doğrulandı (`kopuk-v1.0-imzali.apk`)
- [x] 8.2 Proje raporu (yönergedeki başlıklar + yapay zekâ kullanımı + katkılar) — Doğukan, 10.12.2026
  - Word ve PDF sürümleri hazırlandı: [`docs/Kopuk_Proje_Raporu.docx`](docs/Kopuk_Proje_Raporu.docx) ve [`docs/Kopuk_Proje_Raporu.pdf`](docs/Kopuk_Proje_Raporu.pdf)
- [ ] 8.3 Sunum ve demo provası (herkes kodun her kısmını açıklayabilmeli)

---

## Yapay zekâ kullanım notları

Rapor için: hangi adımda yapay zekâ ne için kullanıldı, ne doğrudan alındı, ne değiştirildi.

| Adım | Ne için | Not |
|---|---|---|
| 0.2 | Arayüz tasarımı | Claude ile hazırlandı |
| 0.6 | XML ekranlar ve Kotlin kodu | Claude ile yazıldı; proje iskeleti Android Studio ile oluşturuldu, hatalar birlikte düzeltildi |
| 1.3 | Firebase Gradle ayarları ve Kotlin sürüm uyumsuzluğunun teşhisi | Claude ile yapıldı; derleme ve deneme Android Studio'da |
| 1.4 | Firestore güvenlik kuralları | Claude ile yazıldı, konsolda yayınlandı |
| 2.1–2.5 | Kayıt, giriş, oturum, profil ekranları ve Firebase kodu | Claude ile yazıldı; öğrenci no → kullanıcı adı, kayıttan sonra girişe dönme gibi kararlar bizim; her adım emülatörde denendi |
| 3.2–3.4 | Firestore makine deposu, canlı dinleme, güvenlik kuralları ve birim testler | Antigravity (Gemini) ile yazıldı; veri modeli kararları bizim onayımızla uygulandı, derleme ve birim testler lokalde doğrulandı |
| 4.1–4.6 | Rezervasyon CRUD (transaction ile ekle/güncelle, canlı dolu saatler, Rezervasyonlarım, iptal), kurallar ve birim testler | Antigravity (Gemini) ile yazıldı; bileşik dizin gerektirmeyen sorgu ve atomik saat değiştirme tasarımı uygulanıp lokalde derlenerek test edildi |
| 7.2 | Uygulama ikonu (giriş ekranı logosundan) ve açılış ekranı | Claude ile yazıldı; logo fikri 0.2 tasarımından, derleme lokalde |
| 7.1 | İnternet şeridi, boş/yükleniyor durumları, yazma öncesi internet kontrolü, ortak hata mesajı | Claude ile yazıldı; derleme ve birim testler lokalde |
| 6B.5 | Çamaşırhane yönetimi ekranı ve Firestore fonksiyonları | Claude ile yazıldı; çift metin adı derleme hatası birlikte düzeltildi, B Blok akışı emülatörde denendi |
| 6B.4 | Arıza yönetimi ekranı, onarma (batch) ve fotoğraf gösterimi | Claude ile yazıldı; "bildirimsiz arızalı makine" durumu birlikte fark edildi, emülatörde denendi |
| 6B.2–6B.3 | Yönetici paneli ekranı, makine ekle/düzenle/sil ekranı ve Firestore fonksiyonları | Claude ile yazıldı; emülatörde yönetici ve öğrenci hesabıyla denendi |
| 6B.1 | Yönetici rolü tasarımı, güvenlik kuralları, YoneticiDeposu | Claude ile yazıldı; yönetici paneli fikri ve "konsoldan elle veri girmek zahmetli" tespiti bizim; konsol adımları ve deneme bizde |
| 5.1–6.5 | WorkManager bildirimleri, ZXing QR okuma/üretme, QR ile başlatma, 15 dk kuralı, kurutma zinciri, unutulan çamaşır ve fotoğraflı arıza bildirimi | Antigravity (Gemini) ile yazıldı; Spark ücretsiz planda çalışan tasarım, Firestore kuralları ve birim testlerle doğrulandı |
| 7.4 | Firestore güvenlik kurallarının son sıkılaştırması, istemci güvenlik ayarları ve belge güncellemesi | Antigravity (Gemini) ile tüm depo çağrıları denetlenerek yazıldı; kurallar Firebase konsolundan Publish edilip doğrulandı |
