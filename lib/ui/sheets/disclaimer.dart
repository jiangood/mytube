import 'package:flutter/material.dart';
import 'package:mytube/languages/languages.dart';
import 'package:mytube/ui/animations/animated_text.dart';
import 'package:mytube/ui/components/common_sheet_widget.dart';
import 'package:mytube/ui/sheets/common_sheet.dart';
import 'package:mytube/ui/text_styles.dart';

class DisclaimerSheet extends StatelessWidget {
  const DisclaimerSheet({super.key});

  @override
  Widget build(BuildContext context) {
    return CommonSheet(
      useCustomScroll: false,
      builder: (context, scrollController) {
        return CommonSheetWidget(
          title: Languages.of(context)!.labelDisclaimer,
          body: Text(
            Languages.of(context)!.labelDisclaimerBody,
            textAlign: TextAlign.justify,
            style: subtitleTextStyle(context, opacity: 0.6).copyWith(fontSize: 14),
          ),
          actions: [
            Container(
              decoration: BoxDecoration(
                color: Theme.of(context).scaffoldBackgroundColor,
                borderRadius: BorderRadius.circular(15)
              ),
              child: TextButton(
                onPressed: () async {
                  Navigator.pop(context);
                },
                child: Padding(
                  padding: const EdgeInsets.only(left: 12, right: 12),
                  child: AnimatedText(Languages.of(context)!.labelContinue, style: subtitleTextStyle(context).copyWith(fontSize: 14)),
                )
              ),
            )
          ],
        );
      },
    );
  }
}