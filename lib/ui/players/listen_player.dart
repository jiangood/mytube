import 'dart:math';

import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import 'package:mytube/languages/languages.dart';
import 'package:mytube/providers/listen_mode_provider.dart';
import 'package:mytube/providers/sleep_timer_provider.dart';
import 'package:mytube/ui/sheets/common_sheet.dart';
import 'package:mytube/ui/sheets/sleep_timer_sheet.dart';
import 'package:mytube/ui/text_styles.dart';
import 'package:mytube/ui/ui_utils.dart';

/// Full screen audio-only player, shown after entering the "listen to video"
/// mode. It mirrors the listening experience of apps like iQiyi: a large
/// cover, the title, seek controls, playback speed and a sleep timer, while
/// the video itself stays paused in the background.
class ListenPlayerPage extends StatefulWidget {
  const ListenPlayerPage({this.onSleepTimerExpire, super.key});

  final VoidCallback? onSleepTimerExpire;

  @override
  State<ListenPlayerPage> createState() => _ListenPlayerPageState();
}

class _ListenPlayerPageState extends State<ListenPlayerPage> {
  static const List<double> _speeds = <double>[0.75, 1.0, 1.25, 1.5, 1.75, 2.0];

  ListenModeProvider? _listenMode;
  double? _dragValue;
  bool _exiting = false;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _listenMode ??= Provider.of<ListenModeProvider>(context, listen: false);
  }

  @override
  void dispose() {
    if (!_exiting) {
      _exiting = true;
      _listenMode?.exit();
    }
    super.dispose();
  }

  Future<void> _close() async {
    if (_exiting) return;
    _exiting = true;
    try {
      await _listenMode?.exit();
    } finally {
      if (mounted) {
        Navigator.of(context).pop();
      }
    }
  }

  String _speedLabel(double speed) {
    return speed == speed.roundToDouble()
        ? '${speed.toStringAsFixed(1)}x'
        : '${speed}x';
  }

  @override
  Widget build(BuildContext context) {
    final listen = Provider.of<ListenModeProvider>(context);
    final timer = Provider.of<SleepTimerProvider>(context);
    final languages = Languages.of(context)!;
    final primary = Theme.of(context).primaryColor;

    final timerLabel = timer.isActive
        ? (timer.stopAfterCurrent
              ? languages.labelStopAfterCurrent
              : '${timer.remainingMinutes}${languages.labelMinuteShort}')
        : languages.labelSleepTimer;

    return Scaffold(
      backgroundColor: const Color(0xFF0B0B0F),
      body: SafeArea(
        child: Column(
          children: [
            _topBar(context, languages),
            Expanded(
              child: LayoutBuilder(
                builder: (context, constraints) {
                  final coverSize = min(
                    constraints.maxWidth * 0.66,
                    constraints.maxHeight * 0.38,
                  );
                  return SingleChildScrollView(
                    physics: const BouncingScrollPhysics(),
                    padding: const EdgeInsets.symmetric(horizontal: 28),
                    child: ConstrainedBox(
                      constraints: BoxConstraints(
                        minHeight: constraints.maxHeight,
                      ),
                      child: Column(
                        mainAxisAlignment: MainAxisAlignment.spaceEvenly,
                        children: [
                          Column(
                            children: [
                              _cover(context, listen, coverSize),
                              const SizedBox(height: 26),
                              Text(
                                listen.title,
                                style: textStyle(
                                  context,
                                  bold: true,
                                ).copyWith(color: Colors.white, fontSize: 19),
                                maxLines: 2,
                                textAlign: TextAlign.center,
                                overflow: TextOverflow.ellipsis,
                              ),
                              const SizedBox(height: 6),
                              Text(
                                listen.uploader,
                                style: smallTextStyle(
                                  context,
                                  opacity: 0.65,
                                ).copyWith(color: Colors.white70),
                                maxLines: 1,
                                textAlign: TextAlign.center,
                                overflow: TextOverflow.ellipsis,
                              ),
                            ],
                          ),
                          Column(
                            children: [
                              _progress(context, listen, primary),
                              const SizedBox(height: 4),
                              _controls(context, listen, primary, languages),
                              const SizedBox(height: 26),
                              _secondaryActions(context, listen, timerLabel),
                              const SizedBox(height: 8),
                            ],
                          ),
                        ],
                      ),
                    ),
                  );
                },
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _topBar(BuildContext context, Languages languages) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(6, 4, 6, 0),
      child: Row(
        children: [
          Semantics(
            label: languages.labelExitListening,
            button: true,
            child: IconButton(
              onPressed: _close,
              icon: const Icon(
                Icons.keyboard_arrow_down_rounded,
                color: Colors.white,
              ),
            ),
          ),
          Expanded(
            child: Row(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                const Icon(
                  Icons.headphones_rounded,
                  color: Colors.white70,
                  size: 16,
                ),
                const SizedBox(width: 6),
                Text(
                  languages.labelListeningNow,
                  style: tinyTextStyle(
                    context,
                  ).copyWith(color: Colors.white70, letterSpacing: 1.2),
                ),
              ],
            ),
          ),
          const SizedBox(width: 48),
        ],
      ),
    );
  }

  Widget _cover(BuildContext context, ListenModeProvider listen, double size) {
    final artUrl = listen.artUrl;
    return Container(
      width: size,
      height: size,
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(28),
        color: Colors.white10,
        boxShadow: [
          BoxShadow(
            color: Colors.black.withOpacity(0.55),
            blurRadius: 40,
            offset: const Offset(0, 18),
          ),
        ],
      ),
      child: ClipRRect(
        borderRadius: BorderRadius.circular(28),
        child: Stack(
          fit: StackFit.expand,
          children: [
            if (artUrl != null)
              Image.network(
                artUrl,
                fit: BoxFit.cover,
                errorBuilder: (context, error, stackTrace) => _coverFallback(),
              )
            else
              _coverFallback(),
            // Soft dark gradient so the artwork blends into the dark screen.
            const DecoratedBox(
              decoration: BoxDecoration(
                gradient: LinearGradient(
                  begin: Alignment.topCenter,
                  end: Alignment.bottomCenter,
                  colors: [Colors.transparent, Color(0x66000000)],
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _coverFallback() {
    return const DecoratedBox(
      decoration: BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: [Color(0xFF2A2A33), Color(0xFF141418)],
        ),
      ),
      child: Center(
        child: Icon(Icons.headphones_rounded, color: Colors.white24, size: 64),
      ),
    );
  }

  Widget _progress(
    BuildContext context,
    ListenModeProvider listen,
    Color primary,
  ) {
    final total = listen.duration.inSeconds.toDouble();
    final maxValue = total > 0 ? total : 1.0;
    final position = (_dragValue ?? listen.position.inSeconds.toDouble())
        .clamp(0.0, maxValue)
        .toDouble();
    final shown = Duration(
      seconds: (_dragValue ?? listen.position.inSeconds.toDouble()).round(),
    );
    return Column(
      children: [
        SliderTheme(
          data: SliderThemeData(
            trackHeight: 3,
            activeTrackColor: primary,
            inactiveTrackColor: Colors.white24,
            thumbColor: primary,
            overlayColor: primary.withOpacity(0.15),
            thumbShape: const RoundSliderThumbShape(enabledThumbRadius: 6),
            overlayShape: const RoundSliderOverlayShape(overlayRadius: 16),
          ),
          child: Slider(
            value: position,
            min: 0,
            max: maxValue,
            onChangeStart: (value) => setState(() => _dragValue = value),
            onChanged: (value) => setState(() => _dragValue = value),
            onChangeEnd: (value) {
              setState(() => _dragValue = null);
              listen.seek(Duration(seconds: value.round()));
            },
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 6),
          child: Row(
            children: [
              Text(
                UiUtils.timeFormatter(shown.inSeconds),
                style: tinyTextStyle(context).copyWith(color: Colors.white54),
              ),
              const Spacer(),
              Text(
                UiUtils.timeFormatter(listen.duration.inSeconds),
                style: tinyTextStyle(context).copyWith(color: Colors.white54),
              ),
            ],
          ),
        ),
      ],
    );
  }

  Widget _controls(
    BuildContext context,
    ListenModeProvider listen,
    Color primary,
    Languages languages,
  ) {
    return Row(
      mainAxisAlignment: MainAxisAlignment.center,
      children: [
        _skipButton(
          icon: Icons.replay_10_rounded,
          label: languages.labelRewind10,
          onTap: () => listen.skipBy(const Duration(seconds: -10)),
        ),
        const SizedBox(width: 34),
        Semantics(
          button: true,
          label: listen.isPlaying ? languages.labelPause : languages.labelPlay,
          child: GestureDetector(
            onTap: listen.togglePlayPause,
            child: Container(
              width: 76,
              height: 76,
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                color: primary,
                boxShadow: [
                  BoxShadow(
                    color: primary.withOpacity(0.35),
                    blurRadius: 24,
                    offset: const Offset(0, 8),
                  ),
                ],
              ),
              child: AnimatedSwitcher(
                duration: const Duration(milliseconds: 150),
                child: Icon(
                  listen.isPlaying
                      ? Icons.pause_rounded
                      : Icons.play_arrow_rounded,
                  key: ValueKey(listen.isPlaying),
                  color: Colors.white,
                  size: 42,
                ),
              ),
            ),
          ),
        ),
        const SizedBox(width: 34),
        _skipButton(
          icon: Icons.forward_10_rounded,
          label: languages.labelForward10,
          onTap: () => listen.skipBy(const Duration(seconds: 10)),
        ),
      ],
    );
  }

  Widget _skipButton({
    required IconData icon,
    required String label,
    required VoidCallback onTap,
  }) {
    return Semantics(
      button: true,
      label: label,
      child: InkResponse(
        onTap: onTap,
        radius: 32,
        child: Padding(
          padding: const EdgeInsets.all(10),
          child: Icon(icon, color: Colors.white, size: 36),
        ),
      ),
    );
  }

  Widget _secondaryActions(
    BuildContext context,
    ListenModeProvider listen,
    String timerLabel,
  ) {
    return Wrap(
      alignment: WrapAlignment.center,
      spacing: 14,
      runSpacing: 10,
      children: [
        _pill(
          context,
          icon: Icons.speed_rounded,
          label: _speedLabel(listen.speed),
          onTap: () => _showSpeedSheet(context, listen),
        ),
        _pill(
          context,
          icon: Icons.bedtime_outlined,
          label: timerLabel,
          onTap: () => _showSleepTimerSheet(context),
        ),
      ],
    );
  }

  Widget _pill(
    BuildContext context, {
    required IconData icon,
    required String label,
    required VoidCallback onTap,
  }) {
    return InkWell(
      borderRadius: BorderRadius.circular(30),
      onTap: onTap,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
        decoration: BoxDecoration(
          color: Colors.white10,
          borderRadius: BorderRadius.circular(30),
        ),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(icon, color: Colors.white70, size: 16),
            const SizedBox(width: 6),
            ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 150),
              child: Text(
                label,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: tinyTextStyle(context).copyWith(color: Colors.white70),
              ),
            ),
          ],
        ),
      ),
    );
  }

  void _showSpeedSheet(BuildContext context, ListenModeProvider listen) {
    UiUtils.showModal(
      context: context,
      modal: CommonSheet(
        useInitChildSize: true,
        builder: (context, scrollController) {
          return ListView(
            controller: scrollController,
            padding: const EdgeInsets.only(bottom: 12),
            children: _speeds.map((speed) {
              final selected = (listen.speed - speed).abs() < 0.001;
              return ListTile(
                contentPadding: const EdgeInsets.symmetric(horizontal: 20),
                title: Text(_speedLabel(speed), style: smallTextStyle(context)),
                trailing: selected
                    ? Icon(Icons.check, color: Theme.of(context).primaryColor)
                    : null,
                onTap: () {
                  listen.setSpeed(speed);
                  Navigator.pop(context);
                },
              );
            }).toList(),
          );
        },
      ),
    );
  }

  void _showSleepTimerSheet(BuildContext context) {
    UiUtils.showModal(
      context: context,
      modal: SleepTimerSheet(onSleepTimerExpire: widget.onSleepTimerExpire),
    );
  }
}
