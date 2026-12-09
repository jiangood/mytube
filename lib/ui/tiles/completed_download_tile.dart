import 'package:android_intent_plus/android_intent.dart';
import 'package:android_intent_plus/flag.dart';
import 'package:flutter/material.dart';
import 'package:iconsax/iconsax.dart';
import 'package:provider/provider.dart';
import 'package:share_plus/share_plus.dart';
import 'package:mytube/internal/models/video_download.dart';
import 'package:mytube/languages/languages.dart';
import 'package:mytube/main.dart';
import 'package:mytube/providers/content_provider.dart';
import 'package:mytube/providers/download_provider.dart';
import 'package:mytube/ui/sheets/common_sheet.dart';
import 'package:mytube/ui/components/common_sheet_widget.dart';
import 'package:mytube/ui/text_styles.dart';
import 'package:mytube/ui/ui_utils.dart';
import 'package:transparent_image/transparent_image.dart';

/// A simple tile used to list completed video downloads.
/// Tapping a file opens it with an external application instead of the
/// in-app player.
class CompletedDownloadTile extends StatelessWidget {
  const CompletedDownloadTile({
    required this.video,
    Key? key,
  }) : super(key: key);

  final VideoDownload video;

  void _openExternally() {
    AndroidIntent(
      action: 'action_view',
      type: 'video/*',
      data: Uri.parse(video.id).toString(),
      flags: <int>[
        Flag.FLAG_ACTIVITY_NEW_TASK,
        Flag.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
      ],
    ).launch();
  }

  Future<void> _confirmDelete(BuildContext context) async {
    final downloadProvider = Provider.of<DownloadProvider>(context, listen: false);
    final result = await UiUtils.showModal(
      context: internalNavigatorKey.currentContext!,
      modal: CommonSheet(
        builder: (context, scrollController) {
          return CommonSheetWidget(
            title: Languages.of(context)!.labelDelete,
            body: Text(Languages.of(context)!.labelAreYouSureIrreversible, style: subtitleTextStyle(context)),
            actions: [
              TextButton(
                onPressed: () => Navigator.pop(context, true),
                child: Text(Languages.of(context)!.labelDelete, style: smallTextStyle(context).copyWith(color: Colors.red)),
              ),
              TextButton(
                onPressed: () => Navigator.pop(context, false),
                child: Text(Languages.of(context)!.labelCancel, style: smallTextStyle(context)),
              ),
            ],
          );
        },
      ),
    );
    if (result ?? false) {
      await downloadProvider.deleteDownload(video);
    }
  }

  void _openVideoPlayer(BuildContext context) {
    if (video.videoId == null) return;
    Provider.of<ContentProvider>(context, listen: false).loadVideoPlayer(video.videoId);
  }

  void _share(BuildContext context) {
    SharePlus.instance.share(ShareParams(
      title: video.title,
      text: '${video.title} - ${video.uploader ?? Languages.of(context)!.labelUnknown}\n\n${Languages.of(context)!.labelSharedFromApp}',
      files: [XFile(video.id, mimeType: 'video/*')],
    ));
  }

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: _openExternally,
      child: Padding(
        padding: const EdgeInsets.all(16).copyWith(top: 8, bottom: 8),
        child: Row(
          children: [
            AspectRatio(
              aspectRatio: 1,
              child: ClipRRect(
                borderRadius: BorderRadius.circular(15),
                child: Stack(
                  fit: StackFit.expand,
                  alignment: Alignment.center,
                  children: [
                    FadeInImage(
                      fadeInDuration: const Duration(milliseconds: 200),
                      image: video.thumbnailUrl != null && video.thumbnailUrl!.isNotEmpty
                        ? NetworkImage(video.thumbnailUrl!) as ImageProvider
                        : MemoryImage(kTransparentImage),
                      placeholder: MemoryImage(kTransparentImage),
                      fit: BoxFit.cover,
                    ),
                    Container(
                      padding: const EdgeInsets.all(8),
                      decoration: BoxDecoration(
                        borderRadius: BorderRadius.circular(100),
                        color: Theme.of(context).cardColor.withOpacity(0.4),
                      ),
                      child: Icon(Iconsax.video, color: Theme.of(context).iconTheme.color, size: 20),
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(width: 16),
            Expanded(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(video.title, style: smallTextStyle(context), maxLines: 1),
                  Text(video.uploader ?? Languages.of(context)!.labelUnknown, style: tinyTextStyle(context, opacity: 0.6), maxLines: 1),
                ],
              ),
            ),
            PopupMenuButton<String>(
              icon: Icon(Icons.more_vert_rounded, color: Theme.of(context).iconTheme.color, size: 20),
              color: Theme.of(context).cardColor,
              onSelected: (value) {
                switch (value) {
                  case 'video':
                    _openVideoPlayer(context);
                    break;
                  case 'share':
                    _share(context);
                    break;
                  case 'delete':
                    _confirmDelete(context);
                    break;
                }
              },
              itemBuilder: (context) => [
                if (video.videoId != null)
                PopupMenuItem(value: 'video', child: Text(Languages.of(context)!.labelOpenVideoPlayer, style: smallTextStyle(context))),
                PopupMenuItem(value: 'share', child: Text(Languages.of(context)!.labelShareVideo, style: smallTextStyle(context))),
                PopupMenuItem(value: 'delete', child: Text(Languages.of(context)!.labelDelete, style: smallTextStyle(context))),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
