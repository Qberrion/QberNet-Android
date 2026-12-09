package ru.qbernet.mobile.i18n

import android.content.Context
import org.json.JSONObject
import ru.qbernet.mobile.data.AppLanguage

/**
 * Lightweight RU -> EN translator.
 *
 * The desktop client uses a curated dictionary plus a handful of regex
 * patterns to translate freshly rendered DOM text. Android renders through a
 * single [ru.qbernet.mobile.ui.components.Text] wrapper, so the same data can
 * be applied without moving every string into resources.
 */
object Translator {

    @Volatile
    var language: AppLanguage = AppLanguage.Ru

    private var dictionary: Map<String, String> = emptyMap()
    private var overlay: Map<String, String> = emptyMap()

    fun load(context: Context) {
        if (dictionary.isNotEmpty()) return
        dictionary = runCatching {
            read(context, "i18n/ru-en.json")
        }.getOrDefault(emptyMap())
        overlay = runCatching {
            read(context, "i18n/android-en.json")
        }.getOrDefault(emptyMap())
    }

    fun translate(source: String): String = translate(source, language)

    fun translate(source: String, language: AppLanguage): String {
        if (language == AppLanguage.Ru || source.isBlank()) return source
        val key = source.trim()
        if (key.isEmpty()) return source

        val exact = overlay[key] ?: dictionary[key]
        if (exact != null) {
            return replaceCountries(source.replace(key, exact))
        }
        if (key == key.uppercase(java.util.Locale.ROOT)) {
            val lowerKey = key.lowercase(java.util.Locale.ROOT)
            val lower = overlay[lowerKey] ?: dictionary[lowerKey]
            if (lower != null) {
                return replaceCountries(
                    source.replace(key, lower.uppercase(java.util.Locale.ROOT)),
                )
            }
        }
        for ((pattern, replacement) in patterns) {
            if (pattern.matches(key)) {
                return replaceCountries(source.replace(key, pattern.replace(key, replacement)))
            }
        }
        return replaceCountries(source)
    }

    private fun read(context: Context, path: String): Map<String, String> {
        val text = context.assets.open(path).bufferedReader().use { it.readText() }
        val json = JSONObject(text)
        val result = mutableMapOf<String, String>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = json.optString(key)
            if (value.isNotBlank()) result[key] = value
        }
        return result
    }

    private fun replaceCountries(value: String): String {
        var result = value
        for ((ru, en) in countries) result = result.replace(ru, en)
        for ((ru, en) in months) result = result.replace(ru, en)
        return result
    }

    private val patterns: List<Pair<Regex, String>> = listOf(
        Regex("Выбран сервер (.+)") to "Selected server \$1",
        Regex("Умное подключение: (.+)") to "Smart connect: \$1",
        Regex("Уже подключено к лучшему серверу: (.+)") to
            "Already connected to the best server: \$1",
        Regex("Лучший сервер: (.+)") to "Best server: \$1",
        Regex("Не удалось подключиться к (.+)") to "Failed to connect to \$1",
        Regex("(.+) добавлен в избранное") to "\$1 added to favorites",
        Regex("(.+) убран из избранного") to "\$1 removed from favorites",
        Regex("(.+) скопирован") to "\$1 copied",
        Regex("Импортировано серверов: (\\d+)") to "Servers imported: \$1",
        Regex("Обновлено серверов: (\\d+)") to "Servers updated: \$1",
        Regex("Активная подписка: (.+)") to "Active subscription: \$1",
        Regex("Подписка загружена: (\\d+) серверов") to "Subscription loaded: \$1 servers",
        Regex("Подписка обновлена: (\\d+) серверов") to "Subscription updated: \$1 servers",
        Regex("Подписка загружена: (\\d+)") to "Subscription loaded: \$1 servers",
        Regex("Импортирована подписка «(.+)»") to "Subscription imported: \$1",
        Regex("Импортирован файл «(.+)»") to "Profile imported: \$1",
        Regex("Обновлена подписка «(.+)»") to "Subscription updated: \$1",
        Regex("Удалить подписку «(.+)»\\?") to "Delete subscription “\$1”?",
        Regex("Профиль «(.+)» активирован") to "Profile “\$1” activated",
        Regex("Активная подписка: (.+)") to "Active subscription: \$1",
        Regex("1 источник") to "1 source",
        Regex("1 сервер") to "1 server",
        Regex("1 приложение") to "1 app",
        Regex("1 профиль") to "1 profile",
        Regex("1 устройство") to "1 device",
        Regex("(\\d+) источник(?:а|ов)?") to "\$1 sources",
        Regex("(\\d+) сервер(?:а|ов)?") to "\$1 servers",
        Regex("(\\d+) приложени(?:е|я|й)") to "\$1 apps",
        Regex("(\\d+) профил(?:ь|я|ей)") to "\$1 profiles",
        Regex("(\\d+) устройств(?:о|а)?") to "\$1 devices",
        Regex("Формат (.+) · 1 сервер · обновлено (.+)") to
            "Format \$1 · 1 server · updated \$2",
        Regex("Формат (.+) · (\\d+) сервер(?:а|ов)? · обновлено (.+)") to
            "Format \$1 · \$2 servers · updated \$3",
        Regex("([\\d.,]+) ГБ / ∞") to "\$1 GB / ∞",
        Regex("Найдено обновление (.+), скачиваем…") to "Update \$1 found, downloading…",
        Regex("Найдено обновление (.+)") to "Update \$1 found",
        Regex("Обновление (.+) уже скачано") to "Update \$1 already downloaded",
        Regex("Обновление (.+) скачано") to "Update \$1 downloaded",
        Regex("Обновление (.+) скачано — установится после отключения VPN") to
            "Update \$1 downloaded — it will install after the VPN disconnects",
        Regex("Обновление (.+) скачано, устанавливаем…") to
            "Update \$1 downloaded, installing…",
        Regex("Устанавливаем обновление (.+)") to "Installing update \$1",
        Regex("Версия (.+) установится после отключения VPN\\.") to
            "Version \$1 will install after the VPN disconnects.",
        Regex("Осталось (\\d+) дн\\. Продлите подписку, чтобы VPN не отключился\\.") to
            "Only \$1 days left. Renew your subscription to keep the VPN running.",
        Regex("Автоподключение через ([\\d.,]+) с…") to "Auto reconnect in \$1 s…",
        Regex("Автоподключение через ([\\d.,]+) с") to "Auto reconnect in \$1 s",
        Regex("Автопереподключение через ([\\d.,]+) с") to "Auto reconnect in \$1 s",
        Regex("Пинг (.+): (\\d+)/(\\d+)(.*)") to "Ping \$1: \$2/\$3\$4",
        Regex("Пинг через прокси: (\\d+)/(\\d+)(.*)") to "Ping via proxy: \$1/\$2\$3",
        Regex("Проверяем серверы: (\\d+) из (\\d+)") to "Checking servers: \$1 of \$2",
        Regex("Пингуем (\\d+)/(\\d+)") to "Pinging \$1/\$2",
        Regex("Всего операций: (\\d+)") to "Total operations: \$1",
        Regex("Минимальная сумма — (\\d+) (.+)") to "Minimum amount — \$1 \$2",
        Regex("Логи сохранены: (.+)") to "Logs saved: \$1",
        Regex("Маршрутизация: (.+)") to "Routing: \$1",
        Regex("Резолвер: (.+)") to "Resolver: \$1",
        Regex("Проверено (.+)") to "Checked \$1",
        Regex("Серверы: (\\d+)") to "Servers: \$1",
        Regex("Обновлено: (.+)") to "Updated: \$1",
        Regex("Метод: (.+)") to "Method: \$1",
        Regex("(\\d+) выбрано") to "\$1 selected",
        Regex("WARP\\+: (.+)") to "WARP+: \$1",
        Regex("до (\\d+)") to "up to \$1",
        Regex("до (.+)") to "until \$1",
        Regex("из (\\d+) ГБ") to "of \$1 GB",
        Regex("(\\d+(?:[.,]\\d+)?) ГБ свободно") to "\$1 GB free",
        Regex("(\\d+(?:[.,]\\d+)?) ГБ · безлимит") to "\$1 GB · unlimited",
        Regex("(\\d+(?:[.,]\\d+)?) / (\\d+(?:[.,]\\d+)?) ГБ") to "\$1 / \$2 GB",
        Regex("(\\d+(?:[.,]\\d+)?) ГБ") to "\$1 GB",
        Regex("(\\d+) дней") to "\$1 days",
        Regex("(\\d+) дн\\.") to "\$1 days",
        Regex("(\\d+) мин") to "\$1 min",
        Regex("(\\d+) мс") to "\$1 ms",
        Regex("(\\d+) с") to "\$1 s",
        Regex("(\\d+)% трафика") to "\$1% traffic",
        Regex("Аккаунт: (.+)") to "Account: \$1",
        Regex("Ключ WARP\\+ активирован \\((.+)\\)") to "WARP+ key activated (\$1)",
        Regex("WARP\\+ активирован: (.+)") to "WARP+ activated: \$1",
        Regex("WARP подключён через (.+)") to "WARP connected via \$1",
        Regex("Ошибка входа: (.+)") to "Sign-in error: \$1",
        Regex("Ошибка загрузки подписки: (.+)") to "Subscription load error: \$1",
        Regex("Не удалось восстановить сессию: (.+)") to "Could not restore session: \$1",
        Regex("Не удалось загрузить подписку: (.+)") to "Could not load subscription: \$1",
        Regex("Не удалось обновить аккаунт: (.+)") to "Could not refresh account: \$1",
        Regex("Не удалось проверить обновления: (.+)") to
            "Could not check for updates: \$1",
        Regex("Не удалось установить обновление: (.+)") to
            "Could not install update: \$1",
        Regex("Создан платёж на (.+)") to "Payment created for \$1",
        Regex("Статистика нод недоступна: (.+)") to "Node statistics unavailable: \$1",
        Regex("Загружено серверов: (\\d+)") to "Servers loaded: \$1",
        Regex("Автозапуск: (.+)") to "Autostart: \$1",
        Regex("(\\d+) приложений") to "\$1 apps",
        Regex("(\\d+) профилей") to "\$1 profiles",
        Regex("(\\d+) правил ·") to "\$1 rules ·",
        Regex("([\\d.,]+) КБ") to "\$1 KB",
        Regex("([\\d.,]+) МБ") to "\$1 MB",
        Regex("([\\d.,]+) ГБ") to "\$1 GB",
        Regex("([\\d.,]+) ТБ") to "\$1 TB",
        Regex("([\\d.,]+) Б") to "\$1 B",
        Regex("(\\d+) ч (\\d+) мин") to "\$1 h \$2 min",
        Regex("(\\d+) ч") to "\$1 h",
        Regex("обновление каждые (\\d+) с · автоскролл") to
            "refresh every \$1 s · autoscroll",
        Regex("обновление каждые (\\d+) с") to "refresh every \$1 s",
        Regex("автопродление за (\\d+) дн\\.") to "auto-renewal in \$1 days",
        Regex("Подключение · (.+)") to "Connecting · \$1",
        Regex("Подключено ·\\s*(.+)") to "Connected · \$1",
        Regex("Вход выполнен через (.+)") to "Signed in via \$1",
        Regex("Синхронизация подписки (.+)") to "Subscription sync: \$1",
        Regex("Использовано (.+)") to "Used \$1",
        Regex("Приложение: (.+)") to "Application: \$1",
        Regex("(\\d{1,2}) (января|февраля|марта|апреля|мая|июня|июля|августа|сентября|октября|ноября|декабря) (\\d{4}) г\\.") to
            "\$1 \$2 \$3",
    )

    private val countries: List<Pair<String, String>> = listOf(
        "Германия" to "Germany",
        "Нидерланды" to "Netherlands",
        "Польша" to "Poland",
        "Финляндия" to "Finland",
        "Швеция" to "Sweden",
        "Швейцария" to "Switzerland",
        "Австрия" to "Austria",
        "Чехия" to "Czechia",
        "Румыния" to "Romania",
        "Турция" to "Türkiye",
        "Казахстан" to "Kazakhstan",
        "Латвия" to "Latvia",
        "Литва" to "Lithuania",
        "Эстония" to "Estonia",
        "Франция" to "France",
        "Испания" to "Spain",
        "Италия" to "Italy",
        "Великобритания" to "United Kingdom",
        "Канада" to "Canada",
        "США" to "United States",
        "Япония" to "Japan",
        "Сингапур" to "Singapore",
        "Гонконг" to "Hong Kong",
        "Бразилия" to "Brazil",
        "Аргентина" to "Argentina",
        "Индия" to "India",
        "Австралия" to "Australia",
        "Молдова" to "Moldova",
        "Сербия" to "Serbia",
        "Болгария" to "Bulgaria",
        "Венгрия" to "Hungary",
        "Норвегия" to "Norway",
        "Дания" to "Denmark",
        "Бельгия" to "Belgium",
        "Ирландия" to "Ireland",
        "Португалия" to "Portugal",
        "Греция" to "Greece",
        "Израиль" to "Israel",
        "ОАЭ" to "UAE",
        "Корея" to "Korea",
        "Тайвань" to "Taiwan",
        "Вьетнам" to "Vietnam",
        "Таиланд" to "Thailand",
        "Индонезия" to "Indonesia",
    )

    private val months: List<Pair<String, String>> = listOf(
        "января" to "January",
        "февраля" to "February",
        "марта" to "March",
        "апреля" to "April",
        "мая" to "May",
        "июня" to "June",
        "июля" to "July",
        "августа" to "August",
        "сентября" to "September",
        "октября" to "October",
        "ноября" to "November",
        "декабря" to "December",
    )
}
