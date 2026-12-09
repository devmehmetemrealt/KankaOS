# Kanka OS

Galaxy S10e için özel launcher tabanlı "OS". Kendi uygulamaları (Telefon, Notlar, Hesap, Terminal, Ayarlar)
ile gelir, normal sistem uygulamaları yerinde durur ve uygulama çekmecesinden açılır.

## Derleme
GitHub'a push et → Actions sekmesi → "Build APK" → Artifacts → `KankaOS-apk`.

Repo kökünde `settings.gradle.kts`, `app/` ve `.github/` görünmeli (zip'in içindeki `KankaOS` klasörünün *içeriğini* yükle).

## Özellikler (v0.2)
- İlk açılışta One UI tarzı kurulum sihirbazı (karşılama, koşullar, izinler, kişiselleştirme, varsayılanlar, root)
- Ana ekran: saat, selamlama, dock; yukarı kaydırınca parmağı takip eden animasyonlu uygulama çekmecesi
- Vektör simgeler (gradyanlı uygulama kutucukları), basma/yaylanma animasyonları, ekran geçişleri
- Telefon: kendi tuş takımı, son aramalar ve rehber; aramayı doğrudan başlatır (sistemin çevirici uygulaması açılmaz)
- Kanka OS varsayılan telefon uygulaması yapılırsa gelen/giden arama ekranı da Kanka OS'un kendisi olur
- Notlar, Hesap Makinesi (parantezli), Terminal (cd/geçmiş/hızlı komutlar), Ayarlar (vurgu rengi, roller, root)

## Kurulum
APK'yı telefona at, kur, Ayarlar → Uygulamalar → Varsayılan uygulamalar → Ana ekran uygulaması → Kanka OS.

## Yeni uygulama ekleme
1. `XxxActivity.kt` yaz (`BaseActivity`'ten türet, `screen("Başlık", view)` çağır).
2. `AndroidManifest.xml`'e activity ekle.
3. `Apps.kt` içindeki `builtIn` listesine bir satır ekle.
