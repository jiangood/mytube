import 'package:android_intent_plus/android_intent.dart';
import 'package:android_intent_plus/flag.dart';
import 'package:flutter/material.dart';
import 'package:iconsax/iconsax.dart';
import 'package:provider/provider.dart';
import 'package:share_plus/share_plus.dart';
import 'package:songtube/internal/models/song_item.dart';
import 'package:songtube/languages/languages.dart';
import 'package:songtube/main.dart';
import 'package:songtube/providers/content_provider.dart';
import 'package:songtube/providers/download_provider.dart';
import 'package:songtube/ui/components/song_thumbnail.dart';
import 'package:songtube/ui/sheets/common_sheet.dart';
import 'package:songtube/ui/components/common_sheet_widget.dart';
import 'package:songtube/ui/text_styles.dart';
import 'package:songtube/ui/ui_utils.dart';

/// A simple tile used to list completed downloads (audio or video).
/// Music playback has been removed from the app, so tapping a file opens it
/// with an external application instead of the (removed) in-app player.
class CompletedDownloadTile extends StatelessWidget {
  const CompletedDownloadTile({
    required this.song,
    Key? key,
  }) : super(key: key);

  final SongItem song;

  void _openExternally() {
    AndroidIntent(
      action: 'action_view',
      type: song.isVideo ? 'video/*' : 'audio/*',
      data: Uri.parse(song.id).toString(),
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
            title: Languages.of(context)!.labelDeleteSong,
            body: Text('Are you sure? This action is irreversible!', style: subtitleTextStyle(context)),
            actions: [
              TextButton(
                onPressed: () => Navigator.pop(context, true),
                child: Text('Delete', style: smallTextStyle(context).copyWith(color: Colors.red)),
              ),
              TextButton(
                onPressed: () => Navigator.pop(context, false),
                child: Text('Cancel', style: smallTextStyle(context)),
              ),
            ],
          );
        },
      ),
    );
    if (result ?? false) {
      await downloadProvider.deleteDownload(song);
    }
  }

  void _openVideoPlayer(BuildContext context) {
    if (song.videoId == null) return;
    Provider.of<ContentProvider>(context, listen: false).loadVideoPlayer(song.videoId);
  }

  void _share() {
    SharePlus.instance.share(ShareParams(
      title: song.title,
      text: '${song.title} - ${song.artist}\n\nShared from SongTube',
      files: [XFile(song.id, mimeType: song.isVideo ? 'video/*' : 'audio/*')],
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
              child: Stack(
                fit: StackFit.expand,
                alignment: Alignment.center,
                children: [
                  SongThumbnail(uri: song.id),
                  if (song.isVideo)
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
            const SizedBox(width: 16),
            Expanded(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(song.title, style: smallTextStyle(context), maxLines: 1),
                  Text(song.artist ?? 'Unknown', style: tinyTextStyle(context, opacity: 0.6), maxLines: 1),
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
                    _share();
                    break;
                  case 'delete':
                    _confirmDelete(context);
                    break;
                }
              },
              itemBuilder: (context) => [
                if (song.videoId != null)
                PopupMenuItem(value: 'video', child: Text('Open Video Player', style: smallTextStyle(context))),
                PopupMenuItem(value: 'share', child: Text(Languages.of(context)!.labelShareSong, style: smallTextStyle(context))),
                PopupMenuItem(value: 'delete', child: Text(Languages.of(context)!.labelDeleteSong, style: smallTextStyle(context))),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
