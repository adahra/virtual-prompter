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
  if (bytes.isEmpty) return '';

  // Detect BOM and decode accordingly.
  if (bytes.length >= 3 && bytes[0] == 0xEF && bytes[1] == 0xBB && bytes[2] == 0xBF) {
    // UTF-8 BOM
    return utf8.decode(bytes.sublist(3), allowMalformed: true);
  }
  if (bytes.length >= 2 && bytes[0] == 0xFF && bytes[1] == 0xFE) {
    // UTF-16 LE BOM
    return _decodeUtf16Le(bytes.sublist(2));
  }
  if (bytes.length >= 2 && bytes[0] == 0xFE && bytes[1] == 0xFF) {
    // UTF-16 BE BOM
    return _decodeUtf16Be(bytes.sublist(2));
  }

  // No BOM: try UTF-8 strictly (no latin1 fallback).
  try {
    return utf8.decode(bytes, allowMalformed: false);
  } on FormatException {
    // If strict UTF-8 fails, it's likely not UTF-8. Throw clear error.
    throw const FormatException(
      'Berkas teks bukan UTF-8 valid. Simpan sebagai UTF-8 (tanpa BOM) atau UTF-16 dengan BOM.',
    );
  }
}

/// Decodes UTF-16 little-endian bytes (no BOM) to a String.
String _decodeUtf16Le(Uint8List bytes) {
  final chars = <int>[];
  for (var i = 0; i + 1 < bytes.length; i += 2) {
    chars.add(bytes[i] | (bytes[i + 1] << 8));
  }
  return String.fromCharCodes(chars);
}

/// Decodes UTF-16 big-endian bytes (no BOM) to a String.
String _decodeUtf16Be(Uint8List bytes) {
  final chars = <int>[];
  for (var i = 0; i + 1 < bytes.length; i += 2) {
    chars.add((bytes[i] << 8) | bytes[i + 1]);
  }
  return String.fromCharCodes(chars);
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
