import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import 'package:mytube/languages/languages.dart';
import 'package:mytube/providers/ui_provider.dart';
import 'package:mytube/ui/animations/animated_icon.dart';
import 'package:mytube/ui/animations/animated_text.dart';
import 'package:mytube/ui/sheets/snack_bar.dart';
import 'package:mytube/ui/text_styles.dart';

class DownloadingSnackbar extends StatelessWidget {
  const DownloadingSnackbar({
    required this.name,
    super.key});
  final String name;
  @override
  Widget build(BuildContext context) {
    UiProvider uiProvider = Provider.of(context);
    return CustomSnackBar(
      leading: const AppAnimatedIcon(Icons.cloud_download_rounded),
      title: name,
      subtitle: Languages.of(context)!.labelDownloadStarting,
      trailing: GestureDetector(
        onTap: () {
          uiProvider.fwController.close().then((value) {
            uiProvider.selectedPageIndex = 1;
          });
        },
        child: Container(
          padding: const EdgeInsets.all(8),
          color: Colors.transparent,
          child: AnimatedText(
            Languages.of(context)!.labelShow,
            style: smallTextStyle(context),
            auto: true,
          ),
        ),
      ),
    );
  }
}