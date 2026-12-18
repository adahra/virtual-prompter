import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import '../service/overlay_service.dart';

class PrompterHomePage extends StatefulWidget {
  const PrompterHomePage({super.key});

  @override
  State<PrompterHomePage> createState() => _PrompterHomePageState();
}

class _PrompterHomePageState extends State<PrompterHomePage> {
  final _overlayService = OverlayService();
  final _scriptController = TextEditingController();

  @override
  void dispose() {
    _scriptController.dispose();
    super.dispose();
  }

  Future<void> _startOverlay() async {
    final messenger = ScaffoldMessenger.of(context);
    try {
      final started = await _overlayService.startOverlay(_scriptController.text);
      if (!started && mounted) {
        messenger.showSnackBar(
          const SnackBar(
            content: Text(
              'Izin overlay belum aktif. Aktifkan izin, lalu tekan Mulai lagi.',
            ),
          ),
        );
      }
    } on PlatformException catch (e) {
      if (mounted) {
        messenger.showSnackBar(
          SnackBar(
            content: Text(
              'Gagal memulai overlay: ${e.message ?? e.code}',
            ),
          ),
        );
      }
    }
  }

  Future<void> _stopOverlay() async {
    final messenger = ScaffoldMessenger.of(context);
    try {
      await _overlayService.stopOverlay();
    } on PlatformException catch (e) {
      if (mounted) {
        messenger.showSnackBar(
          SnackBar(
            content: Text('Gagal menutup overlay: ${e.message ?? e.code}'),
          ),
        );
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Virtual Prompter')),
      body: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            const Text(
              'Tempel naskah, lalu tampilkan prompter di sisi kanan layar.',
            ),
            const SizedBox(height: 12),
            Expanded(
              child: TextField(
                controller: _scriptController,
                maxLines: null,
                expands: true,
                textAlignVertical: TextAlignVertical.top,
                decoration: const InputDecoration(
                  hintText: 'Tempel naskah di sini...',
                  border: OutlineInputBorder(),
                ),
              ),
            ),
            const SizedBox(height: 12),
            ElevatedButton(
              onPressed: _startOverlay,
              child: const Text('Mulai (Layar Kanan)'),
            ),
            const SizedBox(height: 8),
            OutlinedButton(
              onPressed: _stopOverlay,
              child: const Text('Tutup'),
            ),
          ],
        ),
      ),
    );
  }
}