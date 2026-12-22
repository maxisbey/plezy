import 'dart:async';
import 'dart:io';

import 'package:flutter/services.dart';

import '../utils/app_logger.dart';

/// Makes the player truly fullscreen in Android desktop mode on an external
/// display, where immersive mode alone leaves the taskbar and window header.
///
/// The native side ignores the request on the phone's own screen, on TVs and
/// below Android 14.
abstract final class DesktopModeFullscreenService {
  static const _channel = MethodChannel('com.plezy/device');

  static void enter() => _set(true);

  static void exit() => _set(false);

  static void _set(bool wanted) {
    if (!Platform.isAndroid) return;
    unawaited(
      _channel.invokeMethod<void>('setDesktopFullscreen', wanted).catchError((Object e) {
        appLogger.w('Failed to change desktop-mode fullscreen', error: e);
      }),
    );
  }
}
