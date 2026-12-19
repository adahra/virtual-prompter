import 'dart:convert';
import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_prompter/src/service/script_file_parser.dart';

void main() {
  group('extractTextFromFileBytes', () {
    test('reads txt as utf8', () {
      final bytes = Uint8List.fromList(utf8.encode('Halo\nDunia'));
      expect(extractTextFromFileBytes('script.txt', bytes), 'Halo\nDunia');
    });

    test('rejects unsupported extension', () {
      expect(
        () => extractTextFromFileBytes('script.doc', Uint8List(0)),
        throwsA(isA<FormatException>()),
      );
    });

    test('rejects unknown extension', () {
      expect(
        () => extractTextFromFileBytes('script.png', Uint8List(0)),
        throwsA(isA<FormatException>()),
      );
    });
  });
}
