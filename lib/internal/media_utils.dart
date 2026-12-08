import 'dart:math';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:http/http.dart';
import 'package:newpipeextractor_dart/newpipeextractor_dart.dart';
import 'package:palette_generator/palette_generator.dart';
import 'package:songtube/internal/global.dart';
import 'package:songtube/internal/models/colors_palette.dart';

/// Palette cache key for a given media id.
String paletteId(String id) =>
  '${MediaUtils.removeToxicSymbols((id.split('/').last).replaceAll(' ', '').trim())}-palette';

class MediaUtils {

  // Generate Colors Palette from any given video id (if it doesnt exist)
  static Future<ColorsPalette?> generateVideoColorsPalette(YoutubeVideo video) async {
    final palette = sharedPreferences.getString(paletteId(video.videoInfo.id!));
    if (palette != null) {
      return ColorsPalette.fromJson(palette);
    } else {
      final thumbnail = video.videoInfo.thumbnails.lowestResOrNull;
      if (thumbnail == null) {
        return ColorsPalette(dominant: null, vibrant: null);
      }
      try {
        Stopwatch paletteStopwatch = Stopwatch()..start();
        final result = await PaletteGenerator.fromImageProvider(NetworkImage(thumbnail));
        paletteStopwatch.stop();
        if (kDebugMode) {
          print('Palette: ${paletteId(video.videoInfo.id!)} took ${paletteStopwatch.elapsed.inMilliseconds}ms');
        }
        final colors = ColorsPalette(dominant: result.dominantColor?.color, vibrant: result.vibrantColor?.color);
        return colors;
      } catch (_) {
        if (kDebugMode) {
          print('Palette: ${paletteId(video.videoInfo.id!)} failed');
        }
        return null;
      }
    }
  }

  static String removeToxicSymbols(String string) {
    final toxicSymbolsRegex = RegExp(r'Container.|\/|\\|\*|\?|\"|\<|\>|\:|\!|\[|\]|\¡');
    return string.replaceAll(toxicSymbolsRegex, '');
  }

  static const _chars = 'AaBbCcDdEeFfGgHhIiJjKkLlMmNnOoPpQqRrSsTtUuVvWwXxYyZz1234567890';
  static const _letters = 'qwertyuiopasdfghjlcvbnm';
  static String getRandomString(int length) => String.fromCharCodes(Iterable.generate(
      length, (_) => _chars.codeUnitAt(Random().nextInt(_chars.length))));
  static String getRandomLetter() => String.fromCharCodes(Iterable.generate(
    1, (_) => _letters
    .codeUnitAt(Random().nextInt(_letters.length))
  ));

  static Future<int?> getContentSize(String url, {int? timeout}) async {
    try {
      var response = await head(Uri.parse(url), headers: const {}).timeout(Duration(seconds: timeout ?? 3));
      final size = int.tryParse(response.headers['content-length']!);
      return size;
    } catch (_) {}
    return null;
  }

}

extension Unique<E, Id> on List<E> {
  List<E> unique([Id Function(E element)? id, bool inplace = true]) {
    final ids = Set();
    var list = inplace ? this : List<E>.from(this);
    list.retainWhere((x) => ids.add(id != null ? id(x) : x as Id));
    return list;
  }
}

/// Safe access to the image URL lists newpipeextractor_dart exposes
/// (`thumbnails`, `uploaderAvatars`, `avatars`, `banners`).
///
/// Those fields are built by `Parse.imageList`, which returns an *empty list*
/// rather than null when the data is missing or malformed. That makes a `!`
/// null-assertion pass while `.first` / `.last` still throw
/// "Bad state: No element". `thumbnails?.last ?? ''` has the same problem: the
/// `.last` is evaluated before the `??` can supply a fallback.
///
/// Use these instead of indexing those lists directly.
extension ImageUrlList on List<String>? {
  /// Highest-resolution URL, or null when there is none.
  String? get highestResOrNull {
    final list = this;
    return (list == null || list.isEmpty) ? null : list.last;
  }

  /// Lowest-resolution URL, or null when there is none.
  String? get lowestResOrNull {
    final list = this;
    return (list == null || list.isEmpty) ? null : list.first;
  }
}

/// Convenience for the common "show this remote image, or nothing" case.
/// Returns null when [url] is null or empty, which every ImageFade/Image
/// call site here already treats as "use the placeholder".
ImageProvider? networkImageOrNull(String? url) =>
    (url == null || url.isEmpty) ? null : NetworkImage(url);
