# Third-party notices

## Xray-core

- Project: https://github.com/XTLS/Xray-core
- License: MPL-2.0
- Role: proxy engine (VLESS/VMess/Trojan/Shadowsocks/SOCKS, TLS/REALITY,
  gRPC/WS/HTTPUpgrade/XHTTP, routing, TUN).

## AndroidLibXrayLite

- Project: https://github.com/2dust/AndroidLibXrayLite
- License: see upstream repository
- Role: Android AAR wrapper (`libv2ray.aar`) around Xray-core, including the TUN
  fd bridge and traffic counters. The AAR is downloaded by
  `scripts/fetch-libv2ray.ps1` and is not committed to git.

## AndroidX / Jetpack Compose

- Project: https://github.com/androidx/androidx
- License: Apache-2.0
- Role: UI, lifecycle, security-crypto.

## OkHttp

- Project: https://github.com/square/okhttp
- License: Apache-2.0
- Role: subscription downloads.

## Happ / INCY

Happ and INCY are third-party clients; their application code is not bundled or
copied. This project implements the public Happ/INCY routing profile format and
deep-link schemes for interoperability, and uses the open-source Xray-core that
those clients also build upon.
