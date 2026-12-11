package com.jiangood.mytube.cast

import java.io.IOException

/** Sends UPnP AVTransport actions to a discovered media renderer. */
internal class DlnaClient {

    fun fetchDescription(location: String): String? = runCatching {
        val response = DlnaHttp.get(location)
        if (response.status == 200) {
            String(response.body, Charsets.UTF_8)
        } else {
            null
        }
    }.getOrNull()

    fun setAvTransportUri(device: CastDevice, url: String, metadata: String) {
        invoke(
            device = device,
            action = "SetAVTransportURI",
            arguments = listOf(
                "InstanceID" to "0",
                "CurrentURI" to url,
                "CurrentURIMetaData" to metadata,
            ),
        )
    }

    fun play(device: CastDevice) {
        invoke(
            device = device,
            action = "Play",
            arguments = listOf(
                "InstanceID" to "0",
                "Speed" to "1",
            ),
        )
    }

    fun pause(device: CastDevice) {
        invoke(device, "Pause", listOf("InstanceID" to "0"))
    }

    fun stop(device: CastDevice) {
        invoke(device, "Stop", listOf("InstanceID" to "0"))
    }

    fun seek(device: CastDevice, seconds: Long) {
        invoke(
            device = device,
            action = "Seek",
            arguments = listOf(
                "InstanceID" to "0",
                "Unit" to "REL_TIME",
                "Target" to formatClock(seconds),
            ),
        )
    }

    fun transportState(device: CastDevice): String? {
        val xml = invoke(device, "GetTransportInfo", listOf("InstanceID" to "0"))
        return parseSoapValue(xml, "CurrentTransportState")
    }

    /** Returns the playback position and duration in seconds. */
    fun position(device: CastDevice): Pair<Long, Long>? {
        val xml = invoke(device, "GetPositionInfo", listOf("InstanceID" to "0"))
        val position = parseClockSeconds(parseSoapValue(xml, "RelTime"))
        val duration = parseClockSeconds(parseSoapValue(xml, "TrackDuration"))
        return if (position != null || duration != null) {
            (position ?: 0L) to (duration ?: 0L)
        } else {
            null
        }
    }

    private fun invoke(
        device: CastDevice,
        action: String,
        arguments: List<Pair<String, String>>,
    ): String {
        val response = DlnaHttp.post(
            url = device.controlUrl,
            headers = mapOf(
                "Content-Type" to "text/xml; charset=\"utf-8\"",
                "SOAPACTION" to soapActionHeader(device.serviceType, action),
            ),
            body = buildSoapEnvelope(device.serviceType, action, arguments),
        )
        if (response.status !in 200..299) {
            throw IOException(
                "UPnP $action on ${device.name} failed with HTTP ${response.status}",
            )
        }
        return String(response.body, Charsets.UTF_8)
    }
}
