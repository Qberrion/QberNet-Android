package ru.qbernet.mobile.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.system.OsConstants
import io.nekohasekai.libbox.InterfaceUpdateListener
import io.nekohasekai.libbox.LocalDNSTransport
import io.nekohasekai.libbox.NetworkInterfaceIterator
import io.nekohasekai.libbox.PlatformInterface
import io.nekohasekai.libbox.StringIterator
import io.nekohasekai.libbox.TunOptions
import io.nekohasekai.libbox.WIFIState
import ru.qbernet.mobile.data.LogStore
import java.net.NetworkInterface as JavaNetworkInterface
import io.nekohasekai.libbox.NetworkInterface as LibboxNetworkInterface

/**
 * Platform implementation for the short-lived "ping via proxy" core.
 *
 * It has no TUN: the core only exposes a local mixed inbound. The QberNet app
 * is always outside the active VPN tunnel (split tunneling excludes self), so
 * outbound sockets from this core go directly to the selected server.
 */
class PingPlatformInterface(
    private val context: Context,
) : PlatformInterface {

    private val connectivityManager =
        context.getSystemService(ConnectivityManager::class.java)

    private var interfaceListener: InterfaceUpdateListener? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun autoDetectInterfaceControl(fd: Int) = Unit

    override fun clearDNSCache() = Unit

    override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        if (interfaceListener === listener) {
            closeMonitor()
        }
    }

    fun closeMonitor() {
        interfaceListener = null
        networkCallback?.let { callback ->
            runCatching { connectivityManager.unregisterNetworkCallback(callback) }
        }
        networkCallback = null
    }

    override fun findConnectionOwner(
        ipProtocol: Int,
        sourceAddress: String,
        sourcePort: Int,
        destinationAddress: String,
        destinationPort: Int,
    ): Int = -1

    override fun getInterfaces(): NetworkInterfaceIterator {
        val list = runCatching {
            JavaNetworkInterface.getNetworkInterfaces()
                ?.toList()
                ?.filter { nif ->
                    !nif.name.orEmpty().startsWith("tun") &&
                        !nif.name.orEmpty().startsWith("dummy") &&
                        nif.interfaceAddresses.isNotEmpty()
                }
                .orEmpty()
        }.getOrDefault(emptyList())
        val items = list.mapNotNull { nif ->
            runCatching {
                val name = nif.name.orEmpty()
                val index = runCatching { nif.index }.getOrDefault(0)
                val mtu = runCatching { nif.mtu }.getOrDefault(0)
                val cidrs = nif.interfaceAddresses.mapNotNull { interfaceAddress ->
                    val address = interfaceAddress.address ?: return@mapNotNull null
                    val host = address.hostAddress
                        ?.substringBefore('%')
                        ?.takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    "$host/${interfaceAddress.networkPrefixLength.toInt()}"
                }
                if (cidrs.isEmpty()) return@mapNotNull null
                LibboxNetworkInterface().apply {
                    this.name = name
                    this.index = index
                    this.mtu = mtu
                    this.addresses = StringArray(cidrs)
                    dnsServer = StringArray(emptyList())
                    flags = OsConstants.IFF_UP or OsConstants.IFF_RUNNING
                    type = 0
                    metered = false
                }
            }.getOrNull()
        }
        return NetworkInterfaceIteratorImpl(items)
    }

    override fun includeAllNetworks(): Boolean = false

    override fun localDNSTransport(): LocalDNSTransport? = null

    override fun openTun(options: TunOptions): Int = -1

    override fun packageNameByUid(uid: Int): String = runCatching {
        context.packageManager.getPackagesForUid(uid)?.firstOrNull().orEmpty()
    }.getOrDefault("")

    override fun readWIFIState(): WIFIState? = null

    override fun sendNotification(notification: io.nekohasekai.libbox.Notification) = Unit

    override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        closeMonitor()
        interfaceListener = listener
        reportDefault()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = reportDefault(network)

            override fun onLinkPropertiesChanged(
                network: Network,
                linkProperties: android.net.LinkProperties,
            ) {
                reportDefault(network)
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities,
            ) {
                reportDefault(network)
            }

            override fun onLost(network: Network) {
                reportDefault()
            }
        }
        runCatching {
            connectivityManager.registerDefaultNetworkCallback(callback)
            networkCallback = callback
            reportDefault()
        }
    }

    private fun reportDefault(network: Network? = null) {
        val listener = interfaceListener ?: return
        val active = network ?: connectivityManager.activeNetwork ?: return
        val capabilities = connectivityManager.getNetworkCapabilities(active) ?: return
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return
        val properties = connectivityManager.getLinkProperties(active) ?: return
        val name = properties.interfaceName ?: return
        if (name.isBlank() || name.startsWith("tun") || name.startsWith("dummy")) return
        val index = runCatching {
            JavaNetworkInterface.getByName(name)?.index ?: 0
        }.getOrDefault(0)
        val metered = !capabilities.hasCapability(
            NetworkCapabilities.NET_CAPABILITY_NOT_METERED,
        )
        listener.updateDefaultInterface(name, index, metered, false)
    }

    override fun systemCertificates(): StringIterator = StringArray(emptyList())

    override fun uidByPackageName(packageName: String): Int = runCatching {
        context.packageManager.getApplicationInfo(packageName, 0).uid
    }.getOrDefault(-1)

    override fun underNetworkExtension(): Boolean = false

    override fun usePlatformAutoDetectInterfaceControl(): Boolean = false

    override fun useProcFS(): Boolean = true

    override fun writeLog(line: String) {
        if (line.isNotBlank()) LogStore.addCore(line)
    }

    private class StringArray(
        private val values: List<String>,
    ) : StringIterator {
        private var index = 0

        override fun hasNext(): Boolean = index < values.size

        override fun len(): Int = values.size - index

        override fun next(): String = values[index++]
    }

    private class NetworkInterfaceIteratorImpl(
        private val values: List<LibboxNetworkInterface>,
    ) : NetworkInterfaceIterator {
        private var index = 0

        override fun hasNext(): Boolean = index < values.size

        override fun next(): LibboxNetworkInterface = values[index++]
    }
}
