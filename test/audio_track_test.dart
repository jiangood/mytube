import 'package:flutter_test/flutter_test.dart';
import 'package:newpipeextractor_dart/newpipeextractor_dart.dart';
import 'package:mytube/internal/models/audio_track.dart';

// xtags values from YouTube's player response, taken from NewPipeExtractor's
// own tests.
const _originalXtags = 'ChEKBWFjb250EghvcmlnaW5hbAoNCgRsYW5nEgVlbi1VUw';
const _dubbedXtags = 'ChQKBWFjb250EgtkdWJiZWQtYXV0bwoKCgRsYW5nEgJhcg';
const _descriptiveXtags = 'ChQKBWFjb250EgtkZXNjcmlwdGl2ZQ';

String _url(String? xtags) {
  final base =
      'https://rr1.googlevideo.com/videoplayback?expire=1&itag=251&mime=audio%2Fwebm';
  return xtags == null ? base : '$base&xtags=$xtags';
}

AudioOnlyStream _audio(String? xtags, {int bitrate = 128}) =>
    AudioOnlyStream(null, _url(xtags), bitrate, 'webm', 'webm', 'audio/webm');

YoutubeVideo _video(List<AudioOnlyStream> streams) =>
    YoutubeVideo(videoInfo: VideoInfo(), audioOnlyStreams: streams);

void main() {
  group('audioTrackTypeFromUrl', () {
    test('detects original, dubbed and descriptive tracks', () {
      expect(
        audioTrackTypeFromUrl(_url(_originalXtags)),
        AudioTrackType.original,
      );
      expect(audioTrackTypeFromUrl(_url(_dubbedXtags)), AudioTrackType.dubbed);
      expect(
        audioTrackTypeFromUrl(_url(_descriptiveXtags)),
        AudioTrackType.descriptive,
      );
    });

    test('returns null without xtags or with malformed xtags', () {
      expect(audioTrackTypeFromUrl(_url(null)), isNull);
      expect(audioTrackTypeFromUrl(_url('not-base64-%%%')), isNull);
      expect(audioTrackTypeFromUrl(null), isNull);
      expect(audioTrackTypeFromUrl('not a url'), isNull);
    });
  });

  group('YoutubeVideo original audio', () {
    test('prefers the original track over a higher bitrate dub', () {
      final video = _video([
        _audio(_dubbedXtags, bitrate: 256),
        _audio(_originalXtags, bitrate: 128),
      ]);

      expect(video.originalAudioStreams, hasLength(1));
      expect(video.originalAudioWithHighestQuality?.url, _url(_originalXtags));
    });

    test('pairs video containers with matching original audio formats', () {
      final video = _video([
        AudioOnlyStream(
          null,
          _url(_originalXtags),
          128,
          'webm',
          'webm',
          'audio/webm',
        ),
        AudioOnlyStream(
          null,
          '${_url(_originalXtags)}&m4a=1',
          128,
          'm4a',
          'mp4',
          'audio/mp4',
        ),
      ]);
      final mp4Video = VideoOnlyStream(
        null,
        'https://example.com/video.mp4',
        '1080p',
        'mp4',
        'mp4',
        'video/mp4',
      );

      expect(
        video.originalAudioWithBestMatchForVideoStream(mp4Video)?.formatName,
        'm4a',
      );
    });

    test('treats untagged streams as original', () {
      final video = _video([
        _audio(null, bitrate: 128),
        _audio(null, bitrate: 256),
      ]);

      expect(video.originalAudioWithHighestQuality?.averageBitrate, 256);
    });

    test('never falls back to a dub when the original is missing', () {
      final video = _video([
        _audio(_dubbedXtags, bitrate: 128),
        _audio(_descriptiveXtags, bitrate: 256),
      ]);

      expect(video.originalAudioWithHighestQuality?.url, _url(_dubbedXtags));
    });
  });
}
