/// Helpers to compare the language the user reads (the app language) with the
/// language tags YouTube embeds in media metadata.

/// Normalizes a BCP-47-like language tag to its primary subtag, lowercased.
///
/// The app stores bare codes such as `en` or `zh`, while YouTube tags audio
/// tracks with values such as `en-US`, `zh-Hans` or `zh-CN`. Comparing primary
/// subtags makes both forms match. Returns null for empty or unusable input.
String? normalizeLanguageTag(String? tag) {
  if (tag == null) return null;
  final primary = tag.trim().split(RegExp('[-_]')).first.toLowerCase();
  if (primary.isEmpty) return null;
  // Older app versions stored "cn" for simplified Chinese.
  if (primary == 'cn') return 'zh';
  return primary;
}

/// Locale name understood by the `timeago` package for [languageCode].
///
/// Only the locales registered at startup (see `main.dart`) are returned;
/// anything else falls back to English instead of throwing.
String timeagoLocaleFor(String? languageCode) {
  return normalizeLanguageTag(languageCode) == 'zh' ? 'zh' : 'en';
}

/// Value for an `Accept-Language` header that asks Google for text in the
/// user's language, falling back to English.
String acceptLanguageHeaderFor(String? languageCode) {
  return switch (normalizeLanguageTag(languageCode)) {
    null || 'en' => 'en-US,en;q=1.0',
    'zh' => 'zh-CN,zh;q=1.0,en;q=0.8',
    final language => '$language;q=1.0,en;q=0.8',
  };
}
