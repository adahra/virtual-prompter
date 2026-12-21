import 'dart:io';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';
import 'package:provider/provider.dart';
import 'package:virtual_prompter/main.dart';
import 'package:virtual_prompter/src/provider/prompter_provider.dart';

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  const packageName = 'com.tovi.adahra.virtual_prompter';
  const adbExecutable = String.fromEnvironment(
    'ADB_PATH',
    defaultValue: 'adb',
  );

  Future<void> setOverlayPermission(bool grant) async {
    final mode = grant ? 'allow' : 'ignore';
    await Process.run(
      adbExecutable,
      ['shell', 'appops', 'set', packageName, 'SYSTEM_ALERT_WINDOW', mode],
    );
  }

  testWidgets('Menampilkan peringatan saat izin overlay ditolak', (tester) async {
    await setOverlayPermission(false);

    await tester.pumpWidget(
      ChangeNotifierProvider(
        create: (_) => PrompterProvider(),
        child: const VirtualPrompterApp(),
      ),
    );
    await tester.pumpAndSettle();

    await tester.enterText(find.byType(TextField), 'Contoh naskah pengujian');
    await tester.tap(find.text('Mulai'));
    await tester.pumpAndSettle();

    expect(find.textContaining('Izin overlay belum aktif'), findsOneWidget);
  });
}

