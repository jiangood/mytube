import 'package:flutter/material.dart';
import 'package:line_icons/line_icons.dart';
import 'package:provider/provider.dart';
import 'package:mytube/languages/languages.dart';
import 'package:mytube/providers/app_settings.dart';
import 'package:mytube/ui/tiles/setting_tile.dart';

class VideoPlayerSettings extends StatefulWidget {
  const VideoPlayerSettings({super.key});

  @override
  State<VideoPlayerSettings> createState() => _VideoPlayerSettingsState();
}

class _VideoPlayerSettingsState extends State<VideoPlayerSettings> {
  @override
  Widget build(BuildContext context) {
    AppSettings appSettings = Provider.of(context);
    return ListView(
      
      padding: const EdgeInsets.only(left: 12, right: 12, bottom: (kToolbarHeight * 1.6)+12),
      children: [
        // Change view mode on video player suggestions
        SettingTileDropdown(
          title: Languages.of(context)!.labelSuggestionsView,
          subtitle: Languages.of(context)!.labelSuggestionsViewDescription,
          leadingIcon: LineIcons.photoVideo,
          currentValue: AppSettings.videoSuggestionsViewMode,
          onChange: (value) {
            AppSettings.videoSuggestionsViewMode = value ?? 'collapsed';
            setState(() {});
          },
          items: [
            DropdownMenuItem(value: 'collapsed', child: Text(Languages.of(context)!.labelCollapsed)),
            DropdownMenuItem(value: 'expanded', child: Text(Languages.of(context)!.labelExpanded)),
          ]
        ),
        // Hide system app bar when video player is expanded
        const SizedBox(height: 12),
        SettingTileCheckbox(
          leadingIcon: Icons.fullscreen,
          title: Languages.of(context)!.labelHideSystemAppBar,
          subtitle: Languages.of(context)!.labelHideSystemAppBarDescription,
          onChange: (value) => setState(() => appSettings.hideSystemAppBarOnVideoPlayerExpanded = value),
          value: appSettings.hideSystemAppBarOnVideoPlayerExpanded,
        ),
        // Background listening
        const SizedBox(height: 12),
        SettingTileCheckbox(
          leadingIcon: LineIcons.headphones,
          title: Languages.of(context)!.labelBackgroundListening,
          subtitle: Languages.of(context)!.labelBackgroundListeningDescription,
          onChange: (value) => setState(() => AppSettings.enableBackgroundListening = value),
          value: AppSettings.enableBackgroundListening,
        ),
      ],
    );
  }
}