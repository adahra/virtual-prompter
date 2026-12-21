import 'package:flutter_test/flutter_test.dart';
import 'package:flutter/services.dart';
import 'package:virtual_prompter/src/channel/overlay_channel.dart';
import 'package:virtual_prompter/src/service/overlay_service.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  group('OverlayChannel', () {
    const channelName = 'com.tovi.adahra.virtual_prompter/overlay';
    late MethodChannel channel;
    late List<MethodCall> loggedCalls;

    setUp(() {
      loggedCalls = [];
      channel = MethodChannel(channelName);
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(channel, (MethodCall call) async {
        loggedCalls.add(call);
        switch (call.method) {
          case 'hasPermission':
            return true;
          case 'requestPermission':
            return null;
          case 'hasManageExternalStorage':
            return true;
          case 'requestManageExternalStorage':
            return null;
          case 'startOverlay':
            return null;
          case 'stopOverlay':
            return null;
          case 'updateScript':
            return null;
          case 'getAppFilesDirPath':
            return '/tmp/appfiles';
          default:
            throw MissingPluginException('Not implemented: ${call.method}');
        }
      });
    });

    tearDown(() {
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(channel, null);
    });

    test('hasPermission returns true when platform returns true', () async {
      final overlayChannel = OverlayChannel();
      final result = await overlayChannel.hasPermission();
      expect(result, isTrue);
      expect(loggedCalls, hasLength(1));
      expect(loggedCalls.first.method, equals('hasPermission'));
    });

    test('hasPermission returns false when platform returns false', () async {
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(channel, (MethodCall call) async {
        loggedCalls.add(call);
        if (call.method == 'hasPermission') return false;
        return null;
      });

      final overlayChannel = OverlayChannel();
      final result = await overlayChannel.hasPermission();
      expect(result, isFalse);
    });

    test('requestPermission invokes correct method', () async {
      final overlayChannel = OverlayChannel();
      await overlayChannel.requestPermission();
      expect(loggedCalls, hasLength(1));
      expect(loggedCalls.first.method, equals('requestPermission'));
    });

    test('hasManageExternalStorage returns true when platform returns true', () async {
      final overlayChannel = OverlayChannel();
      final result = await overlayChannel.hasManageExternalStorage();

      expect(result, isTrue);
      expect(loggedCalls, hasLength(1));
      expect(loggedCalls.last.method, equals('hasManageExternalStorage'));
    });

    test('hasManageExternalStorage returns false when platform returns false', () async {
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(channel, (MethodCall call) async {
        loggedCalls.add(call);
        if (call.method == 'hasManageExternalStorage') return false;
        return null;
      });

      final overlayChannel = OverlayChannel();
      final result = await overlayChannel.hasManageExternalStorage();
      expect(result, isFalse);
    });

    test('requestManageExternalStorage invokes correct method', () async {
      final overlayChannel = OverlayChannel();
      await overlayChannel.requestManageExternalStorage();

      expect(loggedCalls, hasLength(1));
      expect(loggedCalls.last.method, equals('requestManageExternalStorage'));
    });

    test('startOverlay passes script argument', () async {
      const testScript = 'Test script content';
      final overlayChannel = OverlayChannel();
      await overlayChannel.startOverlay(testScript);
      expect(loggedCalls, hasLength(1));
      expect(loggedCalls.first.method, equals('startOverlay'));
      expect(loggedCalls.first.arguments, equals({'script': testScript}));
    });

    test('stopOverlay invokes correct method', () async {
      final overlayChannel = OverlayChannel();
      await overlayChannel.stopOverlay();
      expect(loggedCalls, hasLength(1));
      expect(loggedCalls.first.method, equals('stopOverlay'));
    });

    test('updateScript passes script argument', () async {
      final overlayChannel = OverlayChannel();
      await overlayChannel.updateScript('Updated text');
      expect(loggedCalls, hasLength(1));
      expect(loggedCalls.first.method, equals('updateScript'));
      expect(loggedCalls.first.arguments, equals({'script': 'Updated text'}));
    });

    test('getAppFilesDirPath returns path from platform', () async {
      final overlayChannel = OverlayChannel();
      final path = await overlayChannel.getAppFilesDirPath();
      expect(path, equals('/tmp/appfiles'));
      expect(loggedCalls.first.method, equals('getAppFilesDirPath'));
    });
  });

  group('OverlayService', () {
    const channelName = 'com.tovi.adahra.virtual_prompter/overlay';
    late MethodChannel channel;
    late List<MethodCall> loggedCalls;

    setUp(() {
      loggedCalls = [];
      channel = MethodChannel(channelName);
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(channel, (MethodCall call) async {
        loggedCalls.add(call);
        switch (call.method) {
          case 'hasPermission':
            return true;
          case 'requestPermission':
            return null;
          case 'hasManageExternalStorage':
            return true;
          case 'requestManageExternalStorage':
            return null;
          case 'startOverlay':
            return null;
          case 'stopOverlay':
            return null;
          case 'updateScript':
            return null;
          case 'getAppFilesDirPath':
            return '/tmp/appfiles';
          default:
            throw MissingPluginException('Not implemented: ${call.method}');
        }
      });
    });

    tearDown(() {
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(channel, null);
    });

    test('startOverlay returns true when permission granted', () async {
      final service = OverlayService();
      final result = await service.startOverlay('Test script');
      expect(result, isTrue);
      expect(loggedCalls.any((c) => c.method == 'hasPermission'), isTrue);
      expect(loggedCalls.any((c) => c.method == 'startOverlay'), isTrue);
    });

    test('startOverlay returns false and requests permission when not granted', () async {
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(channel, (MethodCall call) async {
        loggedCalls.add(call);
        if (call.method == 'hasPermission') return false;
        if (call.method == 'requestPermission') return null;
        return null;
      });

      final service = OverlayService();
      final result = await service.startOverlay('Test script');
      expect(result, isFalse);
      expect(loggedCalls.any((c) => c.method == 'hasPermission'), isTrue);
      expect(loggedCalls.any((c) => c.method == 'requestPermission'), isTrue);
      expect(loggedCalls.any((c) => c.method == 'startOverlay'), isFalse);
    });

    test('stopOverlay invokes channel method', () async {
      final service = OverlayService();
      await service.stopOverlay();
      expect(loggedCalls.any((c) => c.method == 'stopOverlay'), isTrue);
    });

    test('hasManageExternalStorage delegates to channel', () async {
      final service = OverlayService();
      final result = await service.hasManageExternalStorage();
      expect(result, isTrue);
      expect(loggedCalls.any((c) => c.method == 'hasManageExternalStorage'), isTrue);
    });

    test('requestManageExternalStorage invokes channel method', () async {
      final service = OverlayService();
      await service.requestManageExternalStorage();
      expect(loggedCalls.any((c) => c.method == 'requestManageExternalStorage'), isTrue);
    });

    test('updateScript invokes channel method with script', () async {
      final service = OverlayService();
      await service.updateScript('Updated');
      expect(loggedCalls.any((c) => c.method == 'updateScript'), isTrue);
      final call = loggedCalls.firstWhere((c) => c.method == 'updateScript');
      expect(call.arguments, equals({'script': 'Updated'}));
    });

    test('getAppFilesDirPath delegates to channel', () async {
      final service = OverlayService();
      final path = await service.getAppFilesDirPath();
      expect(path, equals('/tmp/appfiles'));
    });
  });
}