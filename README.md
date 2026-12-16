# QuickScan

Полноэкранный сканер QR-кодов и штрихкодов в стиле Material 3 (Dynamic Color) на Kotlin.

## Основные возможности
- **Полноэкранная камера** на `CameraX` (`LifecycleCameraController`) + **ML Kit Barcode Scanning** с мгновенным поиском и **стоп-кадром** в момент распознавания.
- **Динамическая рамка** (`ScannerOverlay`), которая быстро сужается под реальные границы распознанного кода (`COORDINATE_SYSTEM_VIEW_REFERENCED`).
- **Выбор из нескольких кодов точками** — если на фото из галереи или в кадре камеры найдено 2 и более кода, каждый отмечается точкой для выбора по нажатию.
- **Фонарик** (по умолчанию выключен, с автоматическим сбросом при сворачивании).
- **Распознавание из галереи** через системный Android Photo Picker (без лишних разрешений).
- **Material 3 Bottom Sheet** с предпросмотром сгенерированного кода (`ZXing`), текстом и действиями: **Копировать**, **Поделиться**, **Сохранить картинку** (PNG в галерею с подписью снизу) и **Открыть** (для ссылок, телефонов, почты и геокоординат).
- **Material You** — динамические цвета из обоев на Android 12+ и адаптивная иконка.

## Сборка и релизы на GitHub Actions

### 1. Настройка GitHub Secrets для подписи APK
Для сборки подписанных релизных APK (`arm64-v8a`, `armeabi-v7a`, `universal`) добавьте в **Settings → Secrets and variables → Actions** следующие секреты:

- `KEYSTORE_BASE64` — ваш `.jks` keystore, закодированный в base64:
  ```bash
  keytool -genkey -v -keystore release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias quickscan
  base64 -w 0 release.jks   # на macOS: base64 -i release.jks | tr -d '\n'
  ```
- `KEYSTORE_PASSWORD` — пароль от keystore
- `KEY_ALIAS` — alias ключа (например, `quickscan`)
- `KEY_PASSWORD` — пароль ключа

### 2. Выпуск новой версии по тегу
```bash
git tag v1.0.0
git push origin v1.0.0
```
Workflow автоматически:
1. Подставит `versionName` из тега (`1.0.0`) и монотонный `versionCode`.
2. Соберёт 3 подписанных APK: `arm64-v8a` (`armv8`), `armeabi-v7a` (`armv7`) и `universal`.
3. Создаст GitHub Release с тегом `v1.0.0` и прикрепит все 3 `.apk`.

### 3. Пересборка с той же версией
Если нужно выпустить фикс под тем же тегом:
```bash
git tag -f v1.0.0
git push -f origin v1.0.0
```
Workflow обнаружит существующий релиз `v1.0.0`, перезапишет все 3 `.apk` (`--clobber`) и добавит в описание релиза пометку об обновлении с временем, хешем коммита и новым `versionCode`.
