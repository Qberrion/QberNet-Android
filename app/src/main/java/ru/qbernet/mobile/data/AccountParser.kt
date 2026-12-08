package ru.qbernet.mobile.data

import org.json.JSONArray
import org.json.JSONObject

object AccountParser {

    fun parseBalance(payload: JSONObject): BalanceInfo {
        val rubles = payload.optDouble("balance_rubles", Double.NaN)
            .takeUnless { it.isNaN() }
            ?: (payload.optLong("balance_kopeks", 0L) / 100.0)
        val kopeks = payload.optLong("balance_kopeks", (rubles * 100).toLong())
        return BalanceInfo(rubles = rubles, kopeks = kopeks)
    }

    fun parseTransactions(payload: JSONObject): List<TransactionInfo> {
        val items = payload.optJSONArray("items")
            ?: payload.optJSONArray("transactions")
            ?: return emptyList()
        return buildList {
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                val kopeks = item.optLong("amount_kopeks", Long.MIN_VALUE)
                val rubles = when {
                    kopeks != Long.MIN_VALUE -> kopeks / 100.0
                    item.has("amount_rubles") -> item.optDouble("amount_rubles", 0.0)
                    else -> item.optDouble("amount", 0.0)
                }
                val type = item.optString("type")
                    .ifBlank { item.optString("transaction_type") }
                    .ifBlank { item.optString("kind") }
                    .ifBlank { item.optString("operation") }
                val kind = when {
                    type.contains("bonus", true) ||
                        type.contains("referral", true) ||
                        type.contains("refund", true) -> "bonus"
                    rubles >= 0 -> "topup"
                    else -> "charge"
                }
                add(
                    TransactionInfo(
                        id = item.optString("id")
                            .ifBlank { item.optString("transaction_id") }
                            .ifBlank { index.toString() },
                        amountRubles = rubles,
                        type = type,
                        description = item.clean("description")
                            .ifBlank { item.clean("title") }
                            .ifBlank { item.clean("payment_method") }
                            .ifBlank { item.clean("status") },
                        createdAt = item.optString("created_at")
                            .ifBlank { item.optString("createdAt") }
                            .ifBlank { item.optString("date") },
                        kind = kind,
                    ),
                )
            }
        }
    }

    fun parseTransactionPage(payload: JSONObject): TransactionPage = TransactionPage(
        page = payload.optInt("page", 1),
        pages = payload.optInt("pages", 1),
        total = payload.optInt("total", 0),
    )

    fun parsePaymentMethods(payload: JSONArray): List<PaymentMethodInfo> = buildList {
        for (index in 0 until payload.length()) {
            val item = payload.optJSONObject(index) ?: continue
            if (item.has("is_available") && !item.optBoolean("is_available", true)) continue
            val quick = item.optJSONArray("quick_amounts") ?: JSONArray()
            val amounts = buildList {
                for (q in 0 until quick.length()) {
                    val value = quick.optInt(q, 0)
                    if (value > 0) add(value)
                }
            }
            val optionArray = item.optJSONArray("options") ?: JSONArray()
            val options = buildList {
                for (o in 0 until optionArray.length()) {
                    val option = optionArray.optJSONObject(o) ?: continue
                    add(
                        PaymentOptionInfo(
                            id = option.optString("id"),
                            name = option.clean("name").ifBlank { option.optString("id") },
                            description = option.clean("description"),
                        ),
                    )
                }
            }
            add(
                PaymentMethodInfo(
                    id = item.optString("id"),
                    name = item.clean("name").ifBlank { item.optString("id") },
                    minKopeks = item.optInt("min_amount_kopeks", 0),
                    maxKopeks = item.optInt("max_amount_kopeks", 0),
                    quickAmounts = amounts,
                    description = item.clean("description"),
                    options = options,
                ),
            )
        }
    }

    private fun JSONObject.clean(key: String): String =
        optString(key)
            .takeUnless { it.isBlank() || it.equals("null", ignoreCase = true) }
            .orEmpty()
}
