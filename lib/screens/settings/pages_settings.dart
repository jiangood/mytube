import 'package:flutter/material.dart';
import 'package:line_icons/line_icons.dart';
import 'package:mytube/languages/languages.dart';
import 'package:mytube/ui/tiles/setting_tile.dart';

import '../../providers/app_settings.dart';

class PagesSettings extends StatefulWidget {
  const PagesSettings({super.key});

  @override
  State<PagesSettings> createState() => _PagesSettingsState();
}

class _PagesSettingsState extends State<PagesSettings> {
  @override
  Widget build(BuildContext context) {
    return ListView(
      
      padding: const EdgeInsets.only(left: 12, right: 12, bottom: (kToolbarHeight * 1.6)+12),
      children: [
        // Default landing page
        SettingTileDropdown(
          title: Languages.of(context)!.labelHomeScreen,
          subtitle: Languages.of(context)!.labelHomeScreenDescription,
          leadingIcon: LineIcons.home,
          currentValue: landingPageName(AppSettings.defaultLandingPage),
          onChange: (name) {
            if (name == null) {
              return;
            }
            AppSettings.defaultLandingPage = landingPageNameToIndex(name);
            setState(() {});
          },
          items: List.generate(3, (index) {
            return DropdownMenuItem(
              value: landingPageName(index),
              child: Text(landingPageLabel(context, index)),
            );
          })
        ),
      ],
    );
  }

  // Localized name of the landing page shown in the dropdown. The stable
  // English key is kept for [landingPageName] so stored settings keep working.
  String landingPageLabel(BuildContext context, int index) {
    final languages = Languages.of(context)!;
    switch (index) {
      case 1:
        return languages.labelDownloads;
      case 2:
        return languages.labelLibrary;
      default:
        return languages.labelHome;
    }
  }

  // Get landing page name from index
  String landingPageName(int index) {
    switch (index) {
      case 0:
        return 'Home';
      case 1:
        return 'Downloads';
      case 2:
        return 'Library';
      default:
        return 'Home';
    }
  }

  // Transform landing page name to index
  int landingPageNameToIndex(String name) {
    switch (name) {
      case 'Home':
        return 0;
      case 'Downloads':
        return 1;
      case 'Library':
        return 2;
      default:
        return 0;
    }
  }

}
