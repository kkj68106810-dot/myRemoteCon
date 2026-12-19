package com.myremotecon.protocol.webos

import com.myremotecon.domain.ExternalInput
import com.myremotecon.domain.RemoteCommand

object WebOsInput {
    fun inputId(command: RemoteCommand): String? = when (command) {
        RemoteCommand.HDMI_1 -> "HDMI_1"
        RemoteCommand.HDMI_2 -> "HDMI_2"
        RemoteCommand.HDMI_3 -> "HDMI_3"
        RemoteCommand.HDMI_4 -> "HDMI_4"
        RemoteCommand.TV -> "TV"
        else -> null
    }

    fun commandFor(inputId: String): RemoteCommand? = when (inputId.uppercase()) {
        "HDMI_1", "HDMI1" -> RemoteCommand.HDMI_1
        "HDMI_2", "HDMI2" -> RemoteCommand.HDMI_2
        "HDMI_3", "HDMI3" -> RemoteCommand.HDMI_3
        "HDMI_4", "HDMI4" -> RemoteCommand.HDMI_4
        "TV", "DTV", "ATV" -> RemoteCommand.TV
        else -> null
    }

    fun parse(payload: Map<String, Any?>): List<ExternalInput> {
        return JsonLite.list(payload, "devices").mapNotNull { item ->
            val device = JsonLite.asObject(item)
            val id = JsonLite.string(device, "id") ?: return@mapNotNull null
            ExternalInput(
                id = id,
                label = JsonLite.string(device, "label") ?: id,
                connected = device["connected"] as? Boolean,
            )
        }
    }
}
