import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:virtual_prompter/main.dart' as app;

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  const Duration longTimeout = Duration(seconds: 30);
  const String packageName = 'com.tovi.adahra.virtual_prompter';

  Future<void> runAdb(List<String> args) async {
    await Process.run('sh', [
      '-c',
      '/home/tovi/Apps/scrcpy/adb ${args.join(' ')}',
    ]);
    await Future.delayed(const Duration(milliseconds: 500));
  }

  Future<void> revokeOverlayPermission() async {
    await runAdb([
      'shell',
      'appops',
      'set',
      packageName,
      'SYSTEM_ALERT_WINDOW',
      'deny',
    ]);
  }

  Future<void> grantOverlayPermission() async {
    await runAdb([
      'shell',
      'appops',
      'set',
      packageName,
      'SYSTEM_ALERT_WINDOW',
      'allow',
    ]);
  }

  group('Virtual Prompter Overlay Integration', () {
    testWidgets('App launches and UI renders correctly',
        (WidgetTester tester) async {
      await tester.pumpWidget(const app.MyApp());
      await tester.pump(const Duration(milliseconds: 100));

      expect(find.text('Mulai (Layar Kanan)'), findsOneWidget);
      expect(find.text('Tutup'), findsOneWidget);
      expect(find.byType(TextField), findsOneWidget);
    }, timeout: Timeout(longTimeout));

    testWidgets('Script input and start button is tappable',
        (WidgetTester tester) async {
      await tester.pumpWidget(const app.MyApp());
      await tester.pump(const Duration(milliseconds: 100));

      await tester.enterText(find.byType(TextField),
          'Test naskah teleprompter\nBaris kedua\nBaris ketiga');
      await tester.pump(const Duration(milliseconds: 100));

      // Verify button exists and is tappable, but DON'T tap it
      // (tapping triggers moveTaskToBack which backgrounds the app
      // and breaks subsequent tests in the same integration_test run)
      final startButton = find.text('Mulai (Layar Kanan)');
      expect(startButton, findsOneWidget);
      await tester.ensureVisible(startButton);
    }, timeout: Timeout(longTimeout));

    testWidgets('Shows SnackBar when overlay permission denied',
        (WidgetTester tester) async {
      await revokeOverlayPermission();

      await tester.pumpWidget(const app.MyApp());
      await tester.pump(const Duration(milliseconds: 100));

      await tester.tap(find.text('Mulai (Layar Kanan)'));
      await tester.pump(const Duration(milliseconds: 3000));

      final snackBarFinder = find.descendant(
        of: find.byType(SnackBar),
        matching: find.textContaining('Izin overlay belum aktif'),
      );
      expect(snackBarFinder, findsOneWidget);

      await grantOverlayPermission();
    }, timeout: Timeout(longTimeout));
  });
}