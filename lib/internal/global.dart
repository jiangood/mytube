import 'package:device_info_plus/device_info_plus.dart';
import 'package:flutter/material.dart';
import 'package:package_info_plus/package_info_plus.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:songtube/internal/models/update/update_manger.dart';
import 'package:songtube/providers/app_settings.dart';

// Initialize All Global Variables
Future<void> initGlobals() async {
  sharedPreferences = await SharedPreferences.getInstance();
  deviceInfo = await DeviceInfoPlugin().androidInfo;
  androidSdk = deviceInfo.version.sdkInt;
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

// App initial Route getter and setter (First time default route is Intro Screen)
String get initialRoute =>
    sharedPreferences.getString('initialRoute') ?? 'intro';
set initialRoute(String route) {
  sharedPreferences.setString('initialRoute', route);
}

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