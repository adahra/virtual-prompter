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
    await tester.pumpWidget(
      ChangeNotifierProvider(
        create: (_) => PrompterProvider(),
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
    await tester.pumpAndSettle();

    expect(find.byType(AlertDialog), findsNothing);
    expect(find.textContaining('Naskah disimpan'), findsOneWidget);
  });
}
