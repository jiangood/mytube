import 'package:flutter/material.dart';
import 'package:newpipeextractor_dart/models/infoItems/channel.dart';
import 'package:provider/provider.dart';
import 'package:mytube/languages/languages.dart';
import 'package:mytube/providers/content_provider.dart';
import 'package:mytube/ui/info_item_renderer.dart';
import 'package:mytube/ui/text_styles.dart';
import 'package:mytube/ui/tiles/channel_tile.dart';

class SubscriptionsPage extends StatefulWidget {
  const SubscriptionsPage({super.key});

  @override
  State<SubscriptionsPage> createState() => _SubscriptionsPageState();
}

class _SubscriptionsPageState extends State<SubscriptionsPage> {

  // Content Provider
  ContentProvider get contentProvider => Provider.of(context);

  // Has Subscriptions
  bool get hasSubscriptions => contentProvider.channelSubscriptions.isNotEmpty;

  @override
  Widget build(BuildContext context) {
    return AnimatedSwitcher(
      duration: const Duration(milliseconds: 300),
      child: hasSubscriptions
        ? _body()
        : _emptyPage(context),
    );
  }

  Widget _body() {
    return SingleChildScrollView(
      child: Column(
        mainAxisAlignment: MainAxisAlignment.start,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          // Channels
          SizedBox(
            height: 80,
            child: ListView.builder(
              clipBehavior: Clip.none,
              padding: const EdgeInsets.only(left: 12),
              scrollDirection: Axis.horizontal,
              itemCount: contentProvider.channelSubscriptions.length,
              itemBuilder: (context, index) {
                final channel = contentProvider.channelSubscriptions[index];
                return ChannelTile(
                  channel: ChannelInfoItem(channel.url, channel.name, '', [], null, -1),
                  size: ChannelTileSize.small,
                  forceHighQuality: true,
                );
              },
            ),
          ),
          // Videos
          ListView.builder(
            shrinkWrap: true,
            padding: const EdgeInsets.only(top: 16, bottom: 24),
            physics: const NeverScrollableScrollPhysics(),
            itemCount: contentProvider.channelsFeedList.length,
            itemBuilder: (context, index) {
              final item = contentProvider.channelsFeedList[index];
              return Padding(
                padding: const EdgeInsets.only(bottom: 16),
                child: InfoItemRenderer(
                  infoItem: item,
                  expandItem: true,
                ),
              );
            } 
          ),
        ],
      ),
    );
  }

  Widget _emptyPage(context) {
    return Center(child: Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        Container(
          height: 86, width: 86,
          decoration: BoxDecoration(
            color: Theme.of(context).cardColor,
            border: Border.all(width: 1.5, color: Theme.of(context).dividerColor.withOpacity(0.08)),
            borderRadius: BorderRadius.circular(100)
          ),
          child: const Icon(Icons.person_add_alt_1, size: 44),
        ),
        const SizedBox(height: 8),
        Text(Languages.of(context)!.labelNoSubscriptions, style: textStyle(context)),
        Padding(
          padding: const EdgeInsets.only(left: 32, right: 32),
          child: Text(Languages.of(context)!.labelNoSubscriptionsDescription, style: subtitleTextStyle(context, opacity: 0.6), textAlign: TextAlign.center,),
        ),
      ],
    ));
  }
}