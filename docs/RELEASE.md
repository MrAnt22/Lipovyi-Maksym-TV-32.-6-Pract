# Підготовка BatteryStorage до релізу (практична №27)

## 1. Версіонування
`app/build.gradle.kts → defaultConfig`:

| Поле | Значення | Призначення |
|---|---|---|
| `versionCode` | 6 | ціле число, Google Play приймає лише більше за попереднє |
| `versionName` | 1.6.0 | версія, яку бачить користувач (`-demo` додається для flavor demo) |
| `minSdk` / `targetSdk` | 24 / 37 | Android 7.0+; target відповідає актуальним вимогам Play |

## 2. Ключ підпису
Release-збірка підписується власним ключем (debug-ключ Google Play не приймає).

```bash
keytool -genkeypair -v -keystore keystore/batterystorage-release.jks -storetype PKCS12 \
        -alias batterystorage -keyalg RSA -keysize 2048 -validity 10000
keytool -list -v -keystore keystore/batterystorage-release.jks   # SHA-256 відбиток
```

Паролі та шлях записано в `keystore.properties` (шаблон — `keystore.properties.example`).
Файли `keystore.properties` і `*.jks` додано в `.gitignore`: секрети не потрапляють у репозиторій.
Gradle читає їх у `signingConfigs.release`; якщо файлу немає, release-збірка створюється непідписаною.

> Навчальний ключ має паролі з `keystore.properties`. Для реальної публікації створіть
> окремий ключ, зберігайте його резервну копію та увімкніть **Play App Signing**:
> тоді ваш ключ стає ключем завантаження (upload key), а Google підписує APK для користувачів.

## 3. Оптимізація та захист від зворотного проєктування
`buildTypes.release`:
* `isMinifyEnabled = true` — R8 видаляє невикористаний код, оптимізує та обфускує імена;
* `isShrinkResources = true` — видаляє невикористані ресурси;
* `proguard-android-optimize.txt` + `app/proguard-rules.pro` — правила keep.

Що захищено правилами: DTO для Gson (`network`, `rgr.data.remote`, `practice6.files.*Dto`,
`MediaItem`, enum-и `MediaKind`/`StationStatus`), атрибути `Signature`/анотації для рефлексії,
MPAndroidChart. Виклики `Log.d/v` у release вирізаються.
Таблиця відповідностей імен — `app/build/outputs/mapping/<variant>/mapping.txt`
(потрібна для розшифрування стектрейсів; завантажується в Play Console разом із AAB).

Результат на цій збірці: `app-demo-release.apk` ≈ 2,6 МБ проти ≈ 16,2 МБ debug-APK
(див. таблицю в звіті); клас `CsvCodec` у рантаймі має ім’я на кшталт `h60`.

## 4. Build flavors
| flavor | applicationId | меню демонстрацій | назва |
|---|---|---|---|
| `demo` | `com.example.batterystorage.demo` | так (`BuildConfig.SHOW_DEMOS = true`) | BatteryStorage Demo |
| `prod` | `com.example.batterystorage` | ні | BatteryStorage |

Обидва варіанти можна встановити на один пристрій одночасно.

## 5. Збірка
```bash
./gradlew assembleDemoRelease    # APK для тестових пристроїв: app/build/outputs/apk/demo/release/
./gradlew bundleProdRelease      # AAB для Google Play:       app/build/outputs/bundle/prodRelease/
apksigner verify --print-certs app/build/outputs/apk/demo/release/app-demo-release.apk
adb install -r app/build/outputs/apk/demo/release/app-demo-release.apk
```

## 6. Перевірка після R8
1. Встановити `app-demo-release.apk` на емулятор (API 24, API 34+) і фізичний пристрій.
2. Меню → «№27 Збірка та реліз» → вкладка «Просунутий» → **Запустити перевірку**:
   CSV/JSON (Gson після обфускації), індекс медіа, генерація PDF, FileProvider, DataStore,
   моніторинг ресурсів і сенсори. Очікується «Пройдено 9 з 9».
3. Вкладка «Середній»: «Ім’я класу змінене — код обфускований», мініфікація увімкнена.
4. Пройти ключові сценарії вручну: додати запис CSV/JSON, імпорт фото й PDF, PDF-звіт, тема.
5. Інструментальні тести: `./gradlew connectedDemoDebugAndroidTest`.

## 7. Публікація в Google Play
1. Play Console → «Створити застосунок»: назва, мова за замовчуванням (українська), безкоштовний.
2. **Store listing** — тексти з `release/store/uk-UA/`, іконка 512×512 і feature graphic 1024×500
   з `release/store/`, мінімум 2 скріншоти телефону (`release/store/screenshots/`).
3. **App content**: політика конфіденційності (дані лише локально на пристрої), Data safety
   (дані не збираються й не передаються), вікова категорія (анкета IARC), цільова аудиторія 18+.
4. **Testing → Internal testing**: завантажити `app-prod-release.aab`, додати тестувальників
   (до 100 осіб, без перевірки Google) → Closed testing (обрані групи) → Open testing (будь-хто за посиланням)
   → Production (поетапне розгортання, напр. 20 % користувачів).
5. Для кожного оновлення збільшувати `versionCode` і додавати опис змін (`changelogs/6.txt`).
