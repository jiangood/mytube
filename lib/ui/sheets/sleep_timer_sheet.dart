import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import 'package:mytube/languages/languages.dart';
import 'package:mytube/providers/sleep_timer_provider.dart';
import 'package:mytube/ui/sheets/common_sheet.dart';
import 'package:mytube/ui/text_styles.dart';

/// Sleep timer options for the audio-only listening mode.
class SleepTimerSheet extends StatefulWidget {
  const SleepTimerSheet({this.onSleepTimerExpire, super.key});
  final VoidCallback? onSleepTimerExpire;

  @override
  State<SleepTimerSheet> createState() => _SleepTimerSheetState();
}

class _SleepTimerSheetState extends State<SleepTimerSheet> {
  static const List<int> _timerPresets = <int>[20, 30, 45, 60, 90];

  @override
  Widget build(BuildContext context) {
    final languages = Languages.of(context)!;
    final timer = Provider.of<SleepTimerProvider>(context);
    return CommonSheet(
      useCustomScroll: true,
      useInitChildSize: true,
      builder: (context, scrollController) {
        return ListView(
          controller: scrollController,
          padding: const EdgeInsets.only(left: 12, right: 12, bottom: 16),
          children: [
            _sectionTitle(context, languages.labelSleepTimer),
            if (timer.isActive)
              ListTile(
                contentPadding: const EdgeInsets.symmetric(horizontal: 8),
                leading: Icon(
                  Icons.timer_off_outlined,
                  color: Theme.of(context).iconTheme.color,
                ),
                title: Text(
                  languages.labelSleepTimerOff,
                  style: smallTextStyle(context),
                ),
                subtitle: Text(
                  timer.stopAfterCurrent
                      ? languages.labelStopAfterCurrent
                      : '${timer.remainingMinutes} ${languages.labelMinutesLeft}',
                  style: tinyTextStyle(context, opacity: 0.6),
                ),
                onTap: () {
                  timer.cancel();
                  Navigator.pop(context);
                },
              ),
            ListTile(
              contentPadding: const EdgeInsets.symmetric(horizontal: 8),
              leading: Icon(
                Icons.hourglass_bottom,
                color: Theme.of(context).iconTheme.color,
              ),
              title: Text(
                languages.labelStopAfterCurrent,
                style: smallTextStyle(context),
              ),
              subtitle: Text(
                languages.labelSleepTimerDescription,
                style: tinyTextStyle(context, opacity: 0.6),
              ),
              trailing: timer.stopAfterCurrent
                  ? Icon(Icons.check, color: Theme.of(context).primaryColor)
                  : null,
              onTap: () {
                timer.startAfterCurrent(onExpire: widget.onSleepTimerExpire);
                Navigator.pop(context);
              },
            ),
            ..._timerPresets.map(
              (minutes) => ListTile(
                contentPadding: const EdgeInsets.symmetric(horizontal: 8),
                leading: Icon(
                  Icons.timer_outlined,
                  color: Theme.of(context).iconTheme.color,
                ),
                title: Text(
                  '$minutes ${languages.labelMinuteShort}',
                  style: smallTextStyle(context),
                ),
                onTap: () {
                  timer.start(
                    Duration(minutes: minutes),
                    onExpire: widget.onSleepTimerExpire,
                  );
                  Navigator.pop(context);
                },
              ),
            ),
          ],
        );
      },
    );
  }

  Widget _sectionTitle(BuildContext context, String title) {
    return Flex(
      mainAxisAlignment: MainAxisAlignment.center,
      direction: Axis.horizontal,
      children: [
        Flexible(
          flex: 3,
          child: Divider(endIndent: 12, color: Theme.of(context).dividerColor),
        ),
        Flexible(
          flex: 4,
          child: Text(
            title,
            style: tinyTextStyle(context, opacity: 0.2).copyWith(
              letterSpacing: 1,
              fontWeight: FontWeight.bold,
              fontSize: 10,
            ),
          ),
        ),
        Flexible(
          flex: 3,
          child: Divider(indent: 12, color: Theme.of(context).dividerColor),
        ),
      ],
    );
  }
}
