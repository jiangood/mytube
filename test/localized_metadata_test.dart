import 'package:flutter_test/flutter_test.dart';
import 'package:mytube/services/localized_metadata.dart';

const _page = '''
<!DOCTYPE html><html><head><title>YouTube</title></head><body>
<script nonce="abc">var ytInitialData = {"contents":{"twoColumnWatchNextResults":
{"results":{"results":{"contents":[
{"videoPrimaryInfoRenderer":{"title":{"runs":[{"text":"\u4e2d\u6587\u6807\u9898"},
{"text":" - YouTube"}]}}},
{"videoSecondaryInfoRenderer":{"attributedDescription":{"content":"\u4e2d\u6587\u4ecb\u7ecd\\n\u7b2c\u4e8c\u884c {not json}"}}}
]}}}}};</script>
</body></html>
''';

void main() {
  group('LocalizedMetadata.parse', () {
    test('reads the localized title and description', () {
      final metadata = LocalizedMetadata.parse(_page);

      expect(metadata, isNotNull);
      expect(metadata!.$1, '中文标题 - YouTube');
      expect(metadata.$2, '中文介绍\n第二行 {not json}');
    });

    test('supports the window assignment form and description runs', () {
      const page = '<script>window["ytInitialData"] = {"contents":'
          '{"twoColumnWatchNextResults":{"results":{"results":{"contents":['
          '{"videoSecondaryInfoRenderer":{"description":{"runs":['
          '{"text":"第一段"},{"text":"第二段"}]}}}]}}}};</script>';

      expect(LocalizedMetadata.parse(page)?.$2, '第一段第二段');
    });

    test('returns null without initial data', () {
      expect(LocalizedMetadata.parse('<html>consent</html>'), isNull);
      expect(LocalizedMetadata.parse(''), isNull);
      expect(
        LocalizedMetadata.parse('var ytInitialData = {"contents": '),
        isNull,
      );
    });

    test('returns null when the page has no watch contents', () {
      expect(
        LocalizedMetadata.parse('var ytInitialData = {"contents":{}};'),
        isNull,
      );
    });
  });
}
