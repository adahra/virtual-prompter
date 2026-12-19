import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'package:virtual_prompter/main.dart';

void main() {
  testWidgets('Prompter UI renders input and control buttons', (WidgetTester tester) async {
    await tester.pumpWidget(const MyApp());

    expect(find.text('Mulai'), findsOneWidget);
    expect(find.text('Pilih berkas'), findsOneWidget);
    expect(find.text('Tutup'), findsOneWidget);
    expect(find.byType(TextField), findsOneWidget);
  });
}
