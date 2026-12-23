import 'package:file_picker/file_picker.dart';
import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';
import '../provider/prompter_provider.dart';

class PrompterHomePage extends StatefulWidget {
  const PrompterHomePage({super.key});

  @override
  State<PrompterHomePage> createState() => _PrompterHomePageState();
}

class _PrompterHomePageState extends State<PrompterHomePage> {
  late final TextEditingController _controller;

  @override
  void initState() {
    super.initState();
    _controller = TextEditingController();
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  Future<void> _pickFile() async {
    final files = await FilePicker.pickFiles(
      type: FileType.custom,
      allowedExtensions: ['txt', 'docx', 'pdf'],
    );
    if (files.isEmpty || !mounted) return;
    final picked = files.single;

    final provider = context.read<PrompterProvider>();
    final bytes = await picked.readAsBytes();
    await provider.importScriptFromBytes(picked.name, bytes);
    if (!mounted) return;
    _controller.text = provider.scriptText;
  }

  Future<void> _saveScript() async {
    final provider = context.read<PrompterProvider>();
    var currentName = '';
    final name = await showDialog<String>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Simpan naskah'),
        content: TextField(
          autofocus: true,
          decoration: const InputDecoration(hintText: 'Nama naskah'),
          onChanged: (value) => currentName = value,
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('Batal'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, currentName),
            child: const Text('Simpan'),
          ),
        ],
      ),
    );
    if (name == null) return;
    final saved = await provider.saveScript(name);
    if (!mounted) return;
    final message = saved
        ? (provider.feedbackMessage ?? 'Naskah disimpan.')
        : (provider.feedbackMessage ?? 'Gagal menyimpan naskah.');
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(message),
        duration: const Duration(days: 1),
      ),
    );
  }

  Future<void> _openLibrary() async {
    final provider = context.read<PrompterProvider>();
    await provider.loadLibrary();
    if (!mounted) return;
    await showDialog<void>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Pustaka naskah'),
        content: SizedBox(
          width: double.maxFinite,
          child: Consumer<PrompterProvider>(
            builder: (context, p, _) {
              if (p.savedScripts.isEmpty) {
                return const Text('Belum ada naskah tersimpan.');
              }
              return ListView.builder(
                shrinkWrap: true,
                itemCount: p.savedScripts.length,
                itemBuilder: (context, i) {
                  final entry = p.savedScripts[i];
                  return ListTile(
                    title: Text(entry.name),
                    onTap: () {
                      p.loadScript(entry);
                      _controller.text = entry.text;
                      Navigator.pop(context);
                    },
                    trailing: IconButton(
                      icon: const Icon(Icons.delete),
                      onPressed: () => p.deleteScript(entry.name),
                    ),
                  );
                },
              );
            },
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('Tutup'),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final provider = context.watch<PrompterProvider>();

    // Feedback shown directly in save/load actions; build simply passes.

    return Scaffold(
      appBar: AppBar(title: const Text('Virtual Prompter')),
      body: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          children: [
            Expanded(
              child: TextField(
                controller: _controller,
                maxLines: null,
                expands: true,
                textAlignVertical: TextAlignVertical.top,
                decoration: const InputDecoration(
                  hintText: 'Tulis atau tempel naskah di sini...',
                  border: OutlineInputBorder(),
                ),
                onChanged: provider.updateScript,
              ),
            ),
            const SizedBox(height: 12),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                OutlinedButton.icon(
                  onPressed: provider.isLoadingFile ? null : _pickFile,
                  icon: const Icon(Icons.folder_open),
                  label: const Text('Pilih berkas'),
                ),
                OutlinedButton(
                  onPressed: _saveScript,
                  child: const Text('Simpan'),
                ),
                OutlinedButton(
                  onPressed: _openLibrary,
                  child: const Text('Pustaka'),
                ),
                FilledButton.tonal(
                  onPressed: provider.isOverlayActive
                      ? provider.updateOverlayScript
                      : null,
                  child: const Text('Perbarui'),
                ),
                FilledButton(
                  onPressed: provider.startOverlay,
                  child: const Text('Mulai'),
                ),
                ElevatedButton(
                  onPressed: provider.stopOverlay,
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
