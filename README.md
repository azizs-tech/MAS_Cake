# MAS Cake для Android

Клиент кондитерской для покупателей и администраторов. Обе сборки используют `https://2.26.125.3/` из `app/build.gradle.kts`. Клиент проверяет сертификат системными средствами и не переходит по перенаправлениям. Запуск локального сервера не требуется.

## Сборка и тестирование

Укажите путь к Android SDK в `local.properties`. В macOS можно использовать JBR Android Studio.

```sh
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
sh gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintRelease :app:assembleRelease
```

Gradle создаёт неподписанный release. Укажите путь к исходному хранилищу через переменную окружения `MASCAKE_KEYSTORE`. Команды из Android SDK Build Tools запрашивают пароль интерактивно.

```sh
apksigner sign --ks "$MASCAKE_KEYSTORE" --ks-key-alias app_release \
  --out MAS-Cake-release.apk app/build/outputs/apk/release/app-release-unsigned.apk
apksigner verify --verbose --print-certs MAS-Cake-release.apk
zipalign -c -P 16 4 MAS-Cake-release.apk
```

Сравните SHA-256 сертификата с прежним релизом перед распространением. Для проверки обновления устанавливайте APK поверх версии с тем же сертификатом.

```sh
adb shell setprop log.tag.MasHttp DEBUG
adb install -r MAS-Cake-release.apk
adb shell am start -n com.example.mas_cake1/.MainActivity
adb logcat -s MasHttp:D
```

Диагностика по умолчанию выключена. Она показывает метод, адрес, параметры пагинации, наличие ключа идемпотентности и статус без содержимого запросов и ответов. После проверки выполните `adb shell setprop log.tag.MasHttp INFO`.

## Работа с сервером

- [Контракт 1.1](docs/API_CONTRACT.md) и [OpenAPI](docs/api/openapi.json) описывают авторизацию, профиль, каталог, фотографии и администрирование.
- Роль ADMIN назначает сервер. Регистрация в приложении доступна покупателям. Гости могут смотреть каталог.
- Выбор времени работает по Москве. После расчёта заказа сервер возвращает сумму и идентификатор расчёта. Оформление требует подтверждения покупателя.
- При неясном результате отправки заказа или добавления товара нужно проверить сохранённую попытку. Новый ключ для неё не создаётся.
- Перед модерацией требуются опубликованная политика конфиденциальности и возможность самостоятельного удаления аккаунта. В контракте 1.1 нет операции удаления аккаунта.
