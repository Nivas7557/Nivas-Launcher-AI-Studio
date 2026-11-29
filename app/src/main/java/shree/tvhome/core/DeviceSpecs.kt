// Important instructions:
// - Discover hardware capabilities, TV inputs, audio devices, and available OS settings dynamically.
// - Never assume fixed hardware presence; handle missing services or restricted intents gracefully.

package shree.tvhome.core

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.tv.TvInputManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import java.net.Inet4Address
import java.net.InetAddress
import java.util.Locale

object DeviceSpecs {

    data class DiscoveredSetting(
        val icon: String,
        val title: String,
        val subtitle: String,
        val intent: Intent
    )

    data class DiscoveredTvInput(
        val label: String,
        val id: String,
        val setupIntent: Intent?
    )

    data class DiscoveredAudioDevice(
        val typeName: String,
        val productName: String,
        val id: Int
    )

    data class NetworkSnapshot(
        val connected: Boolean,
        val isWifi: Boolean,
        val isEthernet: Boolean,
        val isValidated: Boolean,
        val transportLabel: String,
        val ssid: String,
        val ipAddress: String,
        val linkSpeedMbps: Int,
        val downstreamKbps: Int,
        val frequencyMhz: Int,
        val signalRssi: Int,
        val probeHosts: List<InetAddress>
    )

    private val audioTypeLabels = mapOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP to "Bluetooth Audio",
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO to "Bluetooth Audio",
        AudioDeviceInfo.TYPE_HDMI to "HDMI Audio",
        AudioDeviceInfo.TYPE_HDMI_ARC to "HDMI Audio",
        AudioDeviceInfo.TYPE_USB_DEVICE to "USB Audio",
        AudioDeviceInfo.TYPE_USB_HEADSET to "USB Audio",
        AudioDeviceInfo.TYPE_WIRED_HEADSET to "Wired Audio",
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES to "Wired Audio"
    )

    // Checks whether Bluetooth adapter hardware is available on the device.
    fun hasBluetoothHardware(ctx: Context): Boolean {
        val bm = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = bm?.adapter ?: @Suppress("DEPRECATION") BluetoothAdapter.getDefaultAdapter()
        return adapter != null
    }

    // Returns true when system volume is fixed by the TV or audio policy.
    fun isVolumeFixed(ctx: Context): Boolean {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return am.isVolumeFixed
    }

    // Returns the intent only when an activity on the device can handle it.
    fun resolveIntent(ctx: Context, action: String): Intent? {
        val intent = Intent(action)
        return if (intent.resolveActivity(ctx.packageManager) != null) intent else null
    }

    // Resolves the first available native Android OS Settings panel or fallback Settings screen.
    fun resolveFirstSupportedIntent(ctx: Context, actions: List<String>): Intent? {
        val pm = ctx.packageManager
        for (act in actions) {
            val intent = Intent(act)
            if (intent.resolveActivity(pm) != null) return intent
        }
        return null
    }

    // Queries genuine active network transport, IP, gateway/DNS probe hosts, and Wi-Fi link speed from OS services.
    @Suppress("DEPRECATION")
    fun getActiveNetworkSnapshot(ctx: Context): NetworkSnapshot {
        val appCtx = ctx.applicationContext
        val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val wm = appCtx.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val wifiEnabled = try { wm?.isWifiEnabled == true } catch (_: Exception) { false }

        var connected = false
        var isWifi = false
        var isEthernet = false
        var isValidated = false
        var downstreamKbps = 0
        var ipStr = ""
        val probeHosts = ArrayList<InetAddress>()

        if (cm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val activeNet = cm.activeNetwork
            val caps = if (activeNet != null) cm.getNetworkCapabilities(activeNet) else null
            val links = if (activeNet != null) cm.getLinkProperties(activeNet) else null
            if (caps != null) {
                isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                isEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                connected = isWifi || isEthernet ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                downstreamKbps = caps.linkDownstreamBandwidthKbps.coerceAtLeast(0)
            }
            if (links != null) {
                val ipv4 = links.linkAddresses
                    .mapNotNull { it.address }
                    .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                val anyAddr = ipv4 ?: links.linkAddresses.firstOrNull()?.address
                ipStr = anyAddr?.hostAddress.orEmpty()
                links.routes.mapNotNull { it.gateway }.filter { !it.isAnyLocalAddress }.forEach {
                    if (!probeHosts.contains(it)) probeHosts.add(it)
                }
                links.dnsServers.filter { !it.isAnyLocalAddress }.forEach {
                    if (!probeHosts.contains(it)) probeHosts.add(it)
                }
            }
        } else if (cm != null) {
            val info = cm.activeNetworkInfo
            connected = info?.isConnected == true
            isWifi = info?.type == ConnectivityManager.TYPE_WIFI
            isEthernet = info?.type == ConnectivityManager.TYPE_ETHERNET
            isValidated = connected
        }

        val wifiInfo = if (wifiEnabled || isWifi) {
            try { wm?.connectionInfo } catch (_: Exception) { null }
        } else null

        val ssidRaw = wifiInfo?.ssid?.replace("\"", "")?.trim().orEmpty()
        val ssid = if (ssidRaw.isNotEmpty() && ssidRaw != "<unknown ssid>" && (wifiInfo?.networkId ?: -1) != -1) {
            ssidRaw
        } else ""

        if (ipStr.isBlank() && wifiInfo != null && wifiInfo.ipAddress != 0) {
            val ipInt = wifiInfo.ipAddress
            ipStr = String.format(
                Locale.US, "%d.%d.%d.%d",
                ipInt and 0xff, ipInt shr 8 and 0xff, ipInt shr 16 and 0xff, ipInt shr 24 and 0xff
            )
        }

        val linkSpeed = wifiInfo?.linkSpeed?.takeIf { it > 0 } ?: 0
        val freqMhz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            wifiInfo?.frequency?.takeIf { it > 0 } ?: 0
        } else 0
        val rssi = wifiInfo?.rssi ?: -127

        val transportLabel = when {
            isEthernet -> "Ethernet"
            isWifi && ssid.isNotEmpty() -> "Wi-Fi • $ssid"
            isWifi -> "Wi-Fi"
            connected -> "Connected"
            wifiEnabled -> "Searching"
            else -> "Offline"
        }

        return NetworkSnapshot(
            connected = connected,
            isWifi = isWifi,
            isEthernet = isEthernet,
            isValidated = isValidated,
            transportLabel = transportLabel,
            ssid = ssid,
            ipAddress = ipStr,
            linkSpeedMbps = linkSpeed,
            downstreamKbps = downstreamKbps,
            frequencyMhz = freqMhz,
            signalRssi = rssi,
            probeHosts = probeHosts
        )
    }

    // Measures live round-trip reachability in ms using dynamically discovered gateway/DNS servers (no hardcoded IPs).
    fun probeLiveLatencyMs(probeHosts: List<InetAddress>, timeoutMs: Int = 1200): Long? {
        for (addr in probeHosts) {
            try {
                val start = System.currentTimeMillis()
                if (addr.isReachable(timeoutMs)) {
                    return (System.currentTimeMillis() - start).coerceAtLeast(1L)
                }
            } catch (_: Exception) {}
        }
        return null
    }

    // Discovers supported Android/TV settings activities available on the current build.
    fun getAvailableSettings(ctx: Context, filterActions: Set<String>? = null): List<DiscoveredSetting> {
        val pm = ctx.packageManager
        val catalog = listOf(
            DiscoveredSetting("⚙", "TV Device Settings", "Full system & device preferences", Intent(Settings.ACTION_SETTINGS)),
            DiscoveredSetting("📺", "TV Picture & Display", "Hardware sharpness, contrast & resolution", Intent(Settings.ACTION_DISPLAY_SETTINGS)),
            DiscoveredSetting("🔊", "TV Sound & Dolby", "System audio & equalizer settings", Intent(Settings.ACTION_SOUND_SETTINGS)),
            DiscoveredSetting("📶", "Network Settings", "Advanced IP, proxy & ethernet", Intent(Settings.ACTION_WIFI_SETTINGS)),
            DiscoveredSetting("🔵", "Bluetooth Pairing", "Pair new remotes & gamepads", Intent(Settings.ACTION_BLUETOOTH_SETTINGS)),
            DiscoveredSetting("📦", "System App Manager", "All system & background apps", Intent(Settings.ACTION_APPLICATION_SETTINGS))
        )
        return catalog.filter { item ->
            val actionMatches = filterActions == null || item.intent.action in filterActions
            actionMatches && item.intent.resolveActivity(pm) != null
        }
    }

    // Queries registered TV inputs (such as HDMI/AV/tuner sources) from TvInputManager.
    fun getTvInputs(ctx: Context): List<DiscoveredTvInput> {
        val tvMgr = ctx.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager ?: return emptyList()
        return try {
            tvMgr.tvInputList.map { info ->
                val lbl = try { info.loadLabel(ctx).toString() } catch (_: Exception) { info.id }
                DiscoveredTvInput(
                    label = lbl,
                    id = info.id,
                    setupIntent = try { info.createSetupIntent() } catch (_: Exception) { null }
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    // Enumerates active audio output device types reported by AudioManager.
    fun getAudioOutputs(ctx: Context): List<DiscoveredAudioDevice> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return emptyList()
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return emptyList()
        return try {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .distinctBy { it.type }
                .map { dev ->
                    val typeLabel = mapAudioDeviceType(dev.type)
                    val prod = dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: typeLabel
                    DiscoveredAudioDevice(typeLabel, prod, dev.id)
                }
        } catch (_: Exception) {
            emptyList()
        }
    }

    // Maps an AudioDeviceInfo type constant to a readable output label.
    fun mapAudioDeviceType(type: Int): String = audioTypeLabels[type] ?: "Built-in Speaker"
}
