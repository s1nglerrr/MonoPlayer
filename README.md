# Mono Player

Минималистичный чёрно-белый музыкальный плеер для Android 13+ (Kotlin, Jetpack Compose, Media3).

**Автор:** [s1nglerrR](https://github.com/s1nglerrR)

## Запуск
1. Android Studio (Ladybug 2024.2+ или новее) → File → Open → папка `MonoPlayer`.
2. Дождаться Gradle Sync (JDK 17 — встроенный в Android Studio подойдёт).
3. Запустить на устройстве или эмуляторе с Android 13+ и музыкой в папке Music.

## Что внутри
- `data/` — MediaStore-сканер, репозиторий, чтение метаданных, DataStore-настройки
- `player/` — `PlaybackService` (Media3, фон + уведомление) и `PlayerController`
- `ui/` — лента, поиск, сортировка, мини-плеер, карточка трека, темп/питч, тема

## Сборка релиза
1. Создать keystore (один раз):
   `keytool -genkeypair -v -keystore monoplayer-release.keystore -alias monoplayer -keyalg RSA -keysize 2048 -validity 10000`
2. Создать `keystore.properties` в корне (не коммитить!):
   ```properties
   storeFile=D:/PROJECTS/ANDROID/MonoPlayer/monoplayer-release.keystore
   storePassword=ПАРОЛЬ_ХРАНИЛИЩА
   keyAlias=monoplayer
   keyPassword=ПАРОЛЬ_КЛЮЧА
   ```
3. `.\gradlew assembleRelease` — APK появится в `app/build/outputs/apk/release/`.

## Лицензия
Проект распространяется «как есть».
