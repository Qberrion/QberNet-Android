package ru.qbernet.mobile.xray

import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

data class RoutingRule(
    val domains: List<String> = emptyList(),
    val ips: List<String> = emptyList(),
    val outbound: String,
)

data class RoutingProfile(
    val name: String,
    val globalProxy: Boolean,
    val domainStrategy: String,
    val rules: List<RoutingRule>,
    val source: String,
)

object HappRouting {

    fun parse(input: String): RoutingProfile? {
        var payload = input.trim()
        if (payload.isBlank()) return null
        if (payload == "happ://routing/off" || payload == "incy://routing/off") return null

        var source = "manual"
        listOf(
            "happ://routing/add/",
            "happ://routing/onadd/",
            "incy://routing/add/",
            "incy://routing/onadd/",
        ).firstOrNull { payload.startsWith(it) }?.let { prefix ->
            payload = decode(payload.removePrefix(prefix)) ?: return null
            source = if (prefix.startsWith("incy")) "incy" else "happ"
        }
        if (payload.startsWith("base64:")) {
            payload = decode(payload.removePrefix("base64:")) ?: return null
            if (source == "manual") source = "xray"
        }
        if (!payload.startsWith("{") && !payload.startsWith("[")) {
            val decoded = decode(payload)
            if (decoded != null && (decoded.trimStart().startsWith("{") ||
                        decoded.trimStart().startsWith("["))
            ) {
                payload = decoded
                if (source == "manual") source = "xray"
            }
        }

        val value = runCatching { JSONObject(payload.trimStart('\uFEFF')) }.getOrNull() ?: return null
        value.optJSONObject("routing")?.let { routing ->
            return parseValue(routing, source)?.copy(source = source)
        }
        return parseValue(value, source)?.copy(source = source)
    }

    private fun parseValue(value: JSONObject, source: String): RoutingProfile? {
        if (value.has("rules") || value.has("domainStrategy")) {
            return parseXray(value, source)
        }
        if (hasHappFields(value)) return parseHapp(value, source)
        return null
    }

    private fun hasHappFields(value: JSONObject): Boolean = listOf(
        "DirectSites", "DirectIp", "ProxySites", "ProxyIp",
        "BlockSites", "BlockIp", "GlobalProxy", "RouteOrder", "Name",
    ).any { value.has(it) }

    private fun parseHapp(value: JSONObject, source: String): RoutingProfile {
        val name = value.optString("Name").ifBlank { "Happ routing" }
        val globalProxy = when (val raw = value.opt("GlobalProxy")) {
            is Boolean -> raw
            is String -> raw.lowercase() == "true"
            else -> true
        }
        val strategy = value.optString("DomainStrategy").ifBlank { "IPIfNonMatch" }
        val order = value.optString("RouteOrder").ifBlank { "block-proxy-direct" }
        val groups = listOf(
            Triple("block", list(value, "BlockSites"), list(value, "BlockIp")),
            Triple("proxy", list(value, "ProxySites"), list(value, "ProxyIp")),
            Triple("direct", list(value, "DirectSites"), list(value, "DirectIp")),
        )
        val ordered = mutableListOf<Triple<String, List<String>, List<String>>>()
        order.split('-').forEach { token ->
            groups.firstOrNull { it.first == token }?.let { group ->
                if (!ordered.contains(group)) ordered.add(group)
            }
        }
        groups.forEach { if (!ordered.contains(it)) ordered.add(it) }

        val rules = mutableListOf<RoutingRule>()
        ordered.forEach { (outbound, domains, ips) ->
            if (domains.isNotEmpty() || ips.isNotEmpty()) {
                rules.add(
                    RoutingRule(
                        domains = domains.map(::normalizeDomain),
                        ips = ips,
                        outbound = outbound,
                    ),
                )
            }
        }
        return RoutingProfile(name, globalProxy, strategy, rules, source)
    }

    private fun parseXray(value: JSONObject, source: String): RoutingProfile {
        val rulesArray = value.optJSONArray("rules") ?: JSONArray()
        val rules = mutableListOf<RoutingRule>()
        for (index in 0 until rulesArray.length()) {
            val item = rulesArray.optJSONObject(index) ?: continue
            val outbound = item.optString("outboundTag")
                .ifBlank { item.optString("balancerTag") }
            if (outbound.isBlank()) continue
            if (outbound !in setOf("proxy", "direct", "block")) continue
            rules.add(
                RoutingRule(
                    domains = strings(item.optJSONArray("domain")),
                    ips = strings(item.optJSONArray("ip")),
                    outbound = outbound,
                ),
            )
        }
        return RoutingProfile(
            name = value.optString("name").ifBlank { "Xray routing" },
            globalProxy = true,
            domainStrategy = value.optString("domainStrategy").ifBlank { "IPIfNonMatch" },
            rules = rules,
            source = source,
        )
    }

    fun preset(id: String, custom: String = ""): RoutingProfile = when (id) {
        "ru" -> RoutingProfile(
            name = "RU напрямую",
            globalProxy = true,
            domainStrategy = "IPIfNonMatch",
            rules = listOf(
                RoutingRule(
                    domains = listOf("geosite:category-ru"),
                    ips = listOf("geoip:ru"),
                    outbound = "direct",
                ),
                RoutingRule(
                    ips = privateIps(),
                    outbound = "direct",
                ),
            ),
            source = "preset",
        )
        "custom" -> parse(custom) ?: preset("global")
        else -> RoutingProfile(
            name = "Global",
            globalProxy = true,
            domainStrategy = "IPIfNonMatch",
            rules = listOf(
                RoutingRule(ips = privateIps(), outbound = "direct"),
            ),
            source = "preset",
        )
    }

    fun toXrayRules(profile: RoutingProfile): JSONArray {
        val array = JSONArray()
        profile.rules.forEach { rule ->
            val item = JSONObject().put("type", "field")
            if (rule.domains.isNotEmpty()) item.put("domain", JSONArray(rule.domains))
            if (rule.ips.isNotEmpty()) item.put("ip", JSONArray(rule.ips))
            item.put("outboundTag", rule.outbound)
            array.put(item)
        }
        return array
    }

    fun toJson(profile: RoutingProfile): JSONObject = JSONObject()
        .put("name", profile.name)
        .put("globalProxy", profile.globalProxy)
        .put("domainStrategy", profile.domainStrategy)
        .put("source", profile.source)
        .put(
            "rules",
            JSONArray().apply {
                profile.rules.forEach { rule ->
                    put(
                        JSONObject()
                            .put("outbound", rule.outbound)
                            .put("domains", JSONArray(rule.domains))
                            .put("ips", JSONArray(rule.ips)),
                    )
                }
            },
        )

    fun fromJson(value: JSONObject): RoutingProfile? {
        val rulesArray = value.optJSONArray("rules") ?: return null
        val rules = mutableListOf<RoutingRule>()
        for (index in 0 until rulesArray.length()) {
            val item = rulesArray.optJSONObject(index) ?: continue
            val outbound = item.optString("outbound").ifBlank {
                item.optString("outboundTag")
            }
            if (outbound !in setOf("proxy", "direct", "block")) continue
            rules.add(
                RoutingRule(
                    domains = strings(item.optJSONArray("domains"))
                        .ifEmpty { strings(item.optJSONArray("domain")) },
                    ips = strings(item.optJSONArray("ips"))
                        .ifEmpty { strings(item.optJSONArray("ip")) },
                    outbound = outbound,
                ),
            )
        }
        return RoutingProfile(
            name = value.optString("name").ifBlank { "Happ routing" },
            globalProxy = value.optBoolean("globalProxy", true),
            domainStrategy = value.optString("domainStrategy").ifBlank { "IPIfNonMatch" },
            rules = rules,
            source = value.optString("source").ifBlank { "happ" },
        )
    }

    fun parseStored(raw: String): RoutingProfile? {
        if (raw.isBlank()) return null
        val value = runCatching { JSONObject(raw) }.getOrNull()
        if (value != null && value.has("globalProxy")) {
            return fromJson(value)
        }
        return parse(raw)
    }

    fun parseProfiles(raw: String): List<RoutingProfile> {
        if (raw.isBlank()) return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                array.optJSONObject(index)?.let(::fromJson)?.let(::add)
            }
        }
    }

    fun encodeProfiles(profiles: List<RoutingProfile>): String {
        val array = JSONArray()
        profiles.forEach { array.put(toJson(it)) }
        return array.toString()
    }

    fun summary(profile: RoutingProfile): String {
        val direct = profile.rules.filter { it.outbound == "direct" }
            .sumOf { it.domains.size + it.ips.size }
        val proxy = profile.rules.filter { it.outbound == "proxy" }
            .sumOf { it.domains.size + it.ips.size }
        val block = profile.rules.filter { it.outbound == "block" }
            .sumOf { it.domains.size + it.ips.size }
        return "${profile.name}: direct $direct · proxy $proxy · block $block"
    }

    private fun normalizeDomain(raw: String): String {
        val value = raw.trim()
        if (value.isBlank()) return value
        if (value.startsWith("geosite:") ||
            value.startsWith("domain:") ||
            value.startsWith("full:") ||
            value.startsWith("keyword:") ||
            value.startsWith("regexp:")
        ) {
            return value
        }
        if (value.startsWith(".")) return "domain:${value.removePrefix(".")}"
        return "domain:$value"
    }

    private fun privateIps(): List<String> = listOf(
        "10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16",
        "127.0.0.0/8", "169.254.0.0/16", "::1/128", "fc00::/7", "fe80::/10",
    )

    private fun list(value: JSONObject, key: String): List<String> {
        val raw = value.opt(key) ?: return emptyList()
        return when (raw) {
            is JSONArray -> strings(raw)
            is String -> raw.split('\n', ',')
                .map(String::trim)
                .filter(String::isNotBlank)
            else -> emptyList()
        }
    }

    private fun strings(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val result = mutableListOf<String>()
        for (index in 0 until array.length()) {
            array.optString(index).trim().takeIf { it.isNotBlank() }?.let(result::add)
        }
        return result
    }

    private fun decode(raw: String): String? {
        val clean = raw.filterNot(Char::isWhitespace)
        if (clean.isBlank()) return null
        val padded = clean + "=".repeat((4 - clean.length % 4) % 4)
        val attempts = listOf(
            runCatching { Base64.getMimeDecoder().decode(clean) }.getOrNull(),
            runCatching { Base64.getUrlDecoder().decode(padded) }.getOrNull(),
            runCatching { Base64.getDecoder().decode(padded) }.getOrNull(),
        )
        for (bytes in attempts) {
            if (bytes == null) continue
            val text = runCatching { String(bytes, Charsets.UTF_8) }.getOrNull() ?: continue
            if (text.isNotBlank()) return text
        }
        return null
    }
}

