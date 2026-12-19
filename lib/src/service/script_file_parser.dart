import 'dart:convert';
import 'dart:typed_data';

import 'package:docx_to_text/docx_to_text.dart';
import 'package:syncfusion_flutter_pdf/pdf.dart';

/// Extracts plain text from a script file.
/// Supported: .txt, .docx, .pdf. Throws [FormatException] for unsupported formats.
String extractTextFromFileBytes(String filename, Uint8List bytes) {
  final ext = _extension(filename);
  switch (ext) {
    case 'txt':
      return _decodeTxt(bytes);
    case 'docx':
      return _decodeDocx(bytes);
    case 'pdf':
      return _decodePdf(bytes);
    case 'doc':
      throw const FormatException(
        'Format .doc (Word lama) tidak didukung. Gunakan .txt, .docx, atau .pdf.',
      );
    default:
      throw FormatException(
        'Format .$ext tidak didukung. Gunakan .txt, .docx, atau .pdf.',
      );
  }
}

String _extension(String filename) {
  final dot = filename.lastIndexOf('.');
  if (dot < 0 || dot == filename.length - 1) return '';
  return filename.substring(dot + 1).toLowerCase();
}

String _decodeTxt(Uint8List bytes) {
  try {
    return utf8.decode(bytes, allowMalformed: true);
  } catch (_) {
    return latin1.decode(bytes, allowInvalid: true);
  }
}

String _decodeDocx(Uint8List bytes) {
  final text = docxToText(bytes);
  return text.trim();
}

String _decodePdf(Uint8List bytes) {
  final document = PdfDocument(inputBytes: bytes);
  try {
    final text = PdfTextExtractor(document).extractText();
    return text.trim();
  } finally {
    document.dispose();
  }
}
