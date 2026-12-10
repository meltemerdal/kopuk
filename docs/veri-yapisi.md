# Veri Yapısı (Firestore)

Köpük'ün tüm kalıcı verisi **Firebase Cloud Firestore**'da durur (proje `kopuk-d1434`, konum europe-west3).
Firestore bir **belge veritabanıdır**: veriler *koleksiyonlar* içindeki *belgelerde* (anahtar-değer alanları) tutulur.

Bu belge adım **3.1**'de hazırlandı ve onaylandı (27.11.2026). Yapı değişirse önce burası güncellenir.

## Genel bakış

```
kullanicilar/{uid}                         ← her öğrencinin profili            (2.2 ✅)
camasirhaneler/{camasirhaneId}             ← her blokun çamaşırhanesi          (3.2)
   └─ makineler/{makineId}                 ← o çamaşırhanedeki makineler       (3.2)
rezervasyonlar/{rezervasyonId}             ← tüm rezervasyonlar                (4.x)
arizaBildirimleri/{bildirimId}             ← makine arıza bildirimleri         (6.5)
yoneticiler/{uid}                          ← yurt görevlileri (yönetici rolü)  (6B.1)
```

**Neden makineler alt koleksiyon?** Bir makine her zaman tek bir çamaşırhaneye aittir ve ana sayfa her zaman
"*benim* çamaşırhanemin makineleri"ni listeler. Alt koleksiyon bunu tek sorguyla, filtre yazmadan verir.

**Neden rezervasyonlar ayrı (üst düzey) koleksiyon?** "Rezervasyonlarım" ekranı, farklı makinelerdeki rezervasyonları
*kullanıcıya göre* listeler. Üst düzey koleksiyonda bu tek bir `where("kullaniciId", ==, uid)` sorgusudur.

---

## `kullanicilar/{uid}`

Belge kimliği = Firebase Authentication'ın verdiği `uid`.

| Alan | Tür | Örnek | Açıklama |
|---|---|---|---|
| `ad` | string | `"Meltem Erdal"` | |
| `kullaniciAdi` | string | `"meltem"` | 3–20 karakter, küçük harf/rakam/`.`/`_` |
| `eposta` | string | `"meltem@ornek.com"` | Auth'taki e-postayla aynı |
| `blok` | string | `"A Blok"` | Kullanıcının çamaşırhanesini belirler (aşağıya bakın) |
| `kat` | number | `3` | |
| `kayitTarihi` | timestamp | sunucu saati | |

## `camasirhaneler/{camasirhaneId}`

**Her blokta bir çamaşırhane** var. Kullanıcının çamaşırhanesi, profilindeki `blok` alanından bulunur:
`"A Blok"` → `a-blok`.

| Alan | Tür | Örnek | Açıklama |
|---|---|---|---|
| `ad` | string | `"A Blok Çamaşırhanesi"` | Ana sayfanın üstünde görünür |
| `blok` | string | `"A Blok"` | Profildeki `blok` ile birebir aynı |
| `konum` | string | `"Zemin kat"` | Çamaşırhanenin binadaki yeri |

Belge kimlikleri: `a-blok`, `b-blok`, `c-blok`, `d-blok`.

### `camasirhaneler/{camasirhaneId}/makineler/{makineId}`

| Alan | Tür | Örnek | Açıklama |
|---|---|---|---|
| `ad` | string | `"Yıkama 01"` | |
| `tur` | string | `"YIKAMA"` / `"KURUTMA"` | Koddaki `MakineTuru` enum'u |
| `kapasiteKg` | number | `8` | |
| `sira` | number | `1` | Listede gösterim sırası |
| `durum` | string | `"BOS"` / `"DOLU"` / `"ARIZALI"` | Koddaki `MakineDurumu` |
| `kullananId` | string \| null | `"Xy12…"` | Şu an kullanan kişinin `uid`'si (DOLU iken) |
| `program` | string \| null | `"Normal · 40°C"` | Çalışan program |
| `baslangic` | timestamp \| null | | Programın başladığı an |
| `bitis` | timestamp \| null | | Programın biteceği an |

**Veritabanında tutulmayan, kodda hesaplananlar:**
- **"Senin" durumu:** `durum == DOLU` ve `kullananId == benim uid'im` ise. Her kullanıcıya farklı göründüğü için veritabanına yazılmaz.
- **Kalan dakika:** `bitis − şimdi`. Saniye saniye değiştiği için veritabanına yazılmaz; ekran `bitis`'e bakarak hesaplar.

Makine kimlikleri: `y01`, `y02`… (yıkama), `k01`, `k02`… (kurutma).
Makinenin üzerine yapıştırılacak **QR kodun içeriği**: `kopuk://makine/{camasirhaneId}/{makineId}` (adım 5.4).

## `rezervasyonlar/{rezervasyonId}`

| Alan | Tür | Örnek | Açıklama |
|---|---|---|---|
| `kullaniciId` | string | `"Xy12…"` | Rezervasyonu yapanın `uid`'si |
| `camasirhaneId` | string | `"a-blok"` | |
| `makineId` | string | `"y02"` | |
| `makineAdi` | string | `"Yıkama 02"` | Listede tekrar sorgu yapmamak için kopya |
| `program` | string | `"Normal"` | |
| `sureDakika` | number | `45` | |
| `baslangic` | timestamp | 27.11.2026 19:00 | Ayrılan saat |
| `durum` | string | `"BEKLIYOR"` | `BEKLIYOR` → `BASLADI` → `TAMAMLANDI`, ya da `IPTAL` / `SURESI_DOLDU` |
| `olusturmaTarihi` | timestamp | sunucu saati | |
| `iptalNedeni` | string | `"ARIZA"` | (7.3) Sadece makine arızalandığı için iptal edildiyse var |
| `iptalTarihi` | timestamp | sunucu saati | (7.3) Arıza iptalinin zamanı |

**Çakışma önleme (adım 4.3):** Rezervasyon belge kimliği, makine ve saatten üretilir:
`{camasirhaneId}_{makineId}_{yyyyMMdd-HHmm}` → ör. `a-blok_y02_20261127-1900`.
Aynı makinenin aynı saatine ikinci kişi rezervasyon yapmaya çalışırsa belge zaten vardır; bu kontrol
**transaction** içinde yapılır, böylece iki kişi aynı anda bassa bile sadece biri alabilir. Belge daha önce
`IPTAL` edilmiş ya da `SURESI_DOLDU` durumundaysa aynı kimlik üzerine yeni rezervasyon yazılabilir.

**15 dakika kuralı (adım 6.2):** `durum == BEKLIYOR` ve `şimdi > baslangic + 15 dk` ise rezervasyon `SURESI_DOLDU` sayılır,
o saat tekrar boş görünür.

**Arıza iptali (adım 7.3):** Bir makineye arıza bildirilince, aynı batch'te makine `ARIZALI` olur ve o makinenin
bekleyen (`BEKLIYOR`, 15 dk kuralı dolmamış) rezervasyonları `durum: IPTAL`, `iptalNedeni: ARIZA` yapılır.
Rezervasyon sahibinin uygulaması bunu görüp bildirim gösterir (ana sayfa açıkken anında, kapalıyken ~15 dk'da bir).

## `arizaBildirimleri/{bildirimId}` (adım 6.5)

| Alan | Tür | Açıklama |
|---|---|---|
| `camasirhaneId`, `makineId` | string | Hangi makine |
| `kullaniciId` | string | Bildiren |
| `aciklama` | string | |
| `fotografUrl` | string \| null | İsteğe bağlı fotoğraf |
| `tarih` | timestamp | |

## `yoneticiler/{uid}` (adım 6B.1)

Yurt görevlileri. Belge kimliği = yöneticinin Firebase Authentication `uid`'si. Bir kullanıcının bu koleksiyonda belgesi
**varsa** yöneticidir; belgenin içeriği bilgi amaçlıdır.

| Alan | Tür | Örnek | Açıklama |
|---|---|---|---|
| `ad` | string | `"Yurt Görevlisi"` | Kim olduğunu konsolda görmek için |

Bu koleksiyona **uygulamadan yazılamaz**, belgeler sadece Firebase konsolundan eklenir. Rolü profildeki bir alanda
(`kullanicilar/{uid}.rol`) tutmadık, çünkü kullanıcı kendi profilini yazabildiği için kendini yönetici yapabilirdi.

---

## Güvenlik kuralları

İki rol var: **öğrenci** (giriş yapmış herkes) ve **yönetici** (`yoneticiler/{uid}` belgesi olan).

| Koleksiyon | Okuma | Yazma |
|---|---|---|
| `kullanicilar/{uid}` | sadece kendisi + yönetici | oluşturma/güncelleme: sadece kendisi (şema, e-posta ve kat doğrulamasıyla); silme: kapalı |
| `yoneticiler/{uid}` | sadece kendisi ("yönetici miyim?" kontrolü) | kimse (sadece konsol) |
| `camasirhaneler` | giriş yapmış herkes | ekleme/düzenleme (şema doğrulamalı)/silme: yönetici |
| `makineler` | giriş yapmış herkes | ekleme/silme: yönetici · güncelleme: yönetici her alanı; öğrenci yalnızca durum makinesi kurallarıyla (`BOS→DOLU` kendi `uid`'si ve ≤180 dk, `DOLU→BOS` sahibi veya bitişten 10 dk sonra, `BOS`/kendi `DOLU`→`ARIZALI`). Başkasının çalışan yıkamasına dokunulamaz, arızalı makineyi sadece yönetici onarır. |
| `rezervasyonlar` | giriş yapmış herkes (dolu saatleri görmek için) | oluşturma: öğrenci (`!yonetici`), kendi adına, `BEKLIYOR` ve `{camasirhaneId}_{makineId}_{yyyyMMdd-HHmm}` kimliğiyle · güncelleme: yalnızca izinli durum geçişleri (saat/program, QR başlatmada `getAfter` doğrulaması, 15 dk kuralı, tamamlama, arıza batch iptali) · silme: sadece sahibi ve sadece `BEKLIYOR` veya `SURESI_DOLDU` iken |
| `arizaBildirimleri` | yönetici + sadece kendi bildirimi | ekleme: kendi adına, geçerli makine, 5–500 karakter açıklama, ≤350 KB fotoğraf · çözüldü/silme: yönetici |

Kurallar ilgili adımlarda [`firebase/firestore.rules`](../firebase/firestore.rules) dosyasına eklenir.

## Koddaki karşılıkları

| Firestore | Kotlin | Dosya |
|---|---|---|
| `kullanicilar` | `Kullanici` | `model/Kullanici.kt`, `veri/KullaniciDeposu.kt` |
| `makineler` | `Makine`, `MakineTuru`, `MakineDurumu` | `model/Makine.kt`, `veri/MakineDeposu.kt` (3.3'te Firestore'a bağlanacak) |
| `rezervasyonlar` | `Rezervasyon` (4.1'de) | |
