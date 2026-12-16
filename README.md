# Vĩ Lương Screen Translator (Android Native Kotlin)

- **Package name:** `com.viluong.screentranslator`
- **Target:** Android 8.0+ (`minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`)
- **UI:** Jetpack Compose + Material 3
- **OCR / Language ID / Translation:** Google ML Kit On-Device (100% offline sau khi tải mô hình)

## Build APK Debug
```bash
gradle assembleDebug
```

## Tạo Keystore & Build APK Release
```bash
keytool -genkey -v -keystore release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias viluong_release
cp keystore.properties.example keystore.properties
gradle assembleRelease
```
Không commit `release.jks` hoặc `keystore.properties` lên Git.
