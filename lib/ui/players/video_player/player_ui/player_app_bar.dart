import 'package:flutter/material.dart';
import 'package:line_icons/line_icons.dart';
import 'package:mytube/languages/languages.dart';
import 'package:mytube/ui/animations/animated_icon.dart';
import 'package:mytube/ui/text_styles.dart';

class VideoPlayerAppBar extends StatelessWidget {
  final String videoTitle;
  final Function() onMinimize;
  final bool interfaceLocked;
  final Function() onLockInterface;
  final VoidCallback? onListen;
  final VoidCallback? onPictureInPicture;
  const VideoPlayerAppBar({
    required this.videoTitle,
    required this.onMinimize,
    required this.interfaceLocked,
    required this.onLockInterface,
    this.onListen,
    this.onPictureInPicture,
    Key? key,
  }) : super(key: key);

  @override
  Widget build(BuildContext context) {
    final languages = Languages.of(context)!;
    return Container(
      margin: const EdgeInsets.all(12).copyWith(left: 0, top: 0, right: 4),
      child: Row(
        children: [
          const SizedBox(width: 6),
          Semantics(
            label: languages.labelMinimizePlayer,
            child: IconButton(
              onPressed: () {
                onMinimize();
              },
              icon: const Icon(
                Icons.expand_more_rounded,
                size: 18,
                color: Colors.white,
              ),
            ),
          ),
          const SizedBox(width: 4),
          Expanded(
            child: Text(
              MediaQuery.of(context).orientation == Orientation.landscape
                  ? videoTitle
                  : '',
              style: smallTextStyle(
                context,
                bold: true,
              ).copyWith(color: Colors.white, fontSize: 14),
              maxLines: 1,
              overflow: TextOverflow.fade,
              softWrap: false,
            ),
          ),
          const SizedBox(width: 4),
          // Enter the audio-only listening mode
          Semantics(
            label: languages.labelListenToVideo,
            child: IconButton(
              tooltip: languages.labelListenToVideoDescription,
              onPressed: onListen,
              icon: Icon(
                LineIcons.headphones,
                size: 20,
                color: Theme.of(context).primaryColor,
              ),
            ),
          ),
          // Open the floating picture-in-picture window
          if (onPictureInPicture != null)
            Semantics(
              label: languages.labelEnterPictureInPicture,
              child: IconButton(
                onPressed: onPictureInPicture,
                icon: const Icon(
                  Icons.picture_in_picture_alt_rounded,
                  size: 20,
                  color: Colors.white,
                ),
              ),
            ),
          Semantics(
            label: languages.labelLockPlayerInterface,
            child: IconButton(
              onPressed: () {
                onLockInterface();
              },
              icon: AppAnimatedIcon(
                interfaceLocked ? Icons.lock : Icons.lock_open,
                size: 20,
              ),
            ),
          ),
        ],
      ),
    );
  }
}
