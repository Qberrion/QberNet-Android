package ru.qbernet.mobile.vpn

import ru.qbernet.mobile.data.SplitMode

/**
 * Pure resolver for Android's per-app VPN lists.
 *
 * Android's [android.net.VpnService.Builder] allows either an allowed list or a
 * disallowed list, but not both at the same time: mixing the two calls throws
 * [UnsupportedOperationException]. This helper keeps that invariant in one place
 * so it can be unit-tested without an Android device.
 */
data class SplitPackages(
    val allowed: List<String>,
    val disallowed: List<String>,
)

object SplitTunnel {

    fun resolve(
        mode: SplitMode,
        selected: Collection<String>,
        selfPackage: String,
        includeExtra: Collection<String> = emptyList(),
        excludeExtra: Collection<String> = emptyList(),
    ): SplitPackages {
        val selectedClean = selected.asSequence()
            .map(String::trim)
            .filter(String::isNotBlank)
            .toSet()
        val includeClean = includeExtra.asSequence()
            .map(String::trim)
            .filter(String::isNotBlank)
            .toList()
        val excludeClean = excludeExtra.asSequence()
            .map(String::trim)
            .filter(String::isNotBlank)
            .toList()

        return when (mode) {
            SplitMode.Off -> SplitPackages(
                allowed = emptyList(),
                disallowed = (excludeClean + selfPackage).distinct(),
            )

            SplitMode.Exclude -> SplitPackages(
                allowed = emptyList(),
                disallowed = (excludeClean + selectedClean + selfPackage).distinct(),
            )

            SplitMode.Include -> {
                val allowed = (includeClean + selectedClean)
                    .filter { it != selfPackage }
                    .distinct()
                // Include with an empty selection must not silently turn into a
                // global VPN. Allowing only QberNet keeps every other app outside
                // the tunnel until the user picks something.
                SplitPackages(
                    allowed = allowed.ifEmpty { listOf(selfPackage) },
                    disallowed = emptyList(),
                )
            }
        }
    }
}
