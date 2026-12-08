import 'package:flutter/material.dart';
import 'package:songtube/internal/global.dart';
import 'package:songtube/providers/app_settings.dart';
import 'package:songtube/ui/components/fancy_scaffold.dart';
import 'package:songtube/ui/components/palette_loader.dart';

class UiProvider extends ChangeNotifier {

  // Bottom Navigation Bar Current Index
  int _bottomNavigationBarIndex = AppSettings.defaultLandingPage.clamp(0, 2).toInt();
  int get bottomNavigationBarIndex => _bottomNavigationBarIndex;
  set bottomNavigationBarIndex(int value) {
    _bottomNavigationBarIndex = value.clamp(0, 2).toInt();
    notifyListeners();
  }

  /// Loads the User's preferred ThemeMode from local or remote storage.
  ThemeMode get themeMode {
    final savedMode = sharedPreferences.getInt('themeMode') ?? 0;
    switch (savedMode) {
      case 0:
        return ThemeMode.system;
      case 1:
        return ThemeMode.light;
      case 2:
        return ThemeMode.dark;
      default:
        return ThemeMode.system;
    }
  }

  /// Persists the user's preferred ThemeMode to local or remote storage.
  Future<void> updateThemeMode(ThemeMode theme) async {
    switch (theme) {
      case ThemeMode.system:
        await sharedPreferences.setInt('themeMode', 0);
        break;
      case ThemeMode.light:
        await sharedPreferences.setInt('themeMode', 1);
        break;
      case ThemeMode.dark:
        await sharedPreferences.setInt('themeMode', 2);
        break;
    }
    notifyListeners();
  }

  // Palette Loader Controller
  PaletteLoaderController paletteLoaderController = PaletteLoaderController();

  // Floating Video Widget Controller
  FloatingWidgetController fwController =
    FloatingWidgetController();

  // Indicate if we are on another route different than home
  bool onAltRoute = false;

  // Search Controllers
  TextEditingController homeSearchController = TextEditingController();
  FocusNode homeSearchNode = FocusNode();

  // Update State
  void setState() {
    notifyListeners();
  }

}
