import 'package:flutter/material.dart';
import 'package:ionicons/ionicons.dart';
import 'package:provider/provider.dart';
import 'package:songtube/internal/models/video_download.dart';
import 'package:songtube/languages/languages.dart';
import 'package:songtube/providers/download_provider.dart';
import 'package:songtube/ui/text_styles.dart';
import 'package:songtube/ui/tiles/completed_download_tile.dart';

class DownloadsCompletedPage extends StatefulWidget {
  const DownloadsCompletedPage({
    required this.searchQuery,
    super.key});
  final String searchQuery;
  @override
  State<DownloadsCompletedPage> createState() => _DownloadsCompletedPageState();
}

class _DownloadsCompletedPageState extends State<DownloadsCompletedPage> {
  @override
  Widget build(BuildContext context) {
    DownloadProvider downloadProvider = Provider.of(context);
    return AnimatedSwitcher(
      duration: const Duration(milliseconds: 300),
      child: downloadProvider.downloadedVideos.isEmpty
        ? Center(child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const Icon(Ionicons.cloud_download_outline, size: 64),
              const SizedBox(height: 8),
              Text(Languages.of(context)!.labelNoDownloadsYet, style: textStyle(context)),
              Padding(
                padding: const EdgeInsets.only(left: 32, right: 32),
                child: Text(Languages.of(context)!.labelNoDownloadsYetDescription, style: subtitleTextStyle(context, opacity: 0.6), textAlign: TextAlign.center,),
              ),
            ],
          ))
        : _body(),
    );
  }

  Widget _body() {
    DownloadProvider downloadProvider = Provider.of<DownloadProvider>(context);
    List<VideoDownload> downloads = downloadProvider.downloadedVideos.reversed.toList();
    if (widget.searchQuery.isNotEmpty) {
      downloads = downloadProvider.downloadedVideos.where((element) => element.title.toLowerCase().contains(widget.searchQuery.trim().toLowerCase())).toList();
    }
    return ListView.builder(
      padding: const EdgeInsets.only(top: 0).copyWith(bottom: (kToolbarHeight*1.5)+16),
      itemCount: downloads.length,
      itemBuilder: (context, index) {
        return CompletedDownloadTile(video: downloads[index]);
      }
    );
  }
}
