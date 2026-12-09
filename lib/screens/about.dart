import 'package:flutter/material.dart';
import 'package:iconsax/iconsax.dart';
import 'package:songtube/internal/global.dart';
import 'package:songtube/languages/languages.dart';
import 'package:songtube/ui/text_styles.dart';

class AboutPage extends StatelessWidget {
  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: Column(
        children: [
          SizedBox(height: MediaQuery.of(context).padding.top),
          SizedBox(
            height: kToolbarHeight,
            child: Row(
              children: [
                const SizedBox(width: 4),
                IconButton(
                  icon: Icon(Iconsax.arrow_left, color: Theme.of(context).iconTheme.color),
                  onPressed: () {
                    Navigator.pop(context);
                  },
                ),
                const SizedBox(width: 4),
                Expanded(
                  child: Text(
                    Languages.of(context)!.labelAbout,
                    style: textStyle(context)
                  ),
                ),
                IconButton(
                  icon: Icon(Icons.article_outlined,
                    color: Colors.green),
                  onPressed: () {
                    showLicensePage(
                      applicationName: packageInfo.appName,
                      applicationIcon: Image.asset('assets/images/ic_launcher.png', height: 50, width: 50),
                      applicationVersion: packageInfo.version,
                      context: context
                    );
                  },
                )
              ],
            ),
          ),
          Expanded(
            child: ListView(
              padding: const EdgeInsets.only(bottom: 32),
              children: [
                const SizedBox(height: 12),
                Row(
                  mainAxisAlignment: MainAxisAlignment.center,
                  crossAxisAlignment: CrossAxisAlignment.center,
                  children: [
                    Image.asset(
                      'assets/images/logo.png',
                      width: MediaQuery.of(context).size.width*0.24,
                    ),
                    const SizedBox(width: 32),
                    Text(
                      "SongTube",
                      style: bigTextStyle(context)
                    ),
                  ],
                ),
                const SizedBox(height: 32),
                Padding(
                  padding: const EdgeInsets.only(left: 32, right: 32),
                  child: Text(
                    Languages.of(context)!.labelAboutDescription,
                    style: subtitleTextStyle(context)
                  ),
                ),
                const SizedBox(height: 24),
                Padding(
                  padding: const EdgeInsets.only(left: 32, right: 32),
                  child: Text(
                    "${Languages.of(context)!.labelVersion} ${packageInfo.version}",
                    style: subtitleTextStyle(context, opacity: 0.6)
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
