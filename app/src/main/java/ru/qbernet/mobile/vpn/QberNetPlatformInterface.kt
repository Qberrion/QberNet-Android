package ru.qbernet.mobile.vpn

import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Process
import android.system.OsConstants
import io.nekohasekai.libbox.InterfaceUpdateListener
import io.nekohasekai.libbox.LocalDNSTransport
import io.nekohasekai.libbox.NetworkInterfaceIterator
import io.nekohasekai.libbox.PlatformInterface
import io.nekohasekai.libbox.StringIterator
import io.nekohasekai.libbox.TunOptions
import io.nekohasekai.libbox.WIFIState
import ru.qbernet.mobile.data.LogStore
import java.net.InetSocketAddress
import java.net.NetworkInterface as JavaNetworkInterface
import io.nekohasekai.libbox.NetworkInterface as LibboxNetworkInterface

class QberNetPlatformInterface(
    private val service: QberNetVpnService,
) : PlatformInterface {

    override fun autoDetectInterfaceControl(fd: Int) {
        val protected = service.protect(fd)
        if (!protected) LogStore.add("protect($fd) failed")
    }

    override fun clearDNSCache() = Unit

    override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        service.closeDefaultInterfaceMonitor()
    }

    override fun findConnectionOwner(
        ipProtocol: Int,
        sourceAddress: String,
        sourcePort: Int,
        destinationAddress: String,
        destinationPort: Int,
    ): Int {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val uid = service.connectivityManager.getConnectionOwnerUid(
                    ipProtocol,
                    InetSocketAddress(sourceAddress, sourcePort),
                    InetSocketAddress(destinationAddress, destinationPort),
                )
                if (uid == Process.INVALID_UID) -1 else uid
            } else {
                -1
            }
        }.getOrDefault(-1)
    }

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
            try {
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
            } catch (error: Exception) {
                LogStore.add("Интерфейс ${nif.name}: ${error.message}")
                null
            }
        }
        if (items.isEmpty()) {
            LogStore.add("Интерфейсы не найдены")
        }
        return NetworkInterfaceIteratorImpl(items)
    }

    override fun includeAllNetworks(): Boolean = false

    override fun localDNSTransport(): LocalDNSTransport? = null

    override fun openTun(options: TunOptions): Int = service.establishTun(options)

    override fun packageNameByUid(uid: Int): String {
        return runCatching {
            service.packageManager.getPackagesForUid(uid)?.firstOrNull().orEmpty()
        }.getOrDefault("")
    }

    override fun readWIFIState(): WIFIState? = null

    override fun sendNotification(notification: io.nekohasekai.libbox.Notification) = Unit

    override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        service.startDefaultInterfaceMonitor(listener)
    }

    override fun systemCertificates(): StringIterator = StringArray(emptyList())

    override fun uidByPackageName(packageName: String): Int {
        return runCatching {
            service.packageManager.getApplicationInfo(packageName, 0).uid
        }.getOrDefault(-1)
    }

    override fun underNetworkExtension(): Boolean = false

    override fun usePlatformAutoDetectInterfaceControl(): Boolean = true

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
