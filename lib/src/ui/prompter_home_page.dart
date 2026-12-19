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
  final OverlayService _overlayService = OverlayService();
  bool _loadingFile = false;

  @override
  void dispose() {
    _controller.dispose();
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
      final file = await _pickScriptFile();
      if (!mounted || file == null) return;

      final Uint8List bytes = await file.readAsBytes();
      final text = extractTextFromFileBytes(file.name, bytes);
      _controller.text = text;
      _showMessage('Berkas dimuat: ${file.name}');
    } on FormatException catch (e) {
      _showMessage(e.message);
    } on PlatformException catch (e) {
      _showMessage('Gagal memilih berkas: ${e.message ?? e.code}');
    } catch (e) {
      _showMessage('Gagal membaca berkas: $e');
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
    } catch (e) {
      // Fallback for devices without ACTION_OPEN_DOCUMENT handler
      // (ActivityNotFoundException, PlatformException, or any error).
      // User cancel returns null, not an exception.
      return FilePicker.pickFile(type: FileType.any);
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
