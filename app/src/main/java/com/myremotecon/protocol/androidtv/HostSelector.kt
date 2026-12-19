package com.myremotecon.protocol.androidtv

object HostSelector {
    fun preferReachableHost(candidates: List<String?>): String? {
        val normalized = candidates.mapNotNull { normalize(it) }.distinct()
        return normalized.firstOrNull { isIpv4(it) && !it.startsWith("127.") }
            ?: normalized.firstOrNull { isIpv4(it) }
            ?: normalized.firstOrNull { isIpv6(it) && !isLinkLocalIpv6(it) }
            ?: normalized.firstOrNull()
    }

    fun normalize(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        var host = raw.trim()
        if (host.startsWith("[") && host.contains("]")) {
            host = host.substring(1, host.indexOf(']'))
        }
        val zone = host.indexOf('%')
        if (zone >= 0) host = host.substring(0, zone)
        return host.ifBlank { null }
    }

    fun isIpv4(host: String): Boolean {
        val parts = host.split('.')
        return parts.size == 4 && parts.all { part ->
            part.toIntOrNull()?.let { it in 0..255 } == true
        }
    }

    fun isIpv6(host: String): Boolean = host.contains(':')

    fun isLinkLocalIpv6(host: String): Boolean =
        host.startsWith("fe80:", ignoreCase = true)
}
