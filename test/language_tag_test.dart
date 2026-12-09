import 'package:flutter_test/flutter_test.dart';
import 'package:mytube/internal/language_tag.dart';

void main() {
  group('normalizeLanguageTag', () {
    test('keeps only the primary subtag', () {
      expect(normalizeLanguageTag('zh-CN'), 'zh');
      expect(normalizeLanguageTag('zh_Hans'), 'zh');
      expect(normalizeLanguageTag(' EN-us '), 'en');
      expect(normalizeLanguageTag('zh'), 'zh');
    });

    test('maps the legacy "cn" code to Chinese', () {
      expect(normalizeLanguageTag('cn'), 'zh');
    });

    test('returns null for empty input', () {
      expect(normalizeLanguageTag(null), isNull);
      expect(normalizeLanguageTag(''), isNull);
      expect(normalizeLanguageTag('  '), isNull);
    });
  });

  group('acceptLanguageHeaderFor', () {
    test('asks for text in the user language', () {
      expect(acceptLanguageHeaderFor('zh'), startsWith('zh-CN'));
      expect(acceptLanguageHeaderFor('zh-CN'), startsWith('zh-CN'));
      expect(acceptLanguageHeaderFor('en'), startsWith('en-US'));
      expect(acceptLanguageHeaderFor('fr'), startsWith('fr'));
      expect(acceptLanguageHeaderFor(null), 'en-US,en;q=1.0');
    });
  });

  group('timeagoLocaleFor', () {
    test('only returns registered timeago locales', () {
      expect(timeagoLocaleFor('zh'), 'zh');
      expect(timeagoLocaleFor('zh-CN'), 'zh');
      expect(timeagoLocaleFor('en'), 'en');
      expect(timeagoLocaleFor('fr'), 'en');
      expect(timeagoLocaleFor(null), 'en');
    });
  });
}
