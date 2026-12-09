import 'dart:io';

import 'package:audio_service/audio_service.dart';
import 'package:device_info_plus/device_info_plus.dart';
import 'package:flutter/material.dart';
import 'package:package_info_plus/package_info_plus.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:mytube/internal/language_tag.dart';
import 'package:mytube/internal/models/update/update_manger.dart';
import 'package:mytube/providers/app_settings.dart';

import '../services/audio_service.dart';

// Initialize All Global Variables
Future<void> initGlobals() async {
  sharedPreferences = await SharedPreferences.getInstance();
  deviceInfo = await DeviceInfoPlugin().androidInfo;
  androidSdk = deviceInfo.version.sdkInt;
  audioHandler = await AudioService.init<StAudioHandler>(
    builder: () => StAudioHandler(),
    config: const AudioServiceConfig(
      androidNotificationChannelId: 'com.jiangood.mytube',
      androidNotificationChannelName: 'MyTube',
    ));
  packageInfo = await PackageInfo.fromPlatform();
  bool autoUpdateEnabled = sharedPreferences.getBool(enableInAppUpdatesKey) ?? true;
  if (autoUpdateEnabled) {
    AppUpdateManger.inAppUpdater();
  }
}

// App Custom Accent Color
Color accentColor = const Color.fromARGB(255, 229, 12, 73);

// Platform Details
late AndroidDeviceInfo deviceInfo;

// Device SDK
late int androidSdk;

// Shared Preferences for user settings and app caching and stuff
late SharedPreferences sharedPreferences;

// Language chosen for the app UI
const String prefSelectedLanguageCode = "SelectedLanguageCode";

// Preferred audio track language: 'auto' (the app language), 'original', or a
// language code such as 'zh'.
const String preferredAudioLanguageKey = 'preferredAudioLanguage';

String get preferredAudioLanguageSetting =>
    sharedPreferences.getString(preferredAudioLanguageKey) ?? 'auto';
set preferredAudioLanguageSetting(String value) {
  sharedPreferences.setString(preferredAudioLanguageKey, value);
}

/// Language passed to the audio track selectors, or null when the user wants
/// the video's original audio regardless of its language.
String? get preferredAudioLanguage {
  final setting = preferredAudioLanguageSetting;
  if (setting == 'original') return null;
  if (setting.isEmpty || setting == 'auto') return appLanguageCode;
  return setting;
}

// Primary subtag (e.g. `en`, `zh`) of the app language, used to prefer the
// audio tracks and text the user actually understands.
String get appLanguageCode {
  final selected =
      normalizeLanguageTag(sharedPreferences.getString(prefSelectedLanguageCode));
  if (selected != null) return selected;
  // Before the user picks a language the UI follows the device language.
  return normalizeLanguageTag(Platform.localeName) ?? 'en';
}

// App initial Route getter and setter (First time default route is Intro Screen)
String get initialRoute =>
    sharedPreferences.getString('initialRoute') ?? 'intro';
set initialRoute(String route) {
  sharedPreferences.setString('initialRoute', route);
}

// Audio Handler used for background listening
late StAudioHandler audioHandler;

// App Info
late PackageInfo packageInfo;

// First run
bool get appFirstRun => sharedPreferences.getBool('appFirstRun') ?? true;

// Auto-update notice
bool get autoUpdateNotice => sharedPreferences.getBool('autoUpdateNotice') ?? true;

// Block for Picture in Picture mode

// Animation default values
const Duration kAnimationShortDuration = Duration(milliseconds: 150);
const Duration kAnimationDuration = Duration(milliseconds: 300);
const Duration kAnimationLongDuration = Duration(milliseconds: 500);
const Curve kAnimationCurve = Easing.standard;