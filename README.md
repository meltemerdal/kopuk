# Köpük — Yurt Çamaşırhane Uygulaması

Atatürk Üniversitesi Bilgisayar Mühendisliği · Mobil Programlama dersi dönem projesi (2026-2027 Güz).

Yurtta kalan öğrencilerin çamaşır ve kurutma makinelerinin durumunu anlık görmesini, sıra ayırmasını ve yıkama bitince bildirim almasını sağlayan mobil uygulama.

- **Sunum / teslim:** 24.12.2026 Perşembe, 09:00-12:00, E6 dersliği
- **Yönerge:** [docs/Mobil Programlama-Proje-2026-2027.pdf](docs/Mobil%20Programlama-Proje-2026-2027.pdf)
- **Arayüz tasarımı:** [tasarim/](tasarim/) (Giriş, Ana Sayfa, Rezervasyon, Aktif Yıkama)
- **Nerede kaldık / sıradaki adım:** [YOL_HARITASI.md](YOL_HARITASI.md)

## Klasörler

| Klasör | İçerik |
|---|---|
| `docs/` | Yönerge, rapor taslağı, notlar |
| `tasarim/` | Arayüz tasarım dosyaları |
| `android/` | Android uygulaması (Kotlin + XML layout). Android Studio'da **bu klasörü** açın. |

## Teknolojiler

- **Dil:** Kotlin · **Arayüz:** XML layout + ViewBinding + Material 3
- **Veri:** Şimdilik örnek veri (`veri/MakineDeposu.kt`), sonra Firebase Firestore
- **Cihaz özellikleri (planlanan):** Kamera (QR okutma), bildirim (yıkama bitince)

## Uygulama kod yapısı

```
android/app/src/main/
├─ java/com/kopuk/app/
│  ├─ GirisActivity.kt         Giriş ekranı (uygulama buradan açılır)
│  ├─ MainActivity.kt          Ana sayfa: makine listesi, filtre, alt menü
│  ├─ MakineAdapter.kt         Makine kartlarını listeye bağlar
│  ├─ RezervasyonActivity.kt   Program / gün / saat seçimi
│  ├─ AktifYikamaActivity.kt   Geri sayım, adımlar, bildirim anahtarı
│  ├─ Yardimcilar.kt           Ortak küçük fonksiyonlar
│  ├─ model/Makine.kt          Makine veri sınıfı ve durumları
│  └─ veri/MakineDeposu.kt     Veri kaynağı (Firebase buraya bağlanacak)
└─ res/
   ├─ layout/                  Ekranların XML tasarımları
   ├─ drawable/                İkonlar ve arka planlar
   └─ values/                  Renkler, yazılar (strings.xml), tema
```

## Ekip

| Üye | GitHub |
|---|---|
| Meltem Erdal | @meltemerdal |
| Doğukan Kaya | @dogucnky |

İş bölümü yok; adımları sırayla, kim müsaitse o ilerletiyor. Kimin hangi adımı yaptığı [YOL_HARITASI.md](YOL_HARITASI.md) dosyasında ve commit geçmişinde yazıyor.

Birlikte nasıl çalıştığımız: [CALISMA_DUZENI.md](CALISMA_DUZENI.md)
