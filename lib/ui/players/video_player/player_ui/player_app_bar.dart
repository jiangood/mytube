import 'package:flutter/material.dart';
import 'package:line_icons/line_icons.dart';
import 'package:provider/provider.dart';
import 'package:mytube/languages/languages.dart';
import 'package:mytube/providers/app_settings.dart';
import 'package:mytube/providers/sleep_timer_provider.dart';
import 'package:mytube/ui/animations/animated_icon.dart';
import 'package:mytube/ui/sheets/background_listening_sheet.dart';
import 'package:mytube/ui/text_styles.dart';
import 'package:mytube/ui/ui_utils.dart';

class VideoPlayerAppBar extends StatelessWidget {
  final String videoTitle;
  final Function() onMinimize;
  final bool interfaceLocked;
  final Function() onLockInterface;
  final VoidCallback? onSleepTimerExpire;
  const VideoPlayerAppBar({
    required this.videoTitle,
    required this.onMinimize,
    required this.interfaceLocked,
    required this.onLockInterface,
    this.onSleepTimerExpire,
    Key? key,
  }) : super(key: key);

  // Background listening options, including the sleep timer
  void _showBackgroundListeningSheet(BuildContext context) {
    UiUtils.showModal(
      context: context,
      modal: BackgroundListeningSheet(onSleepTimerExpire: onSleepTimerExpire),
    );
  }

  @override
  Widget build(BuildContext context) {
    final languages = Languages.of(context)!;
    final sleepTimer = Provider.of<SleepTimerProvider>(context);
    final backgroundListening = AppSettings.enableBackgroundListening;
    return Container(
      margin: const EdgeInsets.all(12).copyWith(left: 0, top: 0, right: 4),
      child: Row(
        children: [
          const SizedBox(width: 6),
          Semantics(
            label: Languages.of(context)!.labelMinimizePlayer,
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
          if (sleepTimer.isActive)
            Padding(
              padding: const EdgeInsets.only(right: 2),
              child: Text(
                sleepTimer.stopAfterCurrent
                    ? languages.labelStopAfterCurrent
                    : '${sleepTimer.remainingMinutes} ${languages.labelMinuteShort}',
                style: smallTextStyle(
                  context,
                  bold: true,
                ).copyWith(color: Colors.white, fontSize: 12),
              ),
            ),
          Semantics(
            label: languages.labelBackgroundListening,
            child: IconButton(
              onPressed: () => _showBackgroundListeningSheet(context),
              icon: Icon(
                LineIcons.headphones,
                size: 20,
                color: backgroundListening || sleepTimer.isActive
                    ? Theme.of(context).primaryColor
                    : Colors.white,
              ),
            ),
          ),
          Semantics(
            label: Languages.of(context)!.labelLockPlayerInterface,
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
