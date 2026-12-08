# QberNet Mobile (Android)

Нативная Android-версия QberNet. Отдельный репозиторий и отдельный релизный
цикл; с Windows-клиентом общие только аккаунт, API и модели подписки.

VPN работает через `sing-box` (`libbox.aar`) и `VpnService`.

## Стек

- Kotlin 2.0, Jetpack Compose, Material 3.
- `libbox.aar` 1.12.25 (sing-box) — TUN, VLESS/VMess/Trojan/Hysteria2/TUIC/SS,
  WireGuard/WARP-эндпоинт.
- OkHttp + `org.json` — Bedolaga Cabinet API.
- SnakeYAML — импорт Clash/mihomo-профилей.
- EncryptedSharedPreferences — токены, HWID, настройки.
- Android `VpnService` + foreground service с типом `specialUse`.

## Структура

```
app/src/main/java/ru/qbernet/mobile/
  data/       API, модели, парсер подписки, кеш, логи
  vpn/        VpnService, PlatformInterface, PingUtil, SplitTunnel
  ui/         Compose-экраны и ViewModel
app/src/test/ unit-тесты парсера, split tunneling и ICMP-пинга
scripts/      fetch-libbox.ps1, release-android.ps1
```

## Возможности

- Вход по email/паролю в Cabinet.
- Загрузка подписки с `User-Agent: SFA/1.10.0` и HWID.
- Главная: умное подключение, сессия, трафик-кольцо, live-скорость,
  статистика, быстрые действия и поиск.
- Серверы: поиск, фильтры протоколов, избранное, сортировка, «лучший сервер»,
  ICMP/TCP/прокси-пинг и карточка сервера.
- Подписки: QberNet + внешние URL и локальные файлы в sing-box JSON,
  Clash/mihomo YAML, Xray JSON и списках ссылок; формат определяется
  автоматически и конвертируется в sing-box.
- Cloudflare WARP: авторегистрация, WARP+, прямой WireGuard и цепочка через
  выбранный VPN-сервер.
- Mux (smux/yamux/h2mux, padding) и фрагментация TLS; язык RU/EN.
- Подключение/отключение VPN, foreground-уведомление.
- Аккаунт: профиль, тариф, автоплатёж, баланс, пополнение с методом/опцией,
  история платежей с пагинацией, устройства/HWID, реферальный код.
- Диагностика: IP/страна/провайдер, IPv6-утечка, системные DNS, 5 проб пинга
  (min/avg/max/джиттер/потери), история сессий и share-отчёт.
- Настройки: новичок/эксперт, DNS-пресеты, MTU, IPv6, LAN bypass, ping method,
  TUN stack, strict route, RU-маршрутизация, bypass-домены/IP, лог-уровень,
  сброс, системный kill switch, обновления.
- Split tunneling / per-app proxy: «Выкл», «Исключить», «Только», выбор
  приложений с поиском.
- Логи приложения/ядра с уровнями, поиском, автоскроллом и экспортом.
- Командный поиск: страницы, действия и серверы.
- Проверка обновлений через GitHub Releases `Qberrion/QberNet-Android`.
- Сессия и пинг сохраняются при переключении экранов; пинг не переживает
  перезапуск приложения.

## Split tunneling

Режимы (`SplitMode`) и выбранные пакеты хранятся в `SessionStore` и
применяются в `QberNetVpnService.establishTun`:

| Режим | Поведение |
| --- | --- |
| `Off` | Все приложения через VPN |
| `Exclude` | Выбранные приложения идут напрямую, остальные через VPN |
| `Include` | Через VPN идут только выбранные приложения |

Правила:

- Сам `ru.qbernet.mobile` всегда остаётся вне туннеля (`Exclude`/`Off` —
  `addDisallowedApplication`, `Include` — не попадает в allow-list). Это
  гарантирует, что вход, подписка и баланс работают даже при сбое прокси.
- Android запрещает одновременно задавать allow-list и deny-list. Резолвер
  `SplitTunnel.resolve` всегда возвращает только один непустой список.
- `Include` с пустым выбором не превращается в глобальный VPN: в allow-list
  попадает только сам QberNet, остальные приложения не уходят в туннель.
- Список приложений строится через `PackageManager` + `QUERY_ALL_PACKAGES`.
  Приложения с launcher-иконкой показываются сразу, служебные — по
  переключателю «Показывать служебные».
- При изменении режима или набора приложений активный VPN автоматически
  перезапускается. То же происходит при смене MTU, DNS или IPv6.

## ICMP-пинг

`PingUtil.icmp` запускает:

```
/system/bin/ping -c 1 -n -W <seconds> <host>
```

и разбирает `time=<ms>` из вывода. Если бинарник недоступен или не ответил,
используется `InetAddress.isReachable`. Пинги выполняются параллельно с
ограничением конкурентности (8 процессов), чтобы не перегружать устройство.

## Пинг через прокси

`ProxyPinger` поднимает **одно** временное ядро sing-box со всеми outbound'ами
подписки, локальным mixed-inbound и Clash API. Для каждого сервера:

1. селектор переключается через `PUT /proxies/<selector>`;
2. через mixed-inbound выполняется SOCKS5 CONNECT к `cp.cloudflare.com:443`;
3. измеряется время ответа.

Одно ядро на всю пачку, а не отдельное ядро на сервер: это важно для Android,
где несколько одновременных ядер приводили к нехватке памяти. Метод работает и
при активном основном VPN, потому что сам QberNet всегда исключён из туннеля.
Результаты появляются в списке по мере проверки; недоступные ноды показывают
«—».

## WARP

`WarpClient` регистрирует бесплатное устройство в публичном API Cloudflare
(`/v0a2158/reg`), генерирует X25519-ключи (`Curve25519`, RFC 7748) и сохраняет
WireGuard-профиль в `WarpStore`. `WarpConfig` собирает конфиг sing-box с TUN и
`endpoints[type=wireguard]`.

- Прямой режим проверен: `cloudflare.com/cdn-cgi/trace` показывает `warp=on`.
- Цепочка «WARP через VPN-сервер» добавляет выбранный outbound как `chain` и
  ставит `endpoint.detour = chain`. Из-за особенностей sing-box 1.12
  WireGuard-эндпоинт с доменным адресом и detour не стартует, поэтому адрес
  эндпоинта резолвится в IP перед сборкой конфига.
- WARP использует отдельный `warp-cache.db`: общий `cache.db` открывается
  глобальным libbox setup и самим ядром, что в bbolt-сборке приводит к
  `panic: page already freed`.
- По умолчанию цепочка выключена; прямой WARP стабильнее, chain — экспериментальный.

## Mux и фрагментация

В экспертных настройках:

- `multiplex` добавляется каждому proxy-outbound, кроме Hysteria2, TUIC и
  WireGuard; протокол smux/yamux/h2mux, `max_streams`, `padding`;
- фрагментация включает `tls.fragment` и `tls.fragment_fallback_delay`;
- noise недоступен: он есть только в Xray-core, а Android использует sing-box.

## Импорт форматов

`ImportParser` принимает:

- sing-box JSON (как есть);
- Xray JSON: одиночный конфиг, массив конфигов или массив outbound-объектов;
- Clash/mihomo YAML с блоком `proxies:` (SnakeYAML, SafeConstructor);
- списки ссылок `vless://`, `vmess://`, `trojan://`, `ss://`, `hysteria2://`,
  `tuic://`, в том числе base64-wrapped.

Неподдерживаемые протоколы пропускаются; теги дедуплицируются. Результат
сохраняется как обычный sing-box JSON и проходит тот же путь, что подписка.

## Локализация

`Translator` загружает словарь ПК-версии (`assets/i18n/ru-en.json`) и
Android-оверлей (`assets/i18n/android-en.json`), плюс regex-паттерны для
чисел, дат и плюрализации. Compose-обёртка `components/Text` переводит строку
при рендере и читает язык из `LocalAppLanguage`, поэтому переключение RU/EN
мгновенно перерисовывает весь интерфейс.

## API-контракт

```
POST {cabinet}/cabinet/auth/email/login
GET  {cabinet}/cabinet/subscription
GET  {cabinet}/cabinet/balance
GET  {cabinet}/cabinet/balance/transactions?page=1&per_page=20
GET  {cabinet}/cabinet/balance/payment-methods
POST {cabinet}/cabinet/balance/topup
```

Подписка:

```
GET {subscription_url}
User-Agent: SFA/1.10.0
x-hwid: <стабильный UUID>
x-device-os: android
x-ver-os: <Build.VERSION.RELEASE>
x-device-model: <Build.MODEL>
```

HWID: `UUID.nameUUIDFromBytes("qbernet:" + ANDROID_ID)`; при отсутствии
`ANDROID_ID` — случайный UUID, сохранённый в prefs.

## Сборка

Требования: JDK 17, Android SDK 35, build-tools 35.0.0, Gradle 8.13.

```powershell
cd W:\QberNet-Android
.\scripts\fetch-libbox.ps1

$env:JAVA_HOME = "W:\android-tools\jdk\jdk-17.0.21.1+2"
$env:ANDROID_HOME = "W:\android-tools\android-sdk"

.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleRelease
```

APK:

- debug: `app/build/outputs/apk/debug/app-debug.apk`
- release: `app/build/outputs/apk/release/app-release.apk`

Release подписывается ключом `.secrets/qbernet-mobile.jks` (alias `qbernet`),
пароль — `.secrets/mobile-keystore-password.txt` или
`QBERNET_MOBILE_KEYSTORE_PASSWORD`. Путь к keystore можно переопределить
переменной `QBERNET_MOBILE_KEYSTORE`. Оба файла в git не попадают. Если ключа
нет, release собирается debug-подписью (только для локальной проверки).

## Релиз и обновления

Android обновляется независимо от Windows. Параллельный выпуск нужен только
тогда, когда новая функция затрагивает обе платформы (например, изменение
API или формата подписки).

1. Обновить `versionCode` и `versionName` в `app/build.gradle.kts`.
2. Запустить:

   ```powershell
   .\scripts\release-android.ps1 -Version X.Y.Z
   ```

3. Скрипт соберёт APK, создаст `dist/QberNet-Android-X.Y.Z.apk` и
   `dist/android-latest.json`, опубликует их в GitHub Release `vX.Y.Z`
   репозитория `Qberrion/QberNet-Android` и скопирует APK на рабочий стол.
4. Приложение проверяет обновления через
   `https://api.github.com/repos/Qberrion/QberNet-Android/releases/latest`
   и открывает ссылку на `.apk`.

## Ограничения

- Zapret/Zapret2 — Windows-only, в Android-версии их нет.
- ICMP-пинг зависит от системного `/system/bin/ping`; если он недоступен,
  используется `InetAddress.isReachable`, и значение может быть менее точным.
- BRIDGE-серверы показываются после обычных: на части сетей они не работают
  с libbox 1.12.x, обычные локации работают.
- Noise-транспорт есть только в Xray-core; в Android доступна фрагментация TLS.
- WARP chain зависит от UDP-over-proxy и может быть медленным; по умолчанию
  выключен.
- Английская локализация покрывает интерфейс и основные сообщения.
- Для сборки нужен Android SDK; на машине без SDK APK не соберётся.
