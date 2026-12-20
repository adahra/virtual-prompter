import 'dart:io';
import 'package:file_picker/file_picker.dart';
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../service/overlay_service.dart';
import '../service/script_file_parser.dart';

class PrompterHomePage extends StatefulWidget {
  const PrompterHomePage({super.key});

  @override
  State<PrompterHomePage> createState() => _PrompterHomePageState();
}

class _PrompterHomePageState extends State<PrompterHomePage> {
  final TextEditingController _controller = TextEditingController();
  final TextEditingController _pathController = TextEditingController();
  final OverlayService _overlayService = OverlayService();
  bool _loadingFile = false;

  @override
  void dispose() {
    _controller.dispose();
    _pathController.dispose();
    super.dispose();
  }

  Future<void> _start() async {
    final started = await _overlayService.startOverlay(_controller.text);
    if (!mounted) return;

    final message = started
        ? 'Overlay prompter dimulai.'
        : 'Izin overlay belum diberikan. Aktifkan dulu izin "Tampil di atas aplikasi lain".';
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(message)));
  }

  Future<void> _pickFile() async {
    setState(() => _loadingFile = true);
    try {
      // Step 1: Try custom file type picker (.txt, .docx, .pdf)
      final file = await _pickScriptFile();
      if (!mounted) return;
      if (file != null) {
        final Uint8List bytes = await file.readAsBytes();
        final text = extractTextFromFileBytes(file.name, bytes);
        _controller.text = text;
        _showMessage('Berkas dimuat: ${file.name}');
        return;
      }
    } catch (_) {
      // Falls through to step 3 if picker failed entirely
    }

    // Step 3 & 4: MANAGE_EXTERNAL_STORAGE fallback
    try {
      final hasManageExt = await _overlayService.hasManageExternalStorage();
      if (hasManageExt) {
        await _showPathInputDialog();
      } else {
        _showManageExternalStorageSnackBar();
      }
    } catch (e) {
      _showMessage('Gagal memeriksa izin akses berkas: \$e');
    } finally {
      if (mounted) setState(() => _loadingFile = false);
    }
  }

  Future<PlatformFile?> _pickScriptFile() async {
    try {
      return await FilePicker.pickFile(
        type: FileType.custom,
        allowedExtensions: const ['txt', 'docx', 'pdf'],
      );
    } catch (_) {
      // Fallback for devices without ACTION_OPEN_DOCUMENT handler
      return FilePicker.pickFile(type: FileType.any);
    }
  }

  void _showManageExternalStorageSnackBar() {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: const Text('Izinkan akses semua berkas?'),
        action: SnackBarAction(
          label: 'Izinkan',
          onPressed: () async {
            await _overlayService.requestManageExternalStorage();
          },
        ),
      ),
    );
  }

  Future<void> _showPathInputDialog() async {
    _pathController.clear();
    final result = await showDialog<String>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Masukkan path berkas:'),
        content: TextField(
          controller: _pathController,
          decoration: const InputDecoration(
            hintText: '/storage/emulated/0/Download/script.txt',
            border: OutlineInputBorder(),
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('Batal'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, _pathController.text),
            child: const Text('Buka'),
          ),
        ],
      ),
    );
    if (!mounted || result == null || result.isEmpty) return;
    await _loadFileByPath(result);
  }

  Future<void> _loadFileByPath(String path) async {
    try {
      final bytes = await File(path).readAsBytes();
      final name = path.split('/').last;
      final text = extractTextFromFileBytes(name, bytes);
      _controller.text = text;
      _showMessage('Berkas dimuat: $name');
    } on FormatException catch (e) {
      _showMessage(e.message);
    } catch (e) {
      _showMessage('Gagal membaca berkas: \$e');
    }
  }

  void _showMessage(String message) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(message)));
  }

  Future<void> _stop() async {
    await _overlayService.stopOverlay();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Virtual Prompter'),
      ),
      body: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text(
              'Tulis atau tempel skrip promter di bawah ini:',
              style: TextStyle(fontSize: 16),
            ),
            const SizedBox(height: 12),
            Expanded(
              child: TextField(
                controller: _controller,
                maxLines: null,
                expands: true,
                decoration: const InputDecoration(
                  border: OutlineInputBorder(),
                  hintText: 'Masukkan skrip promter...',
                  alignLabelWithHint: true,
                ),
              ),
            ),
            const SizedBox(height: 12),
            Wrap(
              spacing: 12,
              runSpacing: 8,
              children: [
                OutlinedButton.icon(
                  onPressed: _loadingFile ? null : _pickFile,
                  icon: _loadingFile
                      ? const SizedBox(
                          width: 16,
                          height: 16,
                          child: CircularProgressIndicator(strokeWidth: 2),
                        )
                      : const Icon(Icons.folder_open),
                  label: const Text('Pilih berkas'),
                ),
                FilledButton(
                  onPressed: _start,
                  child: const Text('Mulai'),
                ),
                OutlinedButton(
                  onPressed: _stop,
                  child: const Text('Tutup'),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
