import 'dart:convert';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import '../service/overlay_service.dart';
import '../service/script_file_parser.dart';

class ScriptEntry {
  const ScriptEntry({required this.name, required this.text});

  final String name;
  final String text;

  Map<String, dynamic> toJson() => {'name': name, 'text': text};

  static ScriptEntry fromJson(Map<String, dynamic> json) {
    return ScriptEntry(
      name: (json['name'] as String?) ?? '',
      text: (json['text'] as String?) ?? '',
    );
  }
}

class PrompterProvider extends ChangeNotifier {
  PrompterProvider({
    OverlayService? overlayService,
    Future<String?> Function()? getFilesDirPath,
  }) : _overlayService = overlayService ?? OverlayService(),
       // ignore: prefer_initializing_formals
       _getFilesDirPath = getFilesDirPath;

  final OverlayService _overlayService;
  final Future<String?> Function()? _getFilesDirPath;

  String _scriptText = '';
  bool _isLoadingFile = false;
  bool _isOverlayActive = false;
  String? _feedbackMessage;
  List<ScriptEntry> _savedScripts = const [];
  bool _libraryLoadFailed = false;

  String get scriptText => _scriptText;
  bool get isLoadingFile => _isLoadingFile;
  bool get isOverlayActive => _isOverlayActive;
  String? get feedbackMessage => _feedbackMessage;
  List<ScriptEntry> get savedScripts => List.unmodifiable(_savedScripts);

  void updateScript(String value) {
    _scriptText = value;
    notifyListeners();
  }

  void clearFeedback() {
    _feedbackMessage = null;
  }

  Future<void> importScriptFromBytes(String filename, Uint8List bytes) async {
    _isLoadingFile = true;
    notifyListeners();
    try {
      _scriptText = extractTextFromFileBytes(filename, bytes);
    } on FormatException catch (e) {
      _feedbackMessage = e.message;
    } catch (e) {
      _feedbackMessage = 'Gagal membaca berkas: $e';
    } finally {
      _isLoadingFile = false;
      notifyListeners();
    }
  }

  Future<void> importScriptFromPath(String filePath) async {
    final file = File(filePath);
    final filename = file.uri.pathSegments.isNotEmpty
        ? file.uri.pathSegments.last
        : filePath;
    try {
      final bytes = await file.readAsBytes();
      await importScriptFromBytes(filename, bytes);
    } catch (e) {
      _feedbackMessage = 'Gagal membaca berkas: $e';
      notifyListeners();
    }
  }

  Future<void> startOverlay() async {
    if (_scriptText.trim().isEmpty) {
      _feedbackMessage = 'Naskah masih kosong.';
      notifyListeners();
      return;
    }

    try {
      final started = await _overlayService.startOverlay(_scriptText);
      if (!started) {
        _feedbackMessage =
            'Izin overlay belum aktif. Silakan aktifkan terlebih dahulu.';
        notifyListeners();
        return;
      }

      _isOverlayActive = true;
      notifyListeners();
    } on PlatformException catch (e) {
      _isOverlayActive = false;
      _feedbackMessage = e.message ?? 'Gagal memulai overlay.';
      notifyListeners();
    } catch (e) {
      _isOverlayActive = false;
      _feedbackMessage = 'Gagal memulai overlay: $e';
      notifyListeners();
    }
  }

  Future<void> updateOverlayScript() async {
    if (!_isOverlayActive) {
      _feedbackMessage = 'Overlay belum aktif.';
      notifyListeners();
      return;
    }
    if (_scriptText.trim().isEmpty) {
      _feedbackMessage = 'Naskah masih kosong.';
      notifyListeners();
      return;
    }
    try {
      await _overlayService.updateScript(_scriptText);
      _feedbackMessage = 'Naskah overlay diperbarui.';
      notifyListeners();
    } on PlatformException catch (e) {
      _feedbackMessage = e.message ?? 'Gagal memperbarui naskah overlay.';
      notifyListeners();
    } catch (e) {
      _feedbackMessage = 'Gagal memperbarui naskah overlay: $e';
      notifyListeners();
    }
  }

  Future<void> stopOverlay() async {
    try {
      await _overlayService.stopOverlay();
      _isOverlayActive = false;
      notifyListeners();
    } on PlatformException catch (e) {
      _isOverlayActive = false;
      _feedbackMessage = e.message ?? 'Gagal menutup overlay.';
      notifyListeners();
    } catch (e) {
      _isOverlayActive = false;
      _feedbackMessage = 'Gagal menutup overlay: $e';
      notifyListeners();
    }
  }

  Future<bool> hasManageExternalStorage() {
    return _overlayService.hasManageExternalStorage();
  }

  Future<void> requestManageExternalStorage() {
    return _overlayService.requestManageExternalStorage();
  }

  Future<void> loadLibrary() async {
    final file = await _libraryFile();
    if (file == null || !await file.exists()) {
      _savedScripts = const [];
      _libraryLoadFailed = false;
      notifyListeners();
      return;
    }
    try {
      final raw = await file.readAsString();
      final decoded = jsonDecode(raw);
      if (decoded is! Map<String, dynamic>) {
        _savedScripts = const [];
        _libraryLoadFailed = true;
        _feedbackMessage = 'Gagal memuat library: format tidak valid.';
      } else {
        final list = decoded['scripts'];
        if (list is! List) {
          _savedScripts = const [];
          _libraryLoadFailed = true;
          _feedbackMessage = 'Gagal memuat library: format tidak valid.';
        } else {
          _savedScripts = list
              .whereType<Map>()
              .map((e) => ScriptEntry.fromJson(Map<String, dynamic>.from(e)))
              .where((e) => e.name.trim().isNotEmpty)
              .toList();
          _libraryLoadFailed = false;
          _feedbackMessage = null; // Clear error on success
        }
      }
    } catch (e) {
      // Preserve corrupt file, don't overwrite. Surface error to user.
      _savedScripts = const [];
      _libraryLoadFailed = true;
      _feedbackMessage = 'Gagal memuat library: $e';
    }
    notifyListeners();
  }

  Future<bool> saveScript(String name) async {
    final trimmed = name.trim();
    if (trimmed.isEmpty) {
      _feedbackMessage = 'Nama naskah tidak boleh kosong.';
      notifyListeners();
      return false;
    }
    if (_scriptText.trim().isEmpty) {
      _feedbackMessage = 'Naskah masih kosong.';
      notifyListeners();
      return false;
    }
    try {
      await loadLibrary();
      if (_libraryLoadFailed) {
        notifyListeners();
        return false;
      }
      final existed = _savedScripts.any((e) => e.name == trimmed);
      final updated = [..._savedScripts.where((e) => e.name != trimmed)];
      updated.insert(0, ScriptEntry(name: trimmed, text: _scriptText));
      _savedScripts = updated;
      await _persistLibrary();
      _feedbackMessage = existed ? 'Naskah ditimpa.' : 'Naskah disimpan.';
      notifyListeners();
      return true;
    } catch (e) {
      _feedbackMessage = 'Gagal menyimpan naskah: $e';
      notifyListeners();
      return false;
    }
  }

  Future<void> deleteScript(String name) async {
    await loadLibrary();
    if (_libraryLoadFailed) {
      notifyListeners();
      return;
    }
    final before = _savedScripts.length;
    _savedScripts = _savedScripts.where((e) => e.name != name).toList();
    await _persistLibrary();
    if (_savedScripts.length < before) {
      _feedbackMessage = 'Naskah dihapus.';
    } else {
      _feedbackMessage = 'Naskah tidak ditemukan.';
    }
    notifyListeners();
  }

  void loadScript(ScriptEntry entry) {
    _scriptText = entry.text;
    notifyListeners();
  }

  Future<File?> _libraryFile() async {
    final dirPath = _getFilesDirPath != null
        ? await _getFilesDirPath()
        : await _overlayService.getAppFilesDirPath();
    if (dirPath == null || dirPath.isEmpty) return null;
    return File('$dirPath/scripts_library.json');
  }

  Future<void> _persistLibrary() async {
    final file = await _libraryFile();
    if (file == null) return;
    final payload = jsonEncode({
      'scripts': _savedScripts.map((e) => e.toJson()).toList(),
    });
    final temp = File('${file.path}.tmp');
    await temp.writeAsString(payload, flush: true);
    await temp.rename(file.path);
  }
}
