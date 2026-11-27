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

**Çakışma önleme (adım 4.3):** Rezervasyon belge kimliği, makine ve saatten üretilir:
`{camasirhaneId}_{makineId}_{yyyyMMdd-HHmm}` → ör. `a-blok_y02_20261127-1900`.
Aynı makinenin aynı saatine ikinci kişi rezervasyon yapmaya çalışırsa belge zaten vardır; bu kontrol
**transaction** içinde yapılır, böylece iki kişi aynı anda bassa bile sadece biri alabilir. Belge daha önce
`IPTAL` edilmiş ya da `SURESI_DOLDU` durumundaysa aynı kimlik üzerine yeni rezervasyon yazılabilir.

**15 dakika kuralı (adım 6.2):** `durum == BEKLIYOR` ve `şimdi > baslangic + 15 dk` ise rezervasyon `SURESI_DOLDU` sayılır,
o saat tekrar boş görünür.

## `arizaBildirimleri/{bildirimId}` (adım 6.5)

| Alan | Tür | Açıklama |
|---|---|---|
| `camasirhaneId`, `makineId` | string | Hangi makine |
| `kullaniciId` | string | Bildiren |
| `aciklama` | string | |
| `fotografUrl` | string \| null | İsteğe bağlı fotoğraf |
| `tarih` | timestamp | |

---

## Güvenlik kuralları (planlanan)

| Koleksiyon | Okuma | Yazma |
|---|---|---|
| `kullanicilar/{uid}` | sadece kendisi | sadece kendisi |
| `camasirhaneler`, `makineler` | giriş yapmış herkes | makine durumu: sadece makineyi başlatan/bitiren kullanıcı (6.1'de kesinleşecek); ekleme/silme: sadece konsoldan |
| `rezervasyonlar` | giriş yapmış herkes (dolu saatleri görmek için) | oluşturma: kendi adına; iptal/güncelleme: sadece sahibi |
| `arizaBildirimleri` | — | giriş yapmış herkes ekleyebilir |

Kurallar ilgili adımlarda [`firebase/firestore.rules`](../firebase/firestore.rules) dosyasına eklenir.

## Koddaki karşılıkları

| Firestore | Kotlin | Dosya |
|---|---|---|
| `kullanicilar` | `Kullanici` | `model/Kullanici.kt`, `veri/KullaniciDeposu.kt` |
| `makineler` | `Makine`, `MakineTuru`, `MakineDurumu` | `model/Makine.kt`, `veri/MakineDeposu.kt` (3.3'te Firestore'a bağlanacak) |
| `rezervasyonlar` | `Rezervasyon` (4.1'de) | |
