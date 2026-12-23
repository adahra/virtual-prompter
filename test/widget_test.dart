import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import 'package:virtual_prompter/main.dart';
import 'package:virtual_prompter/src/provider/prompter_provider.dart';

void main() {
  testWidgets('Prompter UI renders input and control buttons', (WidgetTester tester) async {
    await tester.pumpWidget(
      ChangeNotifierProvider(
        create: (_) => PrompterProvider(),
        child: const VirtualPrompterApp(),
      ),
    );

    expect(find.text('Mulai'), findsOneWidget);
    expect(find.text('Pilih berkas'), findsOneWidget);
    expect(find.text('Perbarui'), findsOneWidget);
    expect(find.text('Simpan'), findsOneWidget);
    expect(find.text('Pustaka'), findsOneWidget);
    expect(find.text('Tutup'), findsOneWidget);
    expect(find.byType(TextField), findsOneWidget);
  });

  testWidgets('Simpan naskah melalui dialog tidak melempar controller sudah dibuang', (WidgetTester tester) async {
    final provider = _FastSavePrompterProvider();
    await tester.pumpWidget(
      ChangeNotifierProvider<PrompterProvider>.value(
        value: provider,
        child: const VirtualPrompterApp(),
      ),
    );

    await tester.enterText(find.byType(TextField), 'Isi naskah');
    await tester.tap(find.text('Simpan'));
    await tester.pumpAndSettle();
    expect(find.byType(AlertDialog), findsOneWidget);

    await tester.enterText(
      find.descendant(
        of: find.byType(AlertDialog),
        matching: find.byType(TextField),
      ),
      'Saya',
    );
    await tester.tap(
      find.descendant(
        of: find.byType(AlertDialog),
        matching: find.text('Simpan'),
      ),
    );
    // Dialog close + snackbar: do not pumpAndSettle (snackbar duration is 1 day).
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 300));
    await tester.pump(const Duration(milliseconds: 300));

    expect(find.byType(AlertDialog), findsNothing);
    expect(find.textContaining('Naskah disimpan'), findsOneWidget);
  });

  testWidgets('Simpan gagal tidak menampilkan snackbar sukses', (WidgetTester tester) async {
    await tester.pumpWidget(
      ChangeNotifierProvider(
        create: (_) => PrompterProvider(),
        child: const VirtualPrompterApp(),
      ),
    );

    await tester.enterText(find.byType(TextField), 'Isi naskah');
    await tester.tap(find.text('Simpan'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 100));
    expect(find.byType(AlertDialog), findsOneWidget);

    // Leave name empty and tap save.
    await tester.tap(
      find.descendant(
        of: find.byType(AlertDialog),
        matching: find.text('Simpan'),
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 100));

    expect(find.textContaining('Naskah disimpan'), findsNothing);
    expect(find.textContaining('Nama naskah tidak boleh kosong'), findsOneWidget);
  });
}

class _FastSavePrompterProvider extends PrompterProvider {
  _FastSavePrompterProvider() : super(getFilesDirPath: () async => null);

  @override
  Future<bool> saveScript(String name) async {
    final trimmed = name.trim();
    if (trimmed.isEmpty) {
      updateScript(scriptText); // keep existing behavior no-op
      // Mirror validation: set feedback via real path by calling super? no, super does I/O.
      // Simulate validation failure.
      // ignore: invalid_use_of_visible_for_testing_member, invalid_use_of_protected_member
      return false;
    }
    // Simulate success without file I/O.
    // Directly expose feedback through a normal save path substitute.
    // Use updateScript to keep state; set message by calling a fake save on a real provider is not possible.
    // So just emulate: no-op.
    return true;
  }
}
