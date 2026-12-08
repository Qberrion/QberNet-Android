package ru.qbernet.mobile.data

import android.content.Context
import org.json.JSONObject
import java.io.File

class SubscriptionCache(context: Context) {

    private val configFile = File(context.filesDir, "subscription.json")
    private val infoFile = File(context.filesDir, "subscription-info.json")

    fun save(rawConfig: String, info: SubscriptionInfo) {
        configFile.writeText(rawConfig)
        infoFile.writeText(
            JSONObject()
                .put("status", info.status)
                .put("days_left", info.daysLeft)
                .put("traffic_used_gb", info.trafficUsedGb)
                .put("traffic_limit_gb", info.trafficLimitGb)
                .put("traffic_used_percent", info.trafficPercent)
                .put("device_limit", info.deviceLimit)
                .put("subscription_url", info.subscriptionUrl)
                .put("is_active", info.isActive)
                .put("saved_at", System.currentTimeMillis())
                .toString(),
        )
    }

    fun load(): SubscriptionSnapshot? {
        if (!configFile.isFile || !infoFile.isFile) return null
        return runCatching {
            val info = JSONObject(infoFile.readText())
            val parsed = SubscriptionInfo(
                status = info.optString("status", "unknown"),
                daysLeft = info.optInt("days_left", 0),
                trafficUsedGb = info.optDouble("traffic_used_gb", 0.0),
                trafficLimitGb = info.optDouble("traffic_limit_gb", 0.0),
                trafficPercent = info.optDouble("traffic_used_percent", 0.0),
                deviceLimit = info.optInt("device_limit", 0),
                subscriptionUrl = info.optString("subscription_url", ""),
                isActive = info.optBoolean("is_active", true),
            )
            val raw = configFile.readText()
            val config = JSONObject(raw)
            SubscriptionSnapshot(
                info = parsed,
                servers = SubscriptionParser.parseServers(config),
                rawConfig = raw,
            )
        }.getOrNull()
    }

    fun clear() {
        configFile.delete()
        infoFile.delete()
    }
}
