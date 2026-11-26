# Çalışma Düzeni

İki kişi aynı depoda çalışıyoruz. **İş bölümü yok:** tüm işler [YOL_HARITASI.md](YOL_HARITASI.md) dosyasında tek sıra halinde duruyor. Kim müsaitse "Sıradaki adım"dan devam eder, hiçbir adım atlanmaz. Biri müsait değilse diğeri kaldığı yerden sürdürebilsin, kimse kimsenin işini ezmesin diye şu kurallara uyuyoruz.

## Devralma kuralı

1. Başlamadan önce `git pull` yap ve [YOL_HARITASI.md](YOL_HARITASI.md) dosyasındaki **"Sıradaki adım"** satırına bak.
2. Adımı bitirince kutusunu `[x]` yap, yanına adını ve tarihi yaz, "Sıradaki adım" satırını bir sonrakine güncelle.
3. Yarıda bırakıyorsan adımın altına **"nerede kaldım"** notu yaz.
4. Her durumda commit'le ve **push'la**. Push edilmeyen iş diğer kişiye görünmez.

## Temel kural: `main`'e doğrudan yazmıyoruz

`main` her zaman çalışan sürümdür. Her iş kendi dalında (branch) yapılır, Pull Request (PR) ile `main`'e girer.

## Bir işe başlarken

```powershell
git checkout main
git pull
git checkout -b ozellik/rezervasyon-ekrani
```

Dal adları:

- `ozellik/...` — yeni özellik (ör. `ozellik/qr-okutma`)
- `duzeltme/...` — hata düzeltme (ör. `duzeltme/bildirim-gelmiyor`)
- `belge/...` — rapor, README vb.

## Çalışırken

Küçük ve sık commit atın, mesajı ne yaptığını anlatsın:

```powershell
git add .
git commit -m "Rezervasyon ekranına saat seçimi eklendi"
git push -u origin ozellik/rezervasyon-ekrani
```

Gün sonunda yarım kalan işi de **push'layın**: diğer kişi devralabilsin.

## İşi bitirince

1. GitHub'da dal için **Pull Request** açın, kısaca ne yaptığınızı yazın.
2. Diğer kişi PR'a bakar, yorum yapar ya da onaylar.
3. Diğer kişi o gün doluysa ve iş acilse kendiniz birleştirebilirsiniz (merge); ama PR'da not bırakın, sonra baksın.
4. Birleştirilen dal silinir.

## Birbirinin işini devralmak

Arkadaşın yarım bıraktığı dala geçmek için:

```powershell
git fetch
git checkout ozellik/rezervasyon-ekrani
git pull
```

Devraldığınızı GitHub'daki ilgili Issue'ya ya da PR'a yazın ki aynı anda ikiniz birden çalışmayın.

## İş takibi: GitHub Issues

- Yapılacak her iş bir **Issue** olur (ör. "Makine listesini Firebase'den çek").
- Üstlenen kişi kendini **Assignee** yapar.
- Commit/PR mesajında `#12` yazarak issue'ya bağlayın; PR açıklamasına `Closes #12` yazarsanız birleşince issue kapanır.
- İsterseniz Projects sekmesinden "Yapılacak / Yapılıyor / Bitti" panosu açılabilir.

## Çakışma (conflict) olursa

Kendi dalınızdayken `main`'deki yenilikleri alın:

```powershell
git checkout ozellik/benim-dalim
git pull origin main
```

Çakışan dosyalarda `<<<<<<<` işaretli yerleri düzeltin, sonra `git add` ve `git commit`. Emin değilseniz diğer kişiye sorun.

## Yapay zekâ kullanımı

Yönerge gereği raporda yapay zekâyı nerede kullandığımızı yazmamız gerekiyor. Yapay zekâ ile üretilen her şeyi PR açıklamasında belirtin (ör. "Arayüz tasarımı Claude ile hazırlandı, renkleri ben değiştirdim"). Rapor yazılırken buradan toplanacak.
