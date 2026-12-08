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
        val items = payload.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                val kopeks = item.optLong("amount_kopeks", 0L)
                val rubles = item.optDouble("amount_rubles", kopeks / 100.0)
                add(
                    TransactionInfo(
                        id = item.optString("id", index.toString()),
                        amountRubles = rubles,
                        type = item.optString("type", item.optString("transaction_type", "")),
                        description = item.optString(
                            "description",
                            item.optString("payment_method", item.optString("status", "")),
                        ),
                        createdAt = item.optString("created_at", ""),
                    ),
                )
            }
        }
    }

    fun parsePaymentMethods(payload: JSONArray): List<PaymentMethodInfo> = buildList {
        for (index in 0 until payload.length()) {
            val item = payload.optJSONObject(index) ?: continue
            val quick = item.optJSONArray("quick_amounts") ?: JSONArray()
            val amounts = buildList {
                for (q in 0 until quick.length()) {
                    val value = quick.optInt(q, 0)
                    if (value > 0) add(value)
                }
            }
            add(
                PaymentMethodInfo(
                    id = item.optString("id"),
                    name = item.optString("name", item.optString("id")),
                    minKopeks = item.optInt("min_amount_kopeks", 0),
                    maxKopeks = item.optInt("max_amount_kopeks", 0),
                    quickAmounts = amounts,
                ),
            )
        }
    }
}
