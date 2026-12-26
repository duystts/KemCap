/// Loại lối vào phòng học từ `POST /api/v1/sessions/{id}/join`.
enum JoinKind {
  external,
  embedded;

  static JoinKind fromApi(String? raw) {
    return switch (raw?.trim().toUpperCase()) {
      'EXTERNAL' => JoinKind.external,
      'EMBEDDED' => JoinKind.embedded,
      _ => throw FormatException('Invalid JoinKind: $raw'),
    };
  }

  String toApi() {
    return switch (this) {
      JoinKind.external => 'EXTERNAL',
      JoinKind.embedded => 'EMBEDDED',
    };
  }
}

/// Dữ liệu lối vào phòng học trực tuyến (`VideoRoomProvider.JoinInfo`).
class JoinInfoDto {
  const JoinInfoDto({
    required this.kind,
    this.url,
    this.serverUrl,
    this.token,
    this.roomName,
  });

  final JoinKind kind;
  final String? url;
  final String? serverUrl;
  final String? token;
  final String? roomName;

  /// Kiểm tra phòng thủ URL phòng họp ngoài chỉ chấp nhận `https://` có host (NFR-SEC-15).
  bool get hasSafeExternalUrl {
    final raw = url?.trim();
    if (raw == null || raw.isEmpty || RegExp(r'\s').hasMatch(raw)) return false;
    final uri = Uri.tryParse(raw);
    return uri != null &&
        uri.scheme.toLowerCase() == 'https' &&
        uri.host.isNotEmpty;
  }

  factory JoinInfoDto.fromJson(Map<String, dynamic> json) {
    final kind = JoinKind.fromApi(json['kind'] as String?);
    if (kind == JoinKind.external) {
      final url = _requireNonEmpty(json['url'], 'url');
      return JoinInfoDto(kind: kind, url: url);
    }
    final serverUrl = _requireNonEmpty(json['serverUrl'], 'serverUrl');
    final token = _requireNonEmpty(json['token'], 'token');
    final roomName = _requireNonEmpty(json['roomName'], 'roomName');
    return JoinInfoDto(
      kind: kind,
      serverUrl: serverUrl,
      token: token,
      roomName: roomName,
    );
  }

  static String _requireNonEmpty(dynamic value, String field) {
    if (value is! String || value.trim().isEmpty) {
      throw FormatException('Missing required field "$field" in JoinInfo.');
    }
    return value.trim();
  }
}
