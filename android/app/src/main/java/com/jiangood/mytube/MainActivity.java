package com.jiangood.mytube;

import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.app.RemoteAction;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.util.Rational;

import androidx.annotation.NonNull;

import com.ryanheise.audioservice.AudioServiceActivity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.flutter.embedding.engine.FlutterEngine;
import io.flutter.plugin.common.EventChannel;
import io.flutter.plugin.common.MethodChannel;

/**
 * Hosts the Flutter app and implements the Android picture-in-picture window
 * ("浮窗播放"), the same way mainstream video apps do:
 *
 * - the video keeps playing in a small window when the user leaves the app
 * - the window matches the video's aspect ratio
 * - the window exposes a play/pause action
 * - the Flutter UI is told when the window opens or closes so it can show the
 *   video alone and restore the normal interface afterwards
 */
public class MainActivity extends AudioServiceActivity {

  private static final String METHOD_CHANNEL = "mytube/pip";
  private static final String EVENT_CHANNEL = "mytube/pip_events";
  private static final String ACTION_TOGGLE_PLAYBACK = "com.jiangood.mytube.pip.TOGGLE_PLAYBACK";

  private EventChannel.EventSink eventSink;
  private BroadcastReceiver actionReceiver;
  private boolean pipSupported = false;
  private boolean playing = false;
  private boolean autoEnter = true;
  private double videoAspectRatio = 16d / 9d;

  // Set when the user leaves the app and picture-in-picture is about to start.
  // Entering PiP is asynchronous, so the Flutter side may ask about it before
  // isInPictureInPictureMode() reports true.
  private boolean pipPending = false;

  @Override
  public void configureFlutterEngine(@NonNull FlutterEngine flutterEngine) {
    super.configureFlutterEngine(flutterEngine);

    pipSupported = getPackageManager()
        .hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE);

    new MethodChannel(flutterEngine.getDartExecutor().getBinaryMessenger(), METHOD_CHANNEL)
        .setMethodCallHandler((call, result) -> {
          switch (call.method) {
            case "isSupported":
              result.success(pipSupported);
              break;
            case "isInPipMode":
              result.success(isInPipMode());
              break;
            case "enterPip": {
              final Double ratio = call.argument("aspectRatio");
              if (ratio != null && ratio > 0) {
                videoAspectRatio = ratio;
              }
              result.success(enterPipMode());
              break;
            }
            case "setPipState": {
              final Boolean isPlaying = call.argument("playing");
              final Boolean shouldAutoEnter = call.argument("autoEnter");
              final Double ratio = call.argument("aspectRatio");
              if (isPlaying != null) {
                playing = isPlaying;
              }
              if (shouldAutoEnter != null) {
                autoEnter = shouldAutoEnter;
              }
              if (ratio != null && ratio > 0) {
                videoAspectRatio = ratio;
              }
              updatePipParams();
              result.success(null);
              break;
            }
            default:
              result.notImplemented();
              break;
          }
        });

    new EventChannel(flutterEngine.getDartExecutor().getBinaryMessenger(), EVENT_CHANNEL)
        .setStreamHandler(new EventChannel.StreamHandler() {
          @Override
          public void onListen(Object arguments, EventChannel.EventSink events) {
            eventSink = events;
            registerActionReceiver();
            events.success(pipEvent());
          }

          @Override
          public void onCancel(Object arguments) {
            eventSink = null;
          }
        });
  }

  @Override
  public void onUserLeaveHint() {
    super.onUserLeaveHint();
    if (!pipSupported || !playing || !isAutoEnterPreferenceEnabled()) {
      return;
    }
    // Entering the window is asynchronous. Remember the request so the
    // Flutter side can tell that this pause is a picture-in-picture
    // transition (Android 12+ auto-enters from the parameters set in
    // updatePipParams()).
    pipPending = true;
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && !enterPipMode()) {
      pipPending = false;
    }
  }

  @Override
  public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode,
      @NonNull Configuration newConfig) {
    super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
    pipPending = false;
    if (eventSink != null) {
      eventSink.success(pipEvent());
    }
    updatePipParams();
  }

  @Override
  protected void onResume() {
    super.onResume();
    pipPending = false;
  }

  @Override
  protected void onDestroy() {
    if (actionReceiver != null) {
      try {
        unregisterReceiver(actionReceiver);
      } catch (IllegalArgumentException ignored) {
      }
      actionReceiver = null;
    }
    super.onDestroy();
  }

  private boolean isInPipMode() {
    return pipPending || isInPictureInPictureMode();
  }

  private boolean enterPipMode() {
    if (!pipSupported) {
      return false;
    }
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        return enterPictureInPictureMode(buildPipParams());
      }
      // Picture-in-picture exists since Android 7.0 but without parameters.
      enterPictureInPictureMode();
      return true;
    } catch (IllegalStateException | IllegalArgumentException e) {
      return false;
    }
  }

  private void updatePipParams() {
    if (!pipSupported || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
      return;
    }
    try {
      setPictureInPictureParams(buildPipParams());
    } catch (IllegalStateException | IllegalArgumentException ignored) {
    }
  }

  private PictureInPictureParams buildPipParams() {
    final boolean autoEnterEnabled = isAutoEnterPreferenceEnabled();
    final PictureInPictureParams.Builder builder = new PictureInPictureParams.Builder()
        .setAspectRatio(sanitizedAspectRatio());
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      builder.setAutoEnterEnabled(autoEnterEnabled && playing);
      builder.setSeamlessResizeEnabled(true);
    }
    builder.setActions(buildActions());
    return builder.build();
  }

  /**
   * Reads the "leave the app in a floating window" preference straight from
   * shared_preferences so toggling it in the settings takes effect without a
   * round trip through Flutter. Matches AppSettings.enableAutoPictureInPictureMode.
   */
  private boolean isAutoEnterPreferenceEnabled() {
    try {
      return getSharedPreferences("FlutterSharedPreferences", MODE_PRIVATE)
          .getBoolean("flutter.enableAutoPictureInPictureMode", autoEnter);
    } catch (Exception e) {
      return autoEnter;
    }
  }

  private Rational sanitizedAspectRatio() {
    double ratio = videoAspectRatio;
    if (Double.isNaN(ratio) || Double.isInfinite(ratio) || ratio <= 0) {
      ratio = 16d / 9d;
    }
    // Android accepts ratios between 1:2.39 and 2.39:1.
    ratio = Math.max(1d / 2.39d, Math.min(2.39d, ratio));
    return new Rational((int) Math.round(ratio * 1000), 1000);
  }

  private List<RemoteAction> buildActions() {
    final List<RemoteAction> actions = new ArrayList<>();
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
      return actions;
    }
    final int icon = playing
        ? android.R.drawable.ic_media_pause
        : android.R.drawable.ic_media_play;
    final String title = playing ? "Pause" : "Play";
    final Intent intent = new Intent(ACTION_TOGGLE_PLAYBACK).setPackage(getPackageName());
    final PendingIntent pendingIntent = PendingIntent.getBroadcast(
        this,
        0,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    actions.add(new RemoteAction(
        Icon.createWithResource(this, icon),
        title,
        title,
        pendingIntent));
    return actions;
  }

  private void registerActionReceiver() {
    if (actionReceiver != null) {
      return;
    }
    actionReceiver = new BroadcastReceiver() {
      @Override
      public void onReceive(Context context, Intent intent) {
        if (ACTION_TOGGLE_PLAYBACK.equals(intent.getAction()) && eventSink != null) {
          final Map<String, Object> event = new HashMap<>();
          event.put("event", "action");
          event.put("action", "togglePlayback");
          eventSink.success(event);
        }
      }
    };
    final IntentFilter filter = new IntentFilter(ACTION_TOGGLE_PLAYBACK);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      registerReceiver(actionReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
    } else {
      registerReceiver(actionReceiver, filter);
    }
  }

  private Map<String, Object> pipEvent() {
    final Map<String, Object> event = new HashMap<>();
    event.put("event", "pipChanged");
    event.put("isInPip", isInPictureInPictureMode());
    return event;
  }
}
