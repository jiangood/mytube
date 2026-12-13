package com.jiangood.mytube.data.extractor

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import javax.xml.parsers.SAXParserFactory

/**
 * The extractor's YouTube service only advertises `en-GB`, so every InnerTube
 * request is sent with that language and YouTube auto-translates titles in
 * listings such as a channel's videos tab. The channel RSS feed always carries
 * the original title, which is also what [org.schabi.newpipe.extractor.stream.StreamInfo]
 * returns for the watch page (`videoDetails.title`). Reading the feed keeps
 * lists and the player showing the same title instead of an English
 * auto-translation.
 */
internal fun channelFeedUrl(channelId: String): String =
    "https://www.youtube.com/feeds/videos.xml?channel_id=$channelId"

/** Maps the video IDs of a channel feed to their (untranslated) titles. */
internal fun parseChannelFeedTitles(xml: String): Map<String, String> {
    val titles = linkedMapOf<String, String>()
    val handler = object : DefaultHandler() {
        private var inEntry = false
        private var field: String? = null
        private val text = StringBuilder()
        private var videoId: String? = null

        override fun startElement(
            uri: String?,
            localName: String?,
            qName: String?,
            attributes: Attributes?,
        ) {
            val name = localName?.takeIf { it.isNotEmpty() } ?: qName
            when {
                name == "entry" -> {
                    inEntry = true
                    videoId = null
                }
                inEntry && (name == "videoId" || name == "title") -> {
                    field = name
                    text.setLength(0)
                }
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (field != null) text.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String?, qName: String?) {
            val name = localName?.takeIf { it.isNotEmpty() } ?: qName
            when {
                name == "entry" -> inEntry = false
                inEntry && name == field -> {
                    val value = text.toString().trim()
                    when (name) {
                        "videoId" -> videoId = value
                        "title" -> videoId?.takeIf { it.isNotEmpty() && value.isNotEmpty() }
                            ?.let { titles[it] = value }
                    }
                    field = null
                }
            }
        }
    }
    val factory = SAXParserFactory.newInstance().apply {
        isNamespaceAware = true
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
    }
    return try {
        factory.newSAXParser().parse(InputSource(StringReader(xml)), handler)
        titles
    } catch (error: Exception) {
        // A broken or non-XML response should not break the listing; whatever
        // was parsed before the error is still usable.
        titles
    }
}
