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

    test('reads txt with UTF-8 BOM', () {
      final bom = Uint8List.fromList([0xEF, 0xBB, 0xBF]);
      final text = Uint8List.fromList(utf8.encode('Halo\nDunia'));
      final bytes = Uint8List.fromList([...bom, ...text]);
      expect(extractTextFromFileBytes('script.txt', bytes), 'Halo\nDunia');
    });

    test('reads txt with UTF-16 LE BOM', () {
      // 'H'=0x0048, 'a'=0x0061, 'l'=0x006c, 'o'=0x006f in LE: 48 00 61 00 6c 00 6f 00
      final bom = Uint8List.fromList([0xFF, 0xFE]);
      final text = Uint8List.fromList([0x48, 0x00, 0x61, 0x00, 0x6c, 0x00, 0x6f, 0x00]);
      final bytes = Uint8List.fromList([...bom, ...text]);
      expect(extractTextFromFileBytes('script.txt', bytes), 'Halo');
    });

    test('reads txt with UTF-16 BE BOM', () {
      // 'H'=0x0048, 'a'=0x0061, 'l'=0x006c, 'o'=0x006f in BE: 00 48 00 61 00 6c 00 6f
      final bom = Uint8List.fromList([0xFE, 0xFF]);
      final text = Uint8List.fromList([0x00, 0x48, 0x00, 0x61, 0x00, 0x6c, 0x00, 0x6f]);
      final bytes = Uint8List.fromList([...bom, ...text]);
      expect(extractTextFromFileBytes('script.txt', bytes), 'Halo');
    });

    test('invalid UTF-8 without BOM throws FormatException', () {
      // Lone continuation byte (0x80) - definitely invalid UTF-8
      final bytes = Uint8List.fromList([0x80]);
      expect(
        () => extractTextFromFileBytes('script.txt', bytes),
        throwsA(isA<FormatException>()),
      );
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
