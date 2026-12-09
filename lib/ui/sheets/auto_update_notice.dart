import 'package:flutter/material.dart';
import 'package:line_icons/line_icons.dart';
import 'package:mytube/internal/global.dart';
import 'package:mytube/languages/languages.dart';
import 'package:mytube/providers/app_settings.dart';
import 'package:mytube/ui/components/common_sheet_widget.dart';
import 'package:mytube/ui/sheets/common_sheet.dart';
import 'package:mytube/ui/text_styles.dart';
import 'package:mytube/ui/tiles/setting_tile.dart';

class AutoUpdateNoticeSheet extends StatefulWidget {
  const AutoUpdateNoticeSheet({super.key});

  @override
  State<AutoUpdateNoticeSheet> createState() => _AutoUpdateNoticeSheetState();
}

class _AutoUpdateNoticeSheetState extends State<AutoUpdateNoticeSheet> {
  @override
  Widget build(BuildContext context) {
    return CommonSheet(
      useCustomScroll: false,
      builder: (context, _) {
        return CommonSheetWidget(
          title: Languages.of(context)!.labelInAppUpdates,
          body: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              RichText(
                text: TextSpan(
                  style: subtitleTextStyle(context, opacity: 0.6),
                  children: [
                    TextSpan(
                      text: Languages.of(context)!.labelInAppUpdatesBodyBefore,
                    ),
                    TextSpan(
                      text: 'https://github.com/jiangood/mytube',
                      style: subtitleTextStyle(context).copyWith(
                        color: Theme.of(context).primaryColor.withOpacity(0.8)
                      ),
                    ),
                    TextSpan(
                      text: Languages.of(context)!.labelInAppUpdatesBodyAfter,
                    ),
                  ]
                ),
              ),
              AnimatedContainer(
                duration: kAnimationDuration,
                margin: const EdgeInsets.only(top: 16),
                padding: const EdgeInsets.only(top: 8, bottom: 8),
                decoration: BoxDecoration(
                  color: Theme.of(context).primaryColor.withOpacity(AppSettings.enableInAppUpdates ? 0.1 : 0),
                  borderRadius: BorderRadius.circular(15)
                ),
                child: SettingTileCheckbox(
                  value: AppSettings.enableInAppUpdates,
                  title: Languages.of(context)!.labelInAppUpdates,
                  subtitle: Languages.of(context)!.labelInAppUpdatesDescription,
                  leadingIcon: LineIcons.checkCircle,
                  onChange: (value) {
                    setState(() {
                      AppSettings.enableInAppUpdates = value;
                    });
                  },
                ),
              ),
            ],
          ),
        );
      }
    );
  }
}