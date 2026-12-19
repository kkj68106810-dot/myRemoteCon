package com.myremotecon.protocol.webos

data class SsdpHit(
    val location: String?,
    val server: String?,
    val usn: String?,
    val st: String?,
    val host: String?,
)

object SsdpParser {
    const val SEARCH_TARGET = "urn:lge-com:service:webos-second-screen:1"
    const val MULTICAST_HOST = "239.255.255.250"
    const val MULTICAST_PORT = 1900

    fun searchRequest(st: String = SEARCH_TARGET, mx: Int = 2): String {
        return buildString {
            append("M-SEARCH * HTTP/1.1\r\n")
            append("HOST: $MULTICAST_HOST:$MULTICAST_PORT\r\n")
            append("MAN: \"ssdp:discover\"\r\n")
            append("MX: $mx\r\n")
            append("ST: $st\r\n")
            append("\r\n")
        }
    }

    fun parse(response: String): SsdpHit {
        val headers = mutableMapOf<String, String>()
        response.lineSequence().forEach { raw ->
            val line = raw.trim()
            val idx = line.indexOf(':')
            if (idx > 0) {
                headers[line.substring(0, idx).trim().uppercase()] = line.substring(idx + 1).trim()
            }
        }
        val location = headers["LOCATION"]
        return SsdpHit(
            location = location,
            server = headers["SERVER"],
            usn = headers["USN"],
            st = headers["ST"],
            host = hostFromLocation(location),
        )
    }

    fun isWebOs(hit: SsdpHit, raw: String): Boolean {
        val blob = listOfNotNull(hit.st, hit.usn, hit.server, raw).joinToString(" ").lowercase()
        return blob.contains("lge") || blob.contains("webos") || blob.contains("webos-second-screen")
    }

    fun hostFromLocation(location: String?): String? {
        if (location.isNullOrBlank()) return null
        val withoutScheme = location.substringAfter("://", location)
        val hostPort = withoutScheme.substringBefore("/")
        return hostPort.substringBefore(":").ifBlank { null }
    }

    fun friendlyNameFromDescription(xml: String): String? {
        val match = Regex("<friendlyName>(.*?)</friendlyName>", RegexOption.IGNORE_CASE).find(xml)
        return match?.groupValues?.getOrNull(1)?.trim()?.ifBlank { null }
    }
}
