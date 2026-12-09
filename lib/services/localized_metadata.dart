import 'dart:convert';

import 'package:http/http.dart' as http;
import 'package:newpipeextractor_dart/newpipeextractor_dart.dart';
import 'package:mytube/internal/language_tag.dart';

/// Localizes a video's title and description the way YouTube itself shows
/// them in the device language.
///
/// The extractor reads a video's metadata from the player response, which
/// always carries the video's original title and description. YouTube only
/// serves the translated metadata on the watch page, so videos with creator
/// provided translations (or YouTube's automatic ones) still show an English
/// title in a Chinese app. The watch page's initial data is fetched here and
/// its localized metadata replaces the original one when available.
///
/// Localization is an enhancement, never a requirement: any failure keeps the
/// metadata returned by the extractor.
class LocalizedMetadata {
  LocalizedMetadata._();

  static const _userAgent =
      'Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 '
      'Firefox/128.0';

  /// Localization must never delay playback for long: on timeout the original
  /// metadata is kept.
  static const _timeout = Duration(seconds: 3);

  /// Replaces the title and description of [video] with the ones YouTube shows
  /// for [languageCode].
  static Future<void> apply(YoutubeVideo video, String? languageCode) async {
    final language = normalizeLanguageTag(languageCode);
    final videoId = video.videoInfo.id;
    if (videoId == null || videoId.isEmpty || language == null) return;
    try {
      final metadata =
          await _fetch(videoId, language).timeout(_timeout);
      if (metadata == null) return;
      final (title, description) = metadata;
      if (title != null && title.isNotEmpty) video.videoInfo.name = title;
      if (description != null && description.isNotEmpty) {
        video.videoInfo.description = description;
      }
    } catch (_) {
      // Keep the extractor's metadata.
    }
  }

  static Future<(String?, String?)?> _fetch(
    String videoId,
    String language,
  ) async {
    final response = await http.get(
      Uri.https('www.youtube.com', '/watch', {
        'v': videoId,
        'hl': language,
        'persist_hl': '1',
      }),
      headers: {
        'user-agent': _userAgent,
        'accept-language': acceptLanguageHeaderFor(language),
        // Skips the consent interstitial, as yt-dlp does.
        'cookie': 'SOCS=CAI',
      },
    );
    if (response.statusCode != 200) return null;
    return parse(response.body);
  }

  /// Extracts the localized title and description from a watch page.
  ///
  /// Returns null when the page has no initial data (for example a consent or
  /// error page). Exposed for tests.
  static (String?, String?)? parse(String html) {
    final data = _initialData(html);
    if (data == null) return null;
    final contents = _path(data, [
      'contents',
      'twoColumnWatchNextResults',
      'results',
      'results',
      'contents',
    ]);
    if (contents is! List) return null;
    String? title;
    String? description;
    for (final entry in contents) {
      if (entry is! Map) continue;
      final primary = entry['videoPrimaryInfoRenderer'];
      if (primary is Map) title ??= _text(primary['title']);
      final secondary = entry['videoSecondaryInfoRenderer'];
      if (secondary is Map) description ??= _description(secondary);
    }
    return (title, description);
  }

  static Map<String, dynamic>? _initialData(String html) {
    // Modern pages: `var ytInitialData = {...};` (also `window["ytInitialData"]`).
    final assignment = RegExp(r'ytInitialData\s*=\s*\{').firstMatch(html);
    if (assignment != null) {
      final start = assignment.end - 1;
      final end = _closingBrace(html, start);
      if (end != -1) {
        final data = _decode(html.substring(start, end + 1));
        if (data != null) return data;
      }
    }
    // Some pages put the same JSON in a dedicated script element.
    final script = RegExp(
      r'<script[^>]*id="yt-initial-data"[^>]*>([\s\S]*?)</script>',
    ).firstMatch(html);
    if (script != null) return _decode(script.group(1)!);
    return null;
  }

  static Map<String, dynamic>? _decode(String json) {
    try {
      final decoded = jsonDecode(json);
      return decoded is Map<String, dynamic> ? decoded : null;
    } catch (_) {
      return null;
    }
  }

  /// Index of the `}` matching the `{` at [openIndex], ignoring braces inside
  /// JSON strings. Returns -1 when the object is not terminated.
  static int _closingBrace(String text, int openIndex) {
    var depth = 0;
    var inString = false;
    var escaped = false;
    for (var i = openIndex; i < text.length; i++) {
      final char = text[i];
      if (inString) {
        if (escaped) {
          escaped = false;
        } else if (char == '\\') {
          escaped = true;
        } else if (char == '"') {
          inString = false;
        }
        continue;
      }
      if (char == '"') {
        inString = true;
      } else if (char == '{') {
        depth++;
      } else if (char == '}') {
        depth--;
        if (depth == 0) return i;
      }
    }
    return -1;
  }

  static dynamic _path(dynamic node, List<String> path) {
    var current = node;
    for (final key in path) {
      if (current is! Map) return null;
      current = current[key];
    }
    return current;
  }

  static String? _description(Map secondary) {
    final attributed = secondary['attributedDescription'];
    if (attributed is Map) {
      final content = attributed['content'];
      if (content is String && content.isNotEmpty) return content;
    }
    return _text(secondary['description']);
  }

  /// Joins the `runs`/`simpleText` text of a TextRenderer-like object.
  static String? _text(dynamic node) {
    if (node is! Map) return null;
    final simple = node['simpleText'];
    if (simple is String && simple.isNotEmpty) return simple;
    final runs = node['runs'];
    if (runs is! List) return null;
    final buffer = StringBuffer();
    for (final run in runs) {
      if (run is Map) {
        final text = run['text'];
        if (text is String) buffer.write(text);
      }
    }
    final result = buffer.toString();
    return result.isEmpty ? null : result;
  }
}
