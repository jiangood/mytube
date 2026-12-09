import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import 'package:mytube/languages/languages.dart';
import 'package:mytube/providers/sleep_timer_provider.dart';
import 'package:mytube/ui/animations/animated_icon.dart';
import 'package:mytube/ui/text_styles.dart';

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
    Key? key
  }) : super(key: key);

  // Show the sleep timer selection sheet
  void _showSleepTimerSheet(BuildContext context, SleepTimerProvider timer) {
    final languages = Languages.of(context)!;
    // Audiobook-style presets: start at 20 minutes and go up from there.
    final options = <int>[20, 30, 45, 60, 90];
    showModalBottomSheet<void>(
      context: context,
      backgroundColor: Theme.of(context).cardColor,
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(20))),
      builder: (sheetContext) {
        return SafeArea(
          child: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Padding(
                  padding: const EdgeInsets.only(top: 16, bottom: 8),
                  child: Text(languages.labelSleepTimer, style: subtitleTextStyle(context, bold: true)),
                ),
                if (timer.isActive)
                ListTile(
                  leading: Icon(Icons.timer_off_outlined, color: Theme.of(context).iconTheme.color),
                  title: Text(languages.labelSleepTimerOff, style: smallTextStyle(context)),
                  subtitle: Text(
                    timer.stopAfterCurrent
                      ? languages.labelStopAfterCurrent
                      : '${timer.remainingMinutes} ${languages.labelMinutesLeft}',
                    style: tinyTextStyle(context, opacity: 0.6),
                  ),
                  onTap: () {
                    timer.cancel();
                    Navigator.pop(sheetContext);
                  },
                ),
                ListTile(
                  leading: Icon(Icons.hourglass_bottom, color: Theme.of(context).iconTheme.color),
                  title: Text(languages.labelStopAfterCurrent, style: smallTextStyle(context)),
                  trailing: timer.stopAfterCurrent
                    ? Icon(Icons.check, color: Theme.of(context).primaryColor)
                    : null,
                  onTap: () {
                    timer.startAfterCurrent(onExpire: onSleepTimerExpire);
                    Navigator.pop(sheetContext);
                  },
                ),
                const Divider(height: 1),
                ...options.map((minutes) => ListTile(
                  leading: Icon(Icons.timer_outlined, color: Theme.of(context).iconTheme.color),
                  title: Text('$minutes ${languages.labelMinuteShort}', style: smallTextStyle(context)),
                  onTap: () {
                    timer.start(Duration(minutes: minutes), onExpire: onSleepTimerExpire);
                    Navigator.pop(sheetContext);
                  },
                )),
                const SizedBox(height: 8),
              ],
            ),
          ),
        );
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    final languages = Languages.of(context)!;
    final sleepTimer = Provider.of<SleepTimerProvider>(context);
    return Container(
      margin: const EdgeInsets.all(12).copyWith(left: 0, top: 0, right: 4),
      child: Row(
        children: [
          const SizedBox(width: 6),
          Semantics(
            label: 'Minimize player',
            child: IconButton(
              onPressed: () {
                onMinimize();
              },
              icon: const Icon(Icons.expand_more_rounded, size: 18, color: Colors.white)
            ),
          ),
          const SizedBox(width: 4),
          Expanded(
            child: Text(
              MediaQuery.of(context).orientation == Orientation.landscape ? videoTitle : '',
              style: smallTextStyle(context, bold: true).copyWith(color: Colors.white, fontSize: 14),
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
              style: smallTextStyle(context, bold: true).copyWith(color: Colors.white, fontSize: 12),
            ),
          ),
          Semantics(
            label: languages.labelSleepTimer,
            child: IconButton(
              onPressed: () => _showSleepTimerSheet(context, sleepTimer),
              icon: Icon(
                sleepTimer.isActive ? Icons.nights_stay : Icons.nights_stay_outlined,
                size: 20,
                color: sleepTimer.isActive ? Theme.of(context).primaryColor : Colors.white,
              ),
            ),
          ),
          Semantics(
            label: 'Lock player interface',
            child: IconButton(
              onPressed: () {
                onLockInterface();
              },
              icon: AppAnimatedIcon(interfaceLocked ? Icons.lock : Icons.lock_open, size: 20)
            ),
          ),
        ],
      ),
    );
  }
}
