import 'package:eva_icons_flutter/eva_icons_flutter.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import 'package:mytube/languages/languages.dart';
import 'package:mytube/providers/media_provider.dart';
import 'package:mytube/providers/ui_provider.dart';
import 'package:mytube/ui/text_styles.dart';

/// Top-left menu button used by the main screens to switch between the app's
/// sections, replacing the previous bottom navigation bar.
class MainMenuButton extends StatelessWidget {
  const MainMenuButton({Key? key, this.iconColor}) : super(key: key);

  final Color? iconColor;

  @override
  Widget build(BuildContext context) {
    final UiProvider uiProvider = Provider.of<UiProvider>(context);
    final accentColor = Provider.of<MediaProvider>(context).currentColors.vibrant
      ?? Theme.of(context).colorScheme.primary;
    final destinations = [
      _MainMenuDestination(
        label: Languages.of(context)!.labelHome,
        icon: EvaIcons.homeOutline,
      ),
      _MainMenuDestination(
        label: Languages.of(context)!.labelDownloads,
        icon: EvaIcons.downloadOutline,
      ),
      _MainMenuDestination(
        label: Languages.of(context)!.labelLibrary,
        icon: EvaIcons.bookOpenOutline,
      ),
    ];
    return PopupMenuButton<int>(
      icon: Icon(
        Icons.menu_rounded,
        size: 24,
        color: iconColor ?? Theme.of(context).iconTheme.color,
      ),
      offset: const Offset(0, 8),
      color: Theme.of(context).cardColor,
      elevation: 8,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
      initialValue: uiProvider.selectedPageIndex,
      onSelected: (index) => uiProvider.selectedPageIndex = index,
      itemBuilder: (context) {
        return List.generate(destinations.length, (index) {
          final destination = destinations[index];
          final selected = index == uiProvider.selectedPageIndex;
          final color = selected
            ? accentColor
            : Theme.of(context).textTheme.bodyMedium!.color!;
          return PopupMenuItem<int>(
            value: index,
            child: Row(
              children: [
                Icon(destination.icon, size: 20, color: color),
                const SizedBox(width: 12),
                Expanded(
                  child: Text(
                    destination.label,
                    style: subtitleTextStyle(context, bold: selected).copyWith(color: color),
                  ),
                ),
                if (selected)
                Icon(Icons.check_rounded, size: 18, color: color),
              ],
            ),
          );
        });
      },
    );
  }

}

class _MainMenuDestination {
  const _MainMenuDestination({
    required this.label,
    required this.icon,
  });

  final String label;
  final IconData icon;
}
