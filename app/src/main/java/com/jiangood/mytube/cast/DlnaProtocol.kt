package com.jiangood.mytube.cast

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.URI
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/** A DLNA media renderer that exposes the UPnP AVTransport service. */
data class CastDevice(
    val id: String,
    val name: String,
    val location: String,
    val controlUrl: String,
    val serviceType: String,
    val model: String? = null,
)

/** The downloaded file that should be played on the selected device. */
data class CastMedia(
    val title: String,
    val contentUri: android.net.Uri,
)

internal const val AVTRANSPORT = "AVTransport"

/**
 * Parses an SSDP `M-SEARCH` response and returns its `LOCATION` header, which
 * points at the device description document.
 */
internal fun parseSsdpLocation(response: String): String? {
    for (line in response.lineSequence()) {
        val separator = line.indexOf(':')
        if (separator <= 0) continue
        if (line.substring(0, separator).trim().equals("LOCATION", ignoreCase = true)) {
            return line.substring(separator + 1).trim().ifEmpty { null }
        }
    }
    return null
}

/**
 * Reads a UPnP device description and extracts the friendly name and the
 * AVTransport control URL. Renderers sometimes put the AVTransport service in
 * an embedded device, so every service element is considered.
 */
internal fun parseDeviceDescription(xml: String, location: String): CastDevice? {
    val document = parseXml(xml) ?: return null
    val root = document.documentElement ?: return null
    val rootDevice = root.directChild("device") ?: root
    val model = rootDevice.directText("modelName")?.trim()?.takeIf { it.isNotEmpty() }
    val name = rootDevice.directText("friendlyName")?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?: model
        ?: runCatching { URI(location).host }.getOrNull()
        ?: return null
    val udn = rootDevice.directText("UDN")?.trim()?.takeIf { it.isNotEmpty() }
    val urlBase = (root.directText("URLBase") ?: rootDevice.directText("URLBase"))
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
    val base = urlBase ?: location

    val services = document.getElementsByTagName("service")
    for (index in 0 until services.length) {
        val service = services.item(index) as? Element ?: continue
        val serviceType = service.directText("serviceType")?.trim() ?: continue
        if (!serviceType.contains(":service:$AVTRANSPORT:")) continue
        val controlPath = service.directText("controlURL")?.trim()
            ?.takeIf { it.isNotEmpty() } ?: continue
        val controlUrl = runCatching {
            URI(base).resolve(controlPath).toString()
        }.getOrDefault(controlPath)
        return CastDevice(
            id = udn ?: location,
            name = name,
            location = location,
            controlUrl = controlUrl,
            serviceType = serviceType,
            model = model,
        )
    }
    return null
}

/** Builds the DIDL-Lite metadata that tells the renderer what it will play. */
internal fun buildDidl(title: String, url: String, mime: String): String = buildString {
    append("<DIDL-Lite")
    append(" xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\"")
    append(" xmlns:dc=\"http://purl.org/dc/elements/1.1/\"")
    append(" xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">")
    append("<item id=\"0\" parentID=\"-1\" restricted=\"1\">")
    append("<dc:title>").append(escapeXml(title)).append("</dc:title>")
    append("<upnp:class>object.item.videoItem</upnp:class>")
    append("<res protocolInfo=\"http-get:*:").append(escapeXml(mime)).append(":*\">")
    append(escapeXml(url))
    append("</res></item></DIDL-Lite>")
}

/** Wraps [action] and its arguments in a SOAP envelope. */
internal fun buildSoapEnvelope(
    serviceType: String,
    action: String,
    arguments: List<Pair<String, String>>,
): String = buildString {
    append("<?xml version=\"1.0\" encoding=\"utf-8\"?>")
    append("<s:Envelope")
    append(" xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\"")
    append(" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">")
    append("<s:Body><u:").append(action)
    append(" xmlns:u=\"").append(escapeXml(serviceType)).append("\">")
    for ((key, value) in arguments) {
        append('<').append(key).append('>')
        append(escapeXml(value))
        append("</").append(key).append('>')
    }
    append("</u:").append(action).append("></s:Body></s:Envelope>")
}

internal fun soapActionHeader(serviceType: String, action: String): String =
    "\"$serviceType#$action\""

/** Returns the text of the first element with [tag] in a SOAP response. */
internal fun parseSoapValue(xml: String, tag: String): String? {
    val document = parseXml(xml) ?: return null
    val nodes = document.getElementsByTagName("*")
    for (index in 0 until nodes.length) {
        val element = nodes.item(index) as? Element ?: continue
        val localName = element.localName
            ?: element.tagName.substringAfterLast(':')
        if (localName != tag) continue
        return element.textContent?.trim()?.takeIf { it.isNotEmpty() }
    }
    return null
}

internal fun parseClockSeconds(value: String?): Long? {
    val text = value?.trim()?.substringBefore('.')?.takeIf { it.isNotEmpty() }
        ?: return null
    val parts = text.split(':')
    if (parts.isEmpty() || parts.size > 3) return null
    var total = 0L
    for (part in parts) {
        val number = part.toLongOrNull() ?: return null
        if (number < 0) return null
        total = total * 60 + number
    }
    return total
}

internal fun formatClock(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0)
    return String.format(
        Locale.US,
        "%02d:%02d:%02d",
        safe / 3600,
        (safe % 3600) / 60,
        safe % 60,
    )
}

internal fun escapeXml(value: String): String = buildString(value.length + 16) {
    for (character in value) {
        when (character) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&apos;")
            else -> append(character)
        }
    }
}

private fun parseXml(xml: String): Document? = runCatching {
    val factory = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = false
        runCatching {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }
        runCatching {
            setFeature("http://xml.org/sax/features/external-general-entities", false)
        }
        runCatching {
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        }
    }
    factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
}.getOrNull()

private fun Element.directChild(tag: String): Element? {
    val children = childNodes
    for (index in 0 until children.length) {
        val node = children.item(index)
        if (node is Element && node.tagName == tag) return node
    }
    return null
}

private fun Element.directText(tag: String): String? =
    directChild(tag)?.textContent?.trim()?.takeIf { it.isNotEmpty() }
