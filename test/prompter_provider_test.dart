import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_prompter/src/provider/prompter_provider.dart';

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
  });
}
