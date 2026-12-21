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
}
