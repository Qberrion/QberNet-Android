# Third-party notices

QberNet Android bundles the following components. The corresponding license
texts are available in the upstream repositories.

## sing-box / libbox

- Project: https://github.com/SagerNet/sing-box
- AAR build: https://github.com/aminnima2/najdivpn-libbox-build/releases/tag/libbox-1.12.25
- License: GPL-3.0
- Role: embedded sing-box engine (`libbox.aar`) for TUN,
  VLESS/VMess/Trojan/Shadowsocks/Hysteria2/TUIC/WireGuard.
- The AAR is downloaded by `scripts/fetch-libbox.ps1` and is not committed to
  git.

## OkHttp

- Project: https://github.com/square/okhttp
- License: Apache-2.0
- Role: HTTP client for the Bedolaga Cabinet API and subscription download.

## AndroidX / Jetpack Compose

- Project: https://github.com/androidx/androidx
- License: Apache-2.0
- Role: UI, lifecycle, navigation, security-crypto.

## Kotlin

- Project: https://github.com/JetBrains/kotlin
- License: Apache-2.0
- Role: application language and coroutines runtime.

## SnakeYAML

- Project: https://bitbucket.org/snakeyaml/snakeyaml
- License: Apache-2.0
- Role: parsing Clash/mihomo YAML profiles on import.

## org.json

- Project: https://github.com/douglascrockford/JSON-java
- License: JSON License (used for unit tests only)
