import '../channel/overlay_channel.dart';

class OverlayService {
  OverlayService({OverlayChannel? channel}) : _channel = channel ?? OverlayChannel();

  final OverlayChannel _channel;

  Future<bool> startOverlay(String script) async {
    final hasPermission = await _channel.hasPermission();
    if (!hasPermission) {
      await _channel.requestPermission();
      return false;
    }
    await _channel.startOverlay(script);
    return true;
  }

  Future<void> updateScript(String script) async {
    await _channel.updateScript(script);
  }

  Future<void> stopOverlay() async {
    await _channel.stopOverlay();
  }

  Future<bool> hasManageExternalStorage() async {
    return await _channel.hasManageExternalStorage();
  }

  Future<void> requestManageExternalStorage() async {
    await _channel.requestManageExternalStorage();
  }

  Future<String?> getAppFilesDirPath() async {
    return await _channel.getAppFilesDirPath();
  }
}