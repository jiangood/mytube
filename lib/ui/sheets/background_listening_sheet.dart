import 'package:flutter/material.dart';
import 'package:line_icons/line_icons.dart';
import 'package:provider/provider.dart';
import 'package:mytube/languages/languages.dart';
import 'package:mytube/providers/app_settings.dart';
import 'package:mytube/providers/sleep_timer_provider.dart';
import 'package:mytube/ui/animations/animated_icon.dart';
import 'package:mytube/ui/sheets/common_sheet.dart';
import 'package:mytube/ui/text_styles.dart';

/// Player sheet that groups the background listening switch together with the
/// sleep timer, so both audio focused options live in the same place.
class BackgroundListeningSheet extends StatefulWidget {
  const BackgroundListeningSheet({this.onSleepTimerExpire, super.key});
  final VoidCallback? onSleepTimerExpire;

  @override
  State<BackgroundListeningSheet> createState() =>
      _BackgroundListeningSheetState();
}

class _BackgroundListeningSheetState extends State<BackgroundListeningSheet> {
  static const List<int> _timerPresets = <int>[20, 30, 45, 60, 90];

  late bool _enabled = AppSettings.enableBackgroundListening;

  void _setEnabled(bool value) {
    AppSettings.enableBackgroundListening = value;
    setState(() => _enabled = value);
  }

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
            Padding(
              padding: const EdgeInsets.only(left: 8, bottom: 4),
              child: Text(
                languages.labelBackgroundListening,
                style: textStyle(context),
              ),
            ),
            ListTile(
              contentPadding: const EdgeInsets.symmetric(horizontal: 8),
              leading: const AppAnimatedIcon(LineIcons.headphones),
              title: Text(
                languages.labelBackgroundListening,
                style: smallTextStyle(context),
              ),
              subtitle: Text(
                languages.labelBackgroundListeningDescription,
                style: smallTextStyle(
                  context,
                  opacity: 0.6,
                ).copyWith(fontSize: 12),
              ),
              trailing: Switch.adaptive(
                value: _enabled,
                onChanged: _setEnabled,
              ),
            ),
            const SizedBox(height: 4),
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
