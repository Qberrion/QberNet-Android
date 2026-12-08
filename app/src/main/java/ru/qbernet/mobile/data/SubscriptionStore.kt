package ru.qbernet.mobile.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class SubscriptionStore(private val context: Context) {

    private val prefs = context.getSharedPreferences("qbernet_subscriptions", Context.MODE_PRIVATE)
    private val root = File(context.filesDir, "subscriptions").apply { mkdirs() }

    fun list(): List<SubscriptionSourceInfo> {
        val raw = prefs.getString(KEY_LIST, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                    add(
                        SubscriptionSourceInfo(
                            id = id,
                            name = item.optString("name", id),
                            source = runCatching {
                                SubscriptionSource.valueOf(item.optString("source"))
                            }.getOrDefault(SubscriptionSource.Url),
                            url = item.optString("url").takeIf { it.isNotBlank() },
                            format = item.optString("format", "sing-box"),
                            serverCount = item.optInt("servers", 0),
                            updatedAt = item.optLong("updated_at", 0L),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun upsert(source: SubscriptionSourceInfo) {
        val next = list()
            .filterNot { it.id == source.id }
            .plus(source)
        saveList(next)
    }

    fun remove(id: String) {
        if (id == SUBSCRIPTION_BEDOLAGA) return
        saveList(list().filterNot { it.id == id })
        rawFile(id).delete()
    }

    fun activeId(): String =
        prefs.getString(KEY_ACTIVE, SUBSCRIPTION_BEDOLAGA) ?: SUBSCRIPTION_BEDOLAGA

    fun setActiveId(id: String) {
        prefs.edit().putString(KEY_ACTIVE, id).apply()
    }

    fun raw(id: String): String? =
        rawFile(id).takeIf { it.isFile }?.readText()

    fun saveRaw(id: String, raw: String) {
        rawFile(id).writeText(raw)
    }

    fun newId(prefix: String): String = "$prefix-${UUID.randomUUID()}"

    private fun rawFile(id: String): File {
        val safe = id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(root, "$safe.json")
    }

    private fun saveList(items: List<SubscriptionSourceInfo>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("source", item.source.name)
                    .put("url", item.url.orEmpty())
                    .put("format", item.format)
                    .put("servers", item.serverCount)
                    .put("updated_at", item.updatedAt),
            )
        }
        prefs.edit().putString(KEY_LIST, array.toString()).apply()
    }

    private companion object {
        const val KEY_LIST = "list"
        const val KEY_ACTIVE = "active"
    }
}
