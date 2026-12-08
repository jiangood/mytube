// Dart
import 'dart:async';
import 'dart:io';

// Packages
import 'package:ffmpeg_kit_flutter_new_audio/ffmpeg_kit.dart';
import 'package:ffmpeg_kit_flutter_new_audio/ffmpeg_session.dart';
import 'package:ffmpeg_kit_flutter_new_audio/ffprobe_kit.dart';
import 'package:path_provider/path_provider.dart';
import 'package:songtube/internal/media_utils.dart';

/// FFmpeg helper used by the download pipeline.
///
/// The app is video-only now, so this class only merges a video stream with an
/// audio stream. Audio conversion / filtering helpers were removed together
/// with the music download features.
class FFmpegConverter {

  /// Gets the file Extension of any Media [File]
  static Future<String?> getMediaFormat(String mediaFile) async {
    assert(mediaFile != "");
    String? codec;
    final streamsInfoArray = (await FFprobeKit.getMediaInformation(mediaFile))
      .getMediaInformation()
      ?.getAllProperties();
    if (streamsInfoArray == null) return null;
    codec = "${streamsInfoArray['streams'][0]['codec_name']}";
    final info = "${streamsInfoArray['format']['format_name']}";
    if (codec == "aac") return "m4a";
    if (codec == "wav") return "wav";
    if (codec == "opus") return "ogg";
    if (codec == "mp3") return "mp3";
    if (info == "matroska,webm") return "webm";
    if (info == "mov,mp4,m4a,3gp,3g2,mj2") return "mp4";
    return info;
  }

  /// Append any audio stream to any video stream, this function automatically
  /// converts the audio to the compatible format of the video (only if needed).
  static Future<File> writeAudioToVideo({
    required String videoPath,
    required String audioPath,
  }) async {
    assert(videoPath != "");
    assert(audioPath != "");
    List<String> argsList = <String>[];
    String outDir = "${(await getExternalStorageDirectory())!.path}/";
    File output = File(outDir + MediaUtils.getRandomString(10));
    String videoFormat = (await getMediaFormat(videoPath))!;
    String? audioFormat = await getMediaFormat(audioPath);
    if ((videoFormat == "webm" && audioFormat == "ogg") ||
        (videoFormat == "mp4" && audioFormat == "m4a")) {
      argsList = [
        "-y", "-i", videoPath, "-i", audioPath,
        "-c", "copy", "-map", "0:v:0", "-map", "1:a:0",
        "${output.path}.$videoFormat"
      ];
      output = File("${output.path}.$videoFormat");
    } else if (videoFormat == "mp4") {
      argsList = [
        "-y", "-i", videoPath, "-i", audioPath,
        "-c", "copy", "-map", "0:v:0", "-map", "1:a:0",
        "-c:a", "aac", "${output.path}.mp4"
      ];
      output = File("${output.path}.mp4");
    } else if (videoFormat == "webm") {
      argsList = [
        "-y", "-i", videoPath, "-i", audioPath,
        "-c", "copy", "-map", "0:v:0", "-map", "1:a:0",
        "-c:a", "libopus", "${output.path}.webm"
      ];
      output = File("${output.path}.webm");
    }
    FFmpegSession result = await FFmpegKit.executeWithArguments(argsList);
    print(result);
    if ((await result.getOutput()) == '1') {
      throw Exception(
        "An issue ocurred trying to append audio to video\n"
        "videoFile: $videoPath\n"
        "audioFile: $audioPath\n"
        "format: $videoFormat\n"
        "argument list: $argsList\n"
        "output path: $output"
      );
    }
    // Delete old files
    try {
      await File(videoPath).delete();
      await File(audioPath).delete();
    } catch (_) {}
    return output;
  }

}
