import 'dart:convert';
import 'dart:io';

import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_prompter/src/provider/prompter_provider.dart';
import 'package:virtual_prompter/src/service/overlay_service.dart';

void main() {
  group('PrompterProvider script library', () {
    late Directory tempDir;
    late PrompterProvider provider;

    setUp(() async {
      tempDir = await Directory.systemTemp.createTemp('vp_lib_');
      provider = PrompterProvider(getFilesDirPath: () async => tempDir.path);
    });

    tearDown(() async {
      if (await tempDir.exists()) {
        await tempDir.delete(recursive: true);
      }
    });

    test('loadLibrary returns empty when no file', () async {
      await provider.loadLibrary();
      expect(provider.savedScripts, isEmpty);
    });

    test('saveScript persists and loadLibrary reads it', () async {
      provider.updateScript('Halo dunia');
      await provider.saveScript('Naskah 1');
      await provider.loadLibrary();
      expect(provider.savedScripts.length, 1);
      expect(provider.savedScripts.first.name, 'Naskah 1');
      expect(provider.savedScripts.first.text, 'Halo dunia');
    });

    test('saveScript overwrites same name', () async {
      provider.updateScript('Versi 1');
      await provider.saveScript('Naskah');
      provider.updateScript('Versi 2');
      await provider.saveScript('Naskah');
      await provider.loadLibrary();
      expect(provider.savedScripts.length, 1);
      expect(provider.savedScripts.first.text, 'Versi 2');
    });

    test('deleteScript removes entry', () async {
      provider.updateScript('A');
      await provider.saveScript('Satu');
      provider.updateScript('B');
      await provider.saveScript('Dua');
      await provider.deleteScript('Satu');
      await provider.loadLibrary();
      expect(provider.savedScripts.map((e) => e.name), ['Dua']);
    });

    test('loadScript sets scriptText', () async {
      provider.updateScript('Isi');
      await provider.saveScript('X');
      await provider.loadLibrary();
      provider.updateScript('Lain');
      provider.loadScript(provider.savedScripts.first);
      expect(provider.scriptText, 'Isi');
    });

    test('saveScript rejects empty name', () async {
      provider.updateScript('Isi');
      await provider.saveScript('   ');
      expect(provider.savedScripts, isEmpty);
      expect(provider.feedbackMessage, contains('Nama'));
    });

    test('importScriptFromPath handles missing file', () async {
      await provider.importScriptFromPath('${tempDir.path}/missing.txt');
      expect(provider.scriptText, isEmpty);
      expect(provider.feedbackMessage, contains('Gagal membaca berkas'));
      expect(provider.isLoadingFile, isFalse);
    });

    test('importScriptFromPath loads a valid txt', () async {
      final file = File('${tempDir.path}/script.txt');
      await file.writeAsString('Baris pertama\nBaris kedua');
      await provider.importScriptFromPath(file.path);
      expect(provider.scriptText, contains('Baris pertama'));
      expect(provider.feedbackMessage, isNull);
    });

    test('saveScript leaves no temp file and valid json', () async {
      provider.updateScript('Halo');
      await provider.saveScript('Naskah');
      final library = File('${tempDir.path}/scripts_library.json');
      expect(File('${library.path}.tmp').existsSync(), isFalse);
      expect(
        jsonDecode(await library.readAsString()),
        isA<Map<String, dynamic>>(),
      );
    });

    test('loadLibrary preserves corrupt library file and surfaces error', () async {
      final library = File('${tempDir.path}/scripts_library.json');
      await library.writeAsString('{ not valid json }');

      await provider.loadLibrary();

      expect(provider.savedScripts, isEmpty);
      expect(provider.feedbackMessage, isNotNull);
      expect(provider.feedbackMessage, contains('Gagal memuat library'));
      // File should still exist (not overwritten)
      expect(await library.exists(), isTrue);
      expect(await library.readAsString(), '{ not valid json }');
    });

    test('saveScript refuses to overwrite corrupt library file', () async {
      final library = File('${tempDir.path}/scripts_library.json');
      await library.writeAsString('{ not valid json }');

      provider.updateScript('Naskah baru');
      final saved = await provider.saveScript('Baru');

      expect(saved, isFalse);
      expect(provider.feedbackMessage, contains('Gagal memuat library'));
      // Corrupt file must remain untouched
      expect(await library.exists(), isTrue);
      expect(await library.readAsString(), '{ not valid json }');
    });

    test('deleteScript refuses to overwrite corrupt library file', () async {
      final library = File('${tempDir.path}/scripts_library.json');
      await library.writeAsString('{ not valid json }');

      await provider.deleteScript('ApaSaja');

      expect(provider.feedbackMessage, contains('Gagal memuat library'));
      expect(await library.exists(), isTrue);
      expect(await library.readAsString(), '{ not valid json }');
    });

    test('loadLibrary with valid JSON works normally', () async {
      final library = File('${tempDir.path}/scripts_library.json');
      await library.writeAsString(
        jsonEncode({'scripts': [{'name': 'Test', 'text': 'Isi'}]}),
      );

      await provider.loadLibrary();

      expect(provider.savedScripts.length, 1);
      expect(provider.savedScripts.first.name, 'Test');
      expect(provider.savedScripts.first.text, 'Isi');
      expect(provider.feedbackMessage, isNull);
    });

    test('saveScript overwrite gives feedback', () async {
      provider.updateScript('Versi 1');
      await provider.saveScript('Naskah');
      provider.clearFeedback();

      provider.updateScript('Versi 2');
      await provider.saveScript('Naskah');

      expect(provider.feedbackMessage, contains('ditimpa'));
    });

    test('deleteScript gives feedback', () async {
      provider.updateScript('A');
      await provider.saveScript('Satu');
      provider.clearFeedback();

      await provider.deleteScript('Satu');

      expect(provider.feedbackMessage, contains('dihapus'));
    });
  });

  group('PrompterProvider overlay error handling', () {
    test('startOverlay catches PlatformException and keeps state safe', () async {
      final service = FakeOverlayService(
        throwOnStart: PlatformException(code: 'NO_PERMISSION', message: 'denied'),
      );
      final provider = PrompterProvider(overlayService: service);
      provider.updateScript('Halo');

      await provider.startOverlay();

      expect(provider.isOverlayActive, isFalse);
      expect(provider.feedbackMessage, isNotNull);
      expect(provider.feedbackMessage, isNot(contains('belum aktif')));
    });

    test('startOverlay catches generic exception and keeps state safe', () async {
      final service = FakeOverlayService(throwOnStart: Exception('boom'));
      final provider = PrompterProvider(overlayService: service);
      provider.updateScript('Halo');

      await provider.startOverlay();

      expect(provider.isOverlayActive, isFalse);
      expect(provider.feedbackMessage, contains('Gagal'));
    });

    test('updateOverlayScript catches error and does not claim success', () async {
      final service = FakeOverlayService(
        startResult: true,
        throwOnUpdate: PlatformException(code: 'ERR', message: 'fail'),
      );
      final provider = PrompterProvider(overlayService: service);
      provider.updateScript('Halo');
      await provider.startOverlay();
      expect(provider.isOverlayActive, isTrue);

      provider.clearFeedback();
      await provider.updateOverlayScript();

      expect(provider.isOverlayActive, isTrue);
      expect(provider.feedbackMessage, isNot('Naskah overlay diperbarui.'));
      expect(provider.feedbackMessage, isNotNull);
    });

    test('stopOverlay catches error and keeps state safe', () async {
      final service = FakeOverlayService(
        startResult: true,
        throwOnStop: PlatformException(code: 'ERR', message: 'fail'),
      );
      final provider = PrompterProvider(overlayService: service);
      provider.updateScript('Halo');
      await provider.startOverlay();
      expect(provider.isOverlayActive, isTrue);

      await provider.stopOverlay();

      expect(provider.isOverlayActive, isFalse);
      expect(provider.feedbackMessage, isNotNull);
    });
  });
}

class FakeOverlayService extends OverlayService {
  FakeOverlayService({
    this.startResult = true,
    this.throwOnStart,
    this.throwOnUpdate,
    this.throwOnStop,
  });

  final bool startResult;
  final Object? throwOnStart;
  final Object? throwOnUpdate;
  final Object? throwOnStop;

  @override
  Future<bool> startOverlay(String script) async {
    final err = throwOnStart;
    if (err != null) throw err;
    return startResult;
  }

  @override
  Future<void> updateScript(String script) async {
    final err = throwOnUpdate;
    if (err != null) throw err;
  }

  @override
  Future<void> stopOverlay() async {
    final err = throwOnStop;
    if (err != null) throw err;
  }

  @override
  Future<bool> hasManageExternalStorage() async => false;

  @override
  Future<void> requestManageExternalStorage() async {}

  @override
  Future<String?> getAppFilesDirPath() async => null;
}
