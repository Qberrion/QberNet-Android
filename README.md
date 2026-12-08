# QberNet Android

Нативный Android-клиент QberNet — отдельный репозиторий. Использует тот же
аккаунт, API и подписку Bedolaga/Remnawave, что и кабинет QberNet, но
собирается и выпускается **независимо от Windows-версии**.

- Android releases: https://github.com/Qberrion/QberNet-Android/releases
- Windows-клиент: https://github.com/Qberrion/QberNet

## Возможности

- Вход по email/паролю в Cabinet.
- Загрузка подписки с `User-Agent: SFA/1.10.0` и стабильным HWID.
- Главная: умное подключение, текущая сессия, трафик-кольцо, live-скорость,
  статистика скачанного/отправленного, быстрые действия.
- Серверы: поиск, фильтры по протоколам, избранное, сортировка, «лучший сервер»,
  ICMP/TCP/прокси-пинг, карточка сервера с копированием хоста.
- Пинг через прокси: одно временное ядро sing-box, переключение сервера через
  локальный Clash API и SOCKS5-проба через выбранный сервер.
- Подписки: QberNet + внешние URL и локальные файлы в форматах sing-box JSON,
  Clash/mihomo YAML, Xray JSON и списки vless/vmess/trojan/ss/hysteria2/tuic —
  формат определяется автоматически и конвертируется в sing-box.
- Cloudflare WARP: автоматическая регистрация, WARP+ лицензия, подключение через
  WireGuard и опциональная цепочка «сначала VPN-сервер, затем WARP».
- Mux (smux/yamux/h2mux с padding) и фрагментация TLS для обхода DPI; RU/EN
  переключение интерфейса.
- VPN через `sing-box` (`libbox.aar`) и Android `VpnService`.
- Per-app split tunneling: режимы «Выкл», «Исключить», «Только» и выбор
  приложений с поиском.
- Аккаунт: профиль, баланс, тариф, автоплатёж, пополнение с выбором метода и
  опций, история платежей с пагинацией, устройства/HWID, реферальный код.
- Диагностика: публичный IP, страна/провайдер, IPv6-утечка, системные DNS,
  5 проб пинга (min/avg/max/джиттер/потери), история сессий, отчёт в share.
- Логи: приложение/ядро, уровни DEBUG/INFO/WARN/ERROR, поиск, автоскролл.
- Настройки: язык RU/EN, новичок/эксперт, DNS-пресеты, MTU, IPv6, LAN bypass,
  ping method, TUN stack, strict route, mux, фрагментация TLS, маршрутизация
  RU-напрямую, bypass-домены/IP, лог, сброс, системный kill switch,
  проверка обновлений.
- Командный поиск: страницы, действия и серверы.
- Проверка обновлений через GitHub Releases этого репозитория.

## Split tunneling

| Режим | Поведение |
| --- | --- |
| `Off` | Все приложения через VPN |
| `Exclude` | Выбранные приложения идут напрямую, остальные через VPN |
| `Include` | Через VPN идут только выбранные приложения |

Сам `ru.qbernet.mobile` всегда остаётся вне туннеля, чтобы вход, подписка и
баланс работали даже при сбое прокси. При смене режима, набора приложений,
MTU, DNS или IPv6 активный VPN автоматически перезапускается.

## Стек

- Kotlin 2.0, Jetpack Compose, Material 3.
- `libbox.aar` 1.12.25 (sing-box) — TUN, VLESS/VMess/Trojan/Hysteria2/TUIC/SS,
  WireGuard/WARP-эндпоинт.
- OkHttp + `org.json` — Bedolaga Cabinet API.
- SnakeYAML — импорт Clash/mihomo-профилей.
- EncryptedSharedPreferences — токены, HWID, настройки.
- Android `VpnService` + foreground service с типом `specialUse`.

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
переменной `QBERNET_MOBILE_KEYSTORE`. Секреты в git не попадают.

## Релиз

```powershell
.\scripts\release-android.ps1 -Version 0.5.0
```

Скрипт собирает APK, кладёт его в `dist/`, считает SHA-256, создаёт/обновляет
GitHub Release `v<version>` в `Qberrion/QberNet-Android` и копирует APK на
рабочий стол. Windows-версия при этом не затрагивается.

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

## Ограничения

- Zapret/Zapret2 — Windows-only, в Android-версии их нет.
- ICMP-пинг зависит от системного `/system/bin/ping`; если он недоступен,
  используется `InetAddress.isReachable`, и значение может быть менее точным.
- BRIDGE-серверы показываются после обычных: на части сетей они не работают
  с libbox 1.12.x, обычные локации работают.
- Noise/noise-транспорт есть только в Xray-core; в Android-сборке вместо него
  доступна фрагментация TLS.
- WARP через VPN-сервер (chain) зависит от UDP-over-proxy и может быть
  медленнее прямого WARP; по умолчанию цепочка выключена.
- Английская локализация покрывает интерфейс и основные сообщения; часть
  длинных пояснений может оставаться на русском.

Подробности: [`docs/MOBILE.md`](docs/MOBILE.md).
