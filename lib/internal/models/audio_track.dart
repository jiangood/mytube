import 'dart:convert';

import 'package:newpipeextractor_dart/newpipeextractor_dart.dart';
import 'package:mytube/internal/language_tag.dart';

/// Which kind of audio track a YouTube stream carries.
///
/// Videos can have more than one audio track: the original audio plus dubs
/// (including YouTube's automatic dubs) and audio descriptions. They are
/// served as separate DASH streams that only differ by the `xtags` protobuf
/// embedded in their URL. The extractor keeps all of them, so simply taking
/// the stream with the highest bitrate can end up playing an English dub of a
/// Chinese video.
enum AudioTrackType { original, dubbed, descriptive, secondary }

/// Returns the audio track type of an extracted [AudioOnlyStream], or null
/// when the stream has no track metadata (single-track videos).
AudioTrackType? audioTrackTypeOf(AudioOnlyStream stream) =>
    audioTrackTypeFromUrl(stream.url);

/// Reads the audio track type encoded in the `xtags` query parameter of a
/// YouTube audio stream URL.
///
/// Returns null when the parameter is missing or cannot be parsed; callers
/// should treat that as "original" since videos with a single audio track do
/// not carry the parameter at all.
AudioTrackType? audioTrackTypeFromUrl(String? url) {
  final xtags = _xtagsFromUrl(url);
  if (xtags == null || xtags.isEmpty) return null;
  try {
    final bytes = base64Url.decode(base64Url.normalize(xtags));
    return switch (_readKeyValue(bytes, 'acont')) {
      'original' => AudioTrackType.original,
      'dubbed' || 'dubbed-auto' => AudioTrackType.dubbed,
      'descriptive' => AudioTrackType.descriptive,
      'secondary' => AudioTrackType.secondary,
      _ => null,
    };
  } catch (_) {
    // Malformed metadata must never break playback.
    return null;
  }
}

/// Language of the audio track encoded in the `lang` key of the stream's
/// `xtags`, normalized to a primary subtag (`zh-CN` -> `zh`), or null when the
/// stream is not tagged with a language.
String? audioTrackLanguageFromUrl(String? url) {
  final xtags = _xtagsFromUrl(url);
  if (xtags == null || xtags.isEmpty) return null;
  try {
    final bytes = base64Url.decode(base64Url.normalize(xtags));
    return normalizeLanguageTag(_readKeyValue(bytes, 'lang'));
  } catch (_) {
    // Malformed metadata must never break playback.
    return null;
  }
}

/// Language of an extracted [AudioOnlyStream], or null when it is untagged.
String? audioTrackLanguageOf(AudioOnlyStream stream) =>
    audioTrackLanguageFromUrl(stream.url);

extension YoutubeVideoAudioTracks on YoutubeVideo {
  /// Audio streams of the original track, never of a dub or audio
  /// description. Falls back to every audio stream when no track is tagged,
  /// which is the case for videos with a single audio track.
  List<AudioOnlyStream> get originalAudioStreams {
    final streams = audioOnlyStreams ?? const <AudioOnlyStream>[];
    final original = streams
        .where((stream) => audioTrackTypeOf(stream) == AudioTrackType.original)
        .toList();
    if (original.isNotEmpty) return original;

    // Videos with a single audio track carry no metadata at all.
    final untagged = streams
        .where((stream) => audioTrackTypeOf(stream) == null)
        .toList();
    if (untagged.isNotEmpty) return untagged;

    // The extractor did not expose the original track: prefer a plain dub over
    // an audio description, which would otherwise narrate the video.
    final dubbed = streams
        .where((stream) => audioTrackTypeOf(stream) == AudioTrackType.dubbed)
        .toList();
    if (dubbed.isNotEmpty) return dubbed;
    return streams;
  }

  /// Original audio stream with the highest bitrate.
  AudioOnlyStream? get originalAudioWithHighestQuality =>
      _highestBitrate(originalAudioStreams);

  /// Original AAC (m4a) audio stream with the highest bitrate, falling back to
  /// the best original audio stream.
  AudioOnlyStream? get originalAudioWithBestAacQuality =>
      _highestBitrateOfFormat(originalAudioStreams, 'm4a') ??
      originalAudioWithHighestQuality;

  /// Original audio stream matching the container of [videoStream] (m4a for
  /// mp4 videos, webm for webm videos), falling back to the best original
  /// audio stream.
  AudioOnlyStream? originalAudioWithBestMatchForVideoStream(
    VideoOnlyStream videoStream,
  ) {
    final formatName = switch (videoStream.formatSuffix) {
      'mp4' => 'm4a',
      'webm' => 'webm',
      _ => null,
    };
    if (formatName == null) return originalAudioWithHighestQuality;
    return _highestBitrateOfFormat(originalAudioStreams, formatName) ??
        originalAudioWithHighestQuality;
  }

  /// Audio streams to play for a user whose language is [languageCode].
  ///
  /// The tracks tagged by YouTube with a matching language win, dub or not, so
  /// a Chinese user watching an English video hears the Chinese dub. Audio
  /// descriptions are never picked here since they narrate the video. When
  /// nothing matches, the original audio is kept, so videos without dubs (and
  /// users of the video's own language) play exactly as before.
  List<AudioOnlyStream> audioStreamsForLanguage(String? languageCode) {
    final language = normalizeLanguageTag(languageCode);
    if (language != null) {
      final matching = (audioOnlyStreams ?? const <AudioOnlyStream>[])
          .where((stream) => audioTrackLanguageOf(stream) == language)
          .where((stream) => audioTrackTypeOf(stream) != AudioTrackType.descriptive)
          .toList();
      if (matching.isNotEmpty) return matching;
    }
    return originalAudioStreams;
  }

  /// One stream per distinct track (type and language), highest bitrate
  /// first. Used by the manual audio track picker.
  List<AudioOnlyStream> get distinctAudioTracks {
    final streams = [...?audioOnlyStreams]
      ..sort((a, b) => b.averageBitrate.compareTo(a.averageBitrate));
    final seen = <String>{};
    final tracks = <AudioOnlyStream>[];
    for (final stream in streams) {
      final key = '${audioTrackTypeOf(stream)}|${audioTrackLanguageOf(stream)}';
      if (seen.add(key)) tracks.add(stream);
    }
    return tracks;
  }

  /// Audio stream in the user's language with the highest bitrate.
  AudioOnlyStream? audioWithHighestQualityForLanguage(String? languageCode) =>
      _highestBitrate(audioStreamsForLanguage(languageCode));

  /// Audio stream in the user's language with the best AAC (m4a) quality,
  /// falling back to the best track in that language.
  AudioOnlyStream? audioWithBestAacQualityForLanguage(String? languageCode) =>
      _highestBitrateOfFormat(audioStreamsForLanguage(languageCode), 'm4a') ??
      audioWithHighestQualityForLanguage(languageCode);

  /// Audio stream in the user's language matching the container of
  /// [videoStream] (m4a for mp4 videos, webm for webm videos), falling back to
  /// the best track in that language.
  AudioOnlyStream? audioWithBestMatchForVideoStream(
    VideoOnlyStream videoStream, {
    String? languageCode,
  }) {
    final streams = audioStreamsForLanguage(languageCode);
    final formatName = switch (videoStream.formatSuffix) {
      'mp4' => 'm4a',
      'webm' => 'webm',
      _ => null,
    };
    if (formatName == null) return _highestBitrate(streams);
    return _highestBitrateOfFormat(streams, formatName) ??
        _highestBitrate(streams);
  }
}

AudioOnlyStream? _highestBitrate(List<AudioOnlyStream> streams) {
  AudioOnlyStream? best;
  for (final stream in streams) {
    if (best == null || stream.averageBitrate > best.averageBitrate) {
      best = stream;
    }
  }
  return best;
}

AudioOnlyStream? _highestBitrateOfFormat(
  List<AudioOnlyStream> streams,
  String formatName,
) => _highestBitrate(
  streams.where((stream) => stream.formatName == formatName).toList(),
);

String? _xtagsFromUrl(String? url) {
  if (url == null) return null;
  try {
    return Uri.parse(url).queryParameters['xtags'];
  } catch (_) {
    return null;
  }
}

/// XTags is a protobuf message of repeated `{ key, value }` pairs. Returns the
/// value stored under [key], or null when the key is absent.
String? _readKeyValue(List<int> bytes, String key) {
  var offset = 0;
  while (offset < bytes.length) {
    final (tag, afterTag) = _readVarint(bytes, offset);
    offset = afterTag;
    final fieldNumber = tag >> 3;
    final wireType = tag & 0x7;
    if (wireType != 2) {
      offset = _skipField(bytes, offset, wireType);
      continue;
    }
    final (length, afterLength) = _readVarint(bytes, offset);
    final end = afterLength + length;
    if (end > bytes.length) throw const FormatException('Truncated field');
    if (fieldNumber == 1) {
      final pair = _readPair(bytes.sublist(afterLength, end));
      if (pair.$1 == key) return pair.$2;
    }
    offset = end;
  }
  return null;
}

(String?, String?) _readPair(List<int> bytes) {
  String? key;
  String? value;
  var offset = 0;
  while (offset < bytes.length) {
    final (tag, afterTag) = _readVarint(bytes, offset);
    offset = afterTag;
    final fieldNumber = tag >> 3;
    final wireType = tag & 0x7;
    if (wireType != 2) {
      offset = _skipField(bytes, offset, wireType);
      continue;
    }
    final (length, afterLength) = _readVarint(bytes, offset);
    final end = afterLength + length;
    if (end > bytes.length) throw const FormatException('Truncated field');
    final text = utf8.decode(
      bytes.sublist(afterLength, end),
      allowMalformed: true,
    );
    if (fieldNumber == 1) key = text;
    if (fieldNumber == 2) value = text;
    offset = end;
  }
  return (key, value);
}

int _skipField(List<int> bytes, int offset, int wireType) {
  switch (wireType) {
    case 0:
      return _readVarint(bytes, offset).$2;
    case 1:
      return offset + 8;
    case 5:
      return offset + 4;
    default:
      throw const FormatException('Unsupported wire type');
  }
}

(int, int) _readVarint(List<int> bytes, int offset) {
  var result = 0;
  var shift = 0;
  while (true) {
    if (offset >= bytes.length) throw const FormatException('Truncated varint');
    final byte = bytes[offset++];
    result |= (byte & 0x7f) << shift;
    if ((byte & 0x80) == 0) return (result, offset);
    shift += 7;
    if (shift > 63) throw const FormatException('Varint too long');
  }
}
