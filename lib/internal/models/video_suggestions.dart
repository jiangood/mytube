/// Holds the related streams of the currently playing video.
///
/// The player page no longer lists them (that space shows the comments), but
/// autoplay still needs the first related video to suggest what plays next.
class VideoSuggestionsController {
  List<dynamic>? relatedStreams;
}
