package com.jiangood.mytube.ui.player

import androidx.annotation.StringRes
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import com.jiangood.mytube.R
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ContentNotSupportedException
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.UnsupportedContentInCountryException
import org.schabi.newpipe.extractor.exceptions.YoutubeMusicPremiumContentException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * A user-facing reason for a failed playback attempt.
 *
 * The player previously showed the same generic message for every failure,
 * which made it impossible to tell a network problem from an age restriction
 * or an expired stream URL. Each reason maps to a localized string so the UI
 * can explain what actually went wrong.
 */
enum class PlayerFailureReason(@StringRes val messageRes: Int) {
    Network(R.string.error_reason_network),
    Timeout(R.string.error_reason_timeout),
    Tls(R.string.error_reason_tls),
    Captcha(R.string.error_reason_captcha),
    AgeRestricted(R.string.error_reason_age_restricted),
    Private(R.string.error_reason_private),
    Geographic(R.string.error_reason_geographic),
    Paid(R.string.error_reason_paid),
    Unavailable(R.string.error_reason_unavailable),
    Extraction(R.string.error_reason_extraction),
    NoStream(R.string.error_reason_no_stream),
    Server(R.string.error_reason_server),
    Unsupported(R.string.error_reason_unsupported),
    Decoding(R.string.error_reason_decoding),
    Service(R.string.error_reason_service),
    Unknown(R.string.error_reason_unknown),
}

/** A failed playback attempt, with a reason plus optional technical detail. */
data class PlaybackFailure(
    val reason: PlayerFailureReason,
    val detail: String? = null,
)

/** Classifies a failure raised while extracting video details. */
fun Throwable.toPlayerFailureReason(): PlayerFailureReason {
    var sawExtractionError = false
    var current: Throwable? = this
    var depth = 0
    while (current != null && depth < 10) {
        when (current) {
            is SocketTimeoutException -> return PlayerFailureReason.Timeout
            is InterruptedIOException -> {
                if (current.message?.contains("timeout", ignoreCase = true) == true) {
                    return PlayerFailureReason.Timeout
                }
            }
            is SSLException -> return PlayerFailureReason.Tls
            is UnknownHostException,
            is ConnectException,
            is NoRouteToHostException,
            is SocketException -> return PlayerFailureReason.Network
            is ReCaptchaException -> return PlayerFailureReason.Captcha
            is AgeRestrictedContentException -> return PlayerFailureReason.AgeRestricted
            is PrivateContentException -> return PlayerFailureReason.Private
            is GeographicRestrictionException,
            is UnsupportedContentInCountryException -> return PlayerFailureReason.Geographic
            is PaidContentException,
            is YoutubeMusicPremiumContentException -> return PlayerFailureReason.Paid
            is ContentNotSupportedException -> return PlayerFailureReason.Unsupported
            is ContentNotAvailableException -> return PlayerFailureReason.Unavailable
            is ExtractionException -> sawExtractionError = true
            is IOException -> {
                if (current.message?.contains("timeout", ignoreCase = true) == true) {
                    return PlayerFailureReason.Timeout
                }
            }
        }
        current = current.cause
        depth++
    }
    return if (sawExtractionError) PlayerFailureReason.Extraction else PlayerFailureReason.Unknown
}

/** Classifies a Media3 playback error. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
fun PlaybackException.toPlayerFailureReason(): PlayerFailureReason = when (errorCode) {
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
    PlaybackException.ERROR_CODE_TIMEOUT -> PlayerFailureReason.Timeout

    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
    PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED,
    PlaybackException.ERROR_CODE_DISCONNECTED -> PlayerFailureReason.Network

    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
    PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
    PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
    PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE -> PlayerFailureReason.Server

    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
    PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
    PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
    PlaybackException.ERROR_CODE_NOT_SUPPORTED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> PlayerFailureReason.Unsupported

    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
    PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
    PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED,
    PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
    PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
    PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_INIT_FAILED,
    PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_WRITE_FAILED,
    PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED,
    PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED -> PlayerFailureReason.Decoding

    PlaybackException.ERROR_CODE_PREMIUM_ACCOUNT_REQUIRED -> PlayerFailureReason.Paid
    PlaybackException.ERROR_CODE_NOT_AVAILABLE_IN_REGION -> PlayerFailureReason.Geographic

    else -> cause?.toPlayerFailureReason() ?: PlayerFailureReason.Unknown
}

/** A short technical detail line shown under the human-readable reason. */
fun Throwable.failureDetail(): String {
    val message = message?.takeIf { it.isNotBlank() }?.take(240)
    val name = javaClass.simpleName.ifBlank { javaClass.name }
    return if (message == null) name else "$name: $message"
}

/** Includes the Media3 error code and the HTTP status when available. */
fun PlaybackException.failureDetail(): String {
    val chain = generateSequence<Throwable>(this) { it.cause }
    val httpCode = chain
        .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
        .firstOrNull()
        ?.responseCode
    val rootMessage = chain
        .mapNotNull { it.message?.takeIf(String::isNotBlank) }
        .lastOrNull()
        ?.take(240)
    return buildString {
        append(errorCodeName)
        if (httpCode != null) append(" · HTTP ").append(httpCode)
        if (!rootMessage.isNullOrBlank() && rootMessage != errorCodeName) {
            append(" · ").append(rootMessage)
        }
    }
}
