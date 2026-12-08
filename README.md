# Kanka OS

Galaxy S10e için özel launcher tabanlı "OS". Kendi uygulamaları (Telefon, Notlar, Hesap, Terminal, Ayarlar)
ile gelir, normal sistem uygulamaları yerinde durur ve uygulama çekmecesinden açılır.

## Derleme
GitHub'a push et → Actions sekmesi → "Build APK" → Artifacts → `KankaOS-apk`.

Repo kökünde `settings.gradle.kts`, `app/` ve `.github/` görünmeli (zip'in içindeki `KankaOS` klasörünün *içeriğini* yükle).

## Kurulum
APK'yı telefona at, kur, Ayarlar → Uygulamalar → Varsayılan uygulamalar → Ana ekran uygulaması → Kanka OS.

## Yeni uygulama ekleme
1. `XxxActivity.kt` yaz (`BaseActivity`'ten türet, `screen("Başlık", view)` çağır).
2. `AndroidManifest.xml`'e activity ekle.
3. `Apps.kt` içindeki `builtIn` listesine bir satır ekle.
