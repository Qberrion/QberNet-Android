# QberNet Xray (experimental stack)

Новый стек QberNet Android, собранный с нуля вокруг **Xray-core**, по образцу
Happ и INCY:

- Xray-core через `AndroidLibXrayLite` (`libv2ray.aar`, v26.12.2);
- нативный TUN: `VpnService` отдаёт fd, Xray TUN inbound обрабатывает пакеты;
- Happ/INCY-совместимые routing-профили;
- импорт `vless://`, `vmess://`, `trojan://`, `ss://`, `socks://`, Xray JSON,
  подписок и deep links `happ://routing/...`, `incy://routing/...`;
- per-app split tunneling: Off / Exclude / Include;
- фрагментация TLS (`streamSettings.finalmask`) и Xray mux;
- счётчики трафика из Xray stats.

Это отдельный прототип в ветке `xray-stack`. Старый стек на `libbox`/sing-box
сохранён в `main`, теге `archive/singbox-stack-0.5.0` и архиве
`dist/QberNet-Android-0.5.0-source.zip`.

## Что уже проверено на эмуляторе

- импорт VLESS-профиля из подписки QberNet;
- подключение: TUN поднят, Xray-core стартовал, Chrome выходит через
  VLESS-сервер (публичный IP = IP сервера);
- Happ routing: правила `block` / `proxy` / `direct` попали в Xray config и
  трафик пошёл по ним;
- split tunneling `Include`: в VPN был только Chrome, остальные приложения
  шли напрямую;
- счётчики ↑/↓ отображаются;
- стабильность: ~177 MB PSS, без роста и native-крашей (в отличие от старого
  прокси-пинга).

## Архитектура

```
app/src/main/java/ru/qbernet/xray/
  MainActivity.kt        Compose UI: Home / Profiles / Routing / Settings
  XrayViewModel.kt       состояние, импорт, split tunneling, статистика
  XrayVpnService.kt      VpnService + TUN + foreground notification
  XrayEngine.kt          AndroidLibXrayLite, startLoop/stopLoop, stats
  XrayConfig.kt          TUN inbound + outbounds + routing + stats
  XrayLinks.kt           vless/vmess/trojan/ss/socks и Xray JSON
  HappRouting.kt         Happ/INCY routing + Xray routing JSON
  Model.kt               профили, настройки, EncryptedSharedPreferences
  Ui.kt                  карточки, поля, статусы
```

## Сборка

Нужны JDK 17, Android SDK 35 и NDK-совместимый AAR (уже содержит `.so`).

```powershell
cd W:\QberNet-Android-Xray
.\scripts\fetch-libv2ray.ps1
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`.
Пакет прототипа — `ru.qbernet.xray`, поэтому он ставится рядом со старым
`ru.qbernet.mobile`.

## Routing

Поддерживаются обе формы:

1. Happ/INCY JSON: `Name`, `GlobalProxy`, `RouteOrder`, `DomainStrategy`,
   `ProxySites`/`ProxyIp`, `DirectSites`/`DirectIp`, `BlockSites`/`BlockIp`.
2. Xray routing JSON: `rules` с `domain`/`ip`/`outboundTag`
   (`proxy`/`direct`/`block`).

Deep links: `happ://routing/onadd/<base64>`, `incy://routing/onadd/<base64>`,
`happ://routing/add/...`, `base64:...`, сырой JSON.

## Ограничения прототипа

- Пока нет кабинета QberNet (вход, баланс, платежи, HWID) — только профили и
  VPN. Это следующий шаг: перенести `ApiClient`/`SessionStore`/Account UI из
  старого стека, они не зависят от ядра.
- Нет QR-сканера, WARP, автообновления, boot receiver, QS tile, локализации.
- Kill switch — только системный Always-on VPN.
- Полный Xray JSON profile пока не редактируется в UI, но принимается при
  импорте (берётся первый proxy-outbound).
- Happ/INCY — закрытые/частично открытые приложения; их код не копировался.
  Взяты публичный формат routing, deep links и открытый Xray-core.

## Лицензии

- Xray-core — MPL-2.0.
- AndroidLibXrayLite — открытая обёртка, см. upstream.
- Подробности: `THIRD_PARTY_NOTICES.md`.
