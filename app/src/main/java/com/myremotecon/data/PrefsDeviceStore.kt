package com.myremotecon.data

import android.content.Context
import com.myremotecon.domain.DeviceStore
import com.myremotecon.domain.RemoteDevice
import com.myremotecon.domain.TransportMode
import com.myremotecon.protocol.webos.JsonLite
import java.util.UUID

class PrefsDeviceStore(context: Context) : DeviceStore {
    private val prefs = context.getSharedPreferences("myremotecon", Context.MODE_PRIVATE)

    override fun recentDevices(): List<RemoteDevice> {
        val raw = prefs.getString(KEY_DEVICES, "[]") ?: "[]"
        val list = JsonLite.parse(raw) as? List<*> ?: return emptyList()
        return list.mapNotNull { item ->
            val obj = JsonLite.asObject(item)
            val mode = runCatching { TransportMode.valueOf(JsonLite.string(obj, "mode").orEmpty()) }.getOrNull()
                ?: return@mapNotNull null
            RemoteDevice(
                id = JsonLite.string(obj, "id") ?: return@mapNotNull null,
                name = JsonLite.string(obj, "name").orEmpty(),
                mode = mode,
                host = JsonLite.string(obj, "host"),
                port = (obj["port"] as? Number)?.toInt(),
                macAddress = JsonLite.string(obj, "macAddress"),
                bluetoothAddress = JsonLite.string(obj, "bluetoothAddress"),
                clientKey = JsonLite.string(obj, "clientKey"),
                paired = obj["paired"] as? Boolean ?: false,
                lastConnectedAt = (obj["lastConnectedAt"] as? Number)?.toLong() ?: 0L,
            )
        }.sortedByDescending { it.lastConnectedAt }
    }

    override fun save(device: RemoteDevice) {
        val current = recentDevices().filterNot { it.id == device.id }.toMutableList()
        current.add(0, device)
        val encoded = current.take(12).map { item ->
            linkedMapOf(
                "id" to item.id,
                "name" to item.name,
                "mode" to item.mode.name,
                "host" to item.host,
                "port" to item.port,
                "macAddress" to item.macAddress,
                "bluetoothAddress" to item.bluetoothAddress,
                "clientKey" to item.clientKey,
                "paired" to item.paired,
                "lastConnectedAt" to item.lastConnectedAt,
            )
        }
        prefs.edit().putString(KEY_DEVICES, JsonLite.stringify(encoded)).apply()
    }

    override fun clientCertificateAlias(): String {
        val existing = prefs.getString(KEY_CERT_ID, null)
        if (existing != null) return existing
        val created = "myRemoteCon-${UUID.randomUUID()}"
        prefs.edit().putString(KEY_CERT_ID, created).apply()
        return created
    }

    override fun lastMode(): TransportMode {
        val raw = prefs.getString(KEY_MODE, TransportMode.ANDROID_TV.name)
        return runCatching { TransportMode.valueOf(raw ?: TransportMode.ANDROID_TV.name) }
            .getOrDefault(TransportMode.ANDROID_TV)
    }

    override fun saveLastMode(mode: TransportMode) {
        prefs.edit().putString(KEY_MODE, mode.name).apply()
    }

    companion object {
        private const val KEY_DEVICES = "devices"
        private const val KEY_CERT_ID = "cert_id"
        private const val KEY_MODE = "mode"
    }
}
