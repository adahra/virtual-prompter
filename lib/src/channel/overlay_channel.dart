import 'package:flutter/services.dart';

const String _channelName = 'com.tovi.adahra.virtual_prompter/overlay';

class OverlayChannel {
  static const MethodChannel _channel = MethodChannel(_channelName);

  Future<bool> hasPermission() async {
    return await _channel.invokeMethod<bool>('hasPermission') ?? false;
  }

  Future<void> requestPermission() async {
    await _channel.invokeMethod<void>('requestPermission');
  }

  Future<bool> hasManageExternalStorage() async {
    return await _channel.invokeMethod<bool>('hasManageExternalStorage') ?? false;
  }

  Future<void> requestManageExternalStorage() async {
    await _channel.invokeMethod<void>('requestManageExternalStorage');
  }

  Future<void> startOverlay(String script) async {
    await _channel.invokeMethod<void>('startOverlay', {'script': script});
  }

  Future<void> updateScript(String script) async {
    await _channel.invokeMethod<void>('updateScript', {'script': script});
  }

  Future<String?> getAppFilesDirPath() async {
    return await _channel.invokeMethod<String>('getAppFilesDirPath');
  }

  Future<void> stopOverlay() async {
    await _channel.invokeMethod<void>('stopOverlay');
  }
}
