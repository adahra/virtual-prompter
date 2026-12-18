import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';

void main() {
  runApp(const MyApp());
}

class MyApp extends StatelessWidget {
  const MyApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Virtual Prompter',
      theme: ThemeData.dark().copyWith(
        colorScheme: ColorScheme.fromSeed(
          seedColor: Colors.teal,
          brightness: Brightness.dark,
        ),
      ),
      home: const PrompterHomePage(),
    );
  }
}

class PrompterHomePage extends StatefulWidget {
  const PrompterHomePage({super.key});

  @override
  State<PrompterHomePage> createState() => _PrompterHomePageState();
}

class _PrompterHomePageState extends State<PrompterHomePage> {
  static const MethodChannel _channel =
      MethodChannel('com.tovi.adahra.virtual_prompter/overlay');

  final TextEditingController _scriptController = TextEditingController();

  @override
  void dispose() {
    _scriptController.dispose();
    super.dispose();
  }

  Future<void> _startOverlay() async {
    final messenger = ScaffoldMessenger.of(context);
    try {
      final hasPermission =
          await _channel.invokeMethod<bool>('hasPermission') ?? false;
      if (!hasPermission) {
        await _channel.invokeMethod<void>('requestPermission');
        messenger.showSnackBar(
          const SnackBar(
            content: Text(
              'Izin overlay belum aktif. Aktifkan izin, lalu tekan Mulai lagi.',
            ),
          ),
        );
        return;
      }

      await _channel.invokeMethod<void>('startOverlay', {
        'script': _scriptController.text,
      });
    } on PlatformException catch (e) {
      messenger.showSnackBar(
        SnackBar(
          content: Text('Gagal memulai overlay: ${e.message ?? e.code}'),
        ),
      );
    }
  }

  Future<void> _stopOverlay() async {
    final messenger = ScaffoldMessenger.of(context);
    try {
      await _channel.invokeMethod<void>('stopOverlay');
    } on PlatformException catch (e) {
      messenger.showSnackBar(
        SnackBar(
          content: Text('Gagal menutup overlay: ${e.message ?? e.code}'),
        ),
      );
    }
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
