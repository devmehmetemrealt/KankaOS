# Kanka OS (v0.2, çok modüllü)

Galaxy S10e / Android 12 için One UI esinli launcher + ona bağlı birinci taraf sistem uygulamaları.

## Modüller
```
:app                     Hilt kökü, manifest birleştirme, ikon
:core:model              Saf veri sınıfları (AppEntry, CallUi, KeyboardPrefs…)
:core:common             Roller, izinler, Nav (modüller arası intent), root yardımcıları, bildirim kanalları
:core:designsystem       Tema (Material You), şekiller, One UI tarzı bileşenler
:core:data               DataStore ayarları, Room (notlar), ContactsRepository, BackupManager
:feature:launcher        Ana ekran, dock, çekmece, klasör, widget host, rozet, LauncherApps
:feature:dialer          Çevirici, InCallService, arama ekranları, arama engelleme
:feature:keyboard        InputMethodService (Compose), TR Q/F + EN, emoji, pano, tek el
:feature:settings        Kanka Ayarlar + kurulum sihirbazı + yedek
:feature:contacts        Kişiler
:feature:notes           Notlar + "Hızlı Not" widget'ı
:feature:messages        SMS (ROLE_SMS bileşenleri dahil, MMS yok)
```
Bağımlılık yönü: `app → feature → core`. Feature'lar birbirini görmez; geçişler `Nav` ile explicit intent.

## Derleme
GitHub'a yükle → Actions → "Build APK" → Artifacts → `KankaOS-apk`.
Sabit imza kullanılır (`app/kanka.jks`), güncellemeler üstüne kurulur. Repo'yu **private** tut.

## İlk kurulum (telefonda)
1. APK'yı kur → **Kanka Ayarlar → Kurulum sihirbazı**.
2. İzinler → Roller (Ana ekran, Telefon, Arama engelleme, SMS) → Klavyeyi etkinleştir/seç.
3. Root varsa "Rolleri ve klavyeyi root ile ata" onay ekranlarını atlar.
4. **Geri dönüş:** Sistem → Varsayılan uygulamalar'dan stok Telefon / Mesajlar / Ana ekran'ı seçebilirsin.
   Telefon rolünü vermeden önce stok çeviriciyi bir yere not et, M5 test edilene kadar.

## Doğrulama listesi
| Aşama | Test |
|---|---|
| M2 | Uygulama kur/kaldır → çekmece anında güncellenir. Uzun bas → kısayol/menü. |
| M3 | Roller verilince/geri alınınca sihirbaz durumu doğru. |
| M4 | Tuş takımı + T9, son aramalar filtreleri, ara. |
| M5 | Kilitliyken gelen arama, yanıtla/reddet/SMS ile reddet, hoparlör/BT, bekletme, DTMF. |
| M6-7 | Mesaj, URL, e-posta, parola, sayısal alanlarda doğru düzen; parolada öneri/pano yok. |
| M8 | Ayar değişince launcher/klavye anında tepki verir; yedek al/geri yükle. |
| M9 | Kişi ekle/düzenle/sil; Notlar widget'ı ana ekranda güncellenir. |
| M10 | Engellenen numara aranınca düşer (ROLE_CALL_SCREENING gerekir). |

## Bilinen sınırlar
- Durum çubuğu, kilit ekranı, hızlı ayarlar, sistem hareketleri değiştirilemez.
- MMS yok. Acil çağrılar ve Samsung'a özel arama arayüzleri (VoLTE/Wi‑Fi çağrı UI'ı) erişilemez.
- Uygulama kısayolları (uzun basma) yalnızca varsayılan ana ekran iken döner.
- Widget'lar yedeğe dahil değildir.
