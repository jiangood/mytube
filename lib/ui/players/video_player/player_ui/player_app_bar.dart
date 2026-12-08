import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import 'package:songtube/providers/sleep_timer_provider.dart';
import 'package:songtube/ui/animations/animated_icon.dart';
import 'package:songtube/ui/text_styles.dart';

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
    final options = <int>[5, 10, 15, 30, 45, 60, 90];
    showModalBottomSheet<void>(
      context: context,
      backgroundColor: Theme.of(context).cardColor,
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(20))),
      builder: (sheetContext) {
        return SafeArea(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Padding(
                padding: const EdgeInsets.only(top: 16, bottom: 8),
                child: Text('Sleep timer', style: subtitleTextStyle(context, bold: true)),
              ),
              if (timer.isActive)
              ListTile(
                leading: Icon(Icons.timer_off_outlined, color: Theme.of(context).iconTheme.color),
                title: Text('Turn off timer', style: smallTextStyle(context)),
                subtitle: Text('${timer.remaining.inMinutes + 1} min left', style: tinyTextStyle(context, opacity: 0.6)),
                onTap: () {
                  timer.cancel();
                  Navigator.pop(sheetContext);
                },
              ),
              ...options.map((minutes) => ListTile(
                leading: Icon(Icons.bedtime_outlined, color: Theme.of(context).iconTheme.color),
                title: Text('$minutes minutes', style: smallTextStyle(context)),
                onTap: () {
                  timer.start(Duration(minutes: minutes), onExpire: onSleepTimerExpire);
                  Navigator.pop(sheetContext);
                },
              )),
              const SizedBox(height: 8),
            ],
          ),
        );
      },
    );
  }

  @override
  Widget build(BuildContext context) {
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
              '${sleepTimer.remaining.inMinutes + 1}m',
              style: smallTextStyle(context, bold: true).copyWith(color: Colors.white, fontSize: 12),
            ),
          ),
          Semantics(
            label: 'Sleep timer',
            child: IconButton(
              onPressed: () => _showSleepTimerSheet(context, sleepTimer),
              icon: Icon(
                sleepTimer.isActive ? Icons.bedtime : Icons.bedtime_outlined,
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
