package com.jiangood.mytube

import com.jiangood.mytube.cast.RangeRequest
import com.jiangood.mytube.cast.buildDidl
import com.jiangood.mytube.cast.buildSoapEnvelope
import com.jiangood.mytube.cast.parseClockSeconds
import com.jiangood.mytube.cast.parseDeviceDescription
import com.jiangood.mytube.cast.parseRangeHeader
import com.jiangood.mytube.cast.parseSoapValue
import com.jiangood.mytube.cast.parseSsdpLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DlnaProtocolTest {

    @Test
    fun readsSsdpLocationHeader() {
        val response = """
            HTTP/1.1 200 OK
            CACHE-CONTROL: max-age=1800
            Location: http://192.168.1.20:49152/description.xml
            ST: urn:schemas-upnp-org:device:MediaRenderer:1
        """.trimIndent()
        assertEquals(
            "http://192.168.1.20:49152/description.xml",
            parseSsdpLocation(response),
        )
        assertNull(parseSsdpLocation("HTTP/1.1 200 OK\r\nST: ssdp:all"))
    }

    @Test
    fun parsesDeviceDescriptionAndResolvesControlUrl() {
        val xml = """
            <?xml version="1.0"?>
            <root xmlns="urn:schemas-upnp-org:device-1-0">
              <URLBase>http://192.168.1.20:49152/</URLBase>
              <device>
                <deviceType>urn:schemas-upnp-org:device:MediaRenderer:1</deviceType>
                <friendlyName>Living Room TV</friendlyName>
                <modelName>Smart TV</modelName>
                <UDN>uuid:renderer-1</UDN>
                <serviceList>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                    <serviceId>urn:upnp-org:serviceId:AVTransport</serviceId>
                    <controlURL>/AVTransport/control</controlURL>
                  </service>
                </serviceList>
              </device>
            </root>
        """.trimIndent()

        val device = parseDeviceDescription(xml, "http://192.168.1.20:49152/description.xml")
        assertEquals("Living Room TV", device?.name)
        assertEquals("Smart TV", device?.model)
        assertEquals("uuid:renderer-1", device?.id)
        assertEquals(
            "http://192.168.1.20:49152/AVTransport/control",
            device?.controlUrl,
        )
        assertEquals(
            "urn:schemas-upnp-org:service:AVTransport:1",
            device?.serviceType,
        )
    }

    @Test
    fun fallsBackToLocationForRelativeControlUrl() {
        val xml = """
            <root xmlns="urn:schemas-upnp-org:device-1-0">
              <device>
                <friendlyName>Bedroom</friendlyName>
                <serviceList>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:AVTransport:2</serviceType>
                    <controlURL>control/avt</controlURL>
                  </service>
                </serviceList>
              </device>
            </root>
        """.trimIndent()

        val device = parseDeviceDescription(
            xml,
            "http://192.168.1.30:8080/description.xml",
        )
        assertEquals("http://192.168.1.30:8080/control/avt", device?.controlUrl)
        assertEquals("http://192.168.1.30:8080/description.xml", device?.id)
    }

    @Test
    fun ignoresDescriptionsWithoutAvTransport() {
        val xml = """
            <root xmlns="urn:schemas-upnp-org:device-1-0">
              <device>
                <friendlyName>Router</friendlyName>
                <serviceList>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:WANIPConnection:1</serviceType>
                    <controlURL>/control</controlURL>
                  </service>
                </serviceList>
              </device>
            </root>
        """.trimIndent()
        assertNull(parseDeviceDescription(xml, "http://192.168.1.1/description.xml"))
    }

    @Test
    fun didlMetadataEscapesTitleAndUrl() {
        val didl = buildDidl(
            title = "Tom & Jerry <1>",
            url = "http://192.168.1.5:9000/media/a?x=1&y=2",
            mime = "video/mp4",
        )
        assertTrue(didl.contains("<dc:title>Tom &amp; Jerry &lt;1&gt;</dc:title>"))
        assertTrue(didl.contains("x=1&amp;y=2"))
        assertTrue(didl.contains("protocolInfo=\"http-get:*:video/mp4:*\""))
    }

    @Test
    fun soapEnvelopeEscapesArguments() {
        val envelope = buildSoapEnvelope(
            serviceType = "urn:schemas-upnp-org:service:AVTransport:1",
            action = "SetAVTransportURI",
            arguments = listOf(
                "InstanceID" to "0",
                "CurrentURIMetaData" to "<DIDL-Lite>&</DIDL-Lite>",
            ),
        )
        assertTrue(envelope.contains("<u:SetAVTransportURI"))
        assertTrue(envelope.contains("&lt;DIDL-Lite&gt;&amp;&lt;/DIDL-Lite&gt;"))
        assertTrue(envelope.contains("xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\""))
    }

    @Test
    fun parsesSoapResponseValues() {
        val xml = """
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/">
              <s:Body>
                <u:GetTransportInfoResponse>
                  <CurrentTransportState>PLAYING</CurrentTransportState>
                  <CurrentTransportStatus>OK</CurrentTransportStatus>
                </u:GetTransportInfoResponse>
              </s:Body>
            </s:Envelope>
        """.trimIndent()
        assertEquals("PLAYING", parseSoapValue(xml, "CurrentTransportState"))
        assertNull(parseSoapValue(xml, "Missing"))
    }

    @Test
    fun parsesUpnpClockValues() {
        assertEquals(3723L, parseClockSeconds("01:02:03"))
        assertEquals(123L, parseClockSeconds("2:03"))
        assertEquals(63L, parseClockSeconds("00:01:03.500"))
        assertNull(parseClockSeconds("not a time"))
        assertNull(parseClockSeconds(null))
    }

    @Test
    fun parsesByteRanges() {
        assertEquals(RangeRequest.None, parseRangeHeader(null, 1000))
        assertEquals(RangeRequest.Valid(0, 999), parseRangeHeader("bytes=0-", 1000))
        assertEquals(RangeRequest.Valid(100, 199), parseRangeHeader("bytes=100-199", 1000))
        assertEquals(RangeRequest.Valid(500, 999), parseRangeHeader("bytes=-500", 1000))
        assertEquals(RangeRequest.Valid(900, 999), parseRangeHeader("bytes=900-2000", 1000))
        assertEquals(RangeRequest.Unsatisfiable, parseRangeHeader("bytes=1000-", 1000))
        assertEquals(RangeRequest.Ignore, parseRangeHeader("bytes=0-1,5-9", 1000))
        assertEquals(RangeRequest.Ignore, parseRangeHeader("items=0-1", 1000))
    }
}
