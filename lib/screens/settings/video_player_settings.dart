import 'package:flutter/material.dart';
import 'package:line_icons/line_icons.dart';
import 'package:provider/provider.dart';
import 'package:mytube/internal/global.dart';
import 'package:mytube/languages/languages.dart';
import 'package:mytube/providers/app_settings.dart';
import 'package:mytube/services/picture_in_picture.dart';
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
        // Audio track language: the app language by default, but users can
        // force the original audio or a specific language.
        SettingTileDropdown(
          title: Languages.of(context)!.labelAudioLanguage,
          subtitle: Languages.of(context)!.labelAudioLanguageDescription,
          leadingIcon: LineIcons.volumeUp,
          currentValue: preferredAudioLanguageSetting,
          onChange: (value) {
            if (value == null) return;
            preferredAudioLanguageSetting = value;
            setState(() {});
          },
          items: [
            DropdownMenuItem(
              value: 'auto',
              child: Text(Languages.of(context)!.labelAudioLanguageAuto),
            ),
            DropdownMenuItem(
              value: 'original',
              child: Text(Languages.of(context)!.labelAudioLanguageOriginal),
            ),
            DropdownMenuItem(
              value: 'zh',
              child: Text(Languages.of(context)!.languageName('zh')),
            ),
            DropdownMenuItem(
              value: 'en',
              child: Text(Languages.of(context)!.languageName('en')),
            ),
          ],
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
        // Picture-in-picture: keep the video playing in a floating window when
        // the app is minimized, like mainstream video apps.
        if (PictureInPictureService.instance.isSupported) ...[
          const SizedBox(height: 12),
          SettingTileCheckbox(
            leadingIcon: Icons.picture_in_picture_alt_rounded,
            title: Languages.of(context)!.labelPictureInPicture,
            subtitle: Languages.of(context)!.labelPictureInPictureDescription,
            onChange: (value) {
              setState(() => AppSettings.enableAutoPictureInPictureMode = value);
              PictureInPictureService.instance.updateAutoEnter(value);
            },
            value: AppSettings.enableAutoPictureInPictureMode,
          ),
        ],
      ],
    );
  }
}