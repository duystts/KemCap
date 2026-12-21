import 'package:flutter/foundation.dart';

typedef AppNotification = NotificationItem;

/// Nhãn chữ theo loại thông báo (khớp `NOTIFICATION_TYPE_LABELS` ở `NotificationList.tsx`).
const Map<String, String> notificationTypeLabels = {
  'PATH_DRAFT_READY': 'Bản nháp lộ trình',
  'LEARNING_PATH_APPROVED': 'Lộ trình học',
};

/// Phần tử thông báo trong app (khớp `NotificationDto.java` & `NotificationItem` ở `notifications.ts`).
class NotificationItem {
  const NotificationItem({
    required this.id,
    required this.type,
    required this.title,
    this.body,
    this.link,
    this.readAt,
    required this.createdAt,
  });

  final String id;
  final String type;
  final String title;
  final String? body;
  final String? link;
  final DateTime? readAt;
  final DateTime createdAt;

  bool get isUnread => readAt == null;

  String? get typeLabel => notificationTypeLabels[type];

  NotificationItem copyWith({
    DateTime? readAt,
    bool clearReadAt = false,
  }) {
    return NotificationItem(
      id: id,
      type: type,
      title: title,
      body: body,
      link: link,
      readAt: clearReadAt ? null : (readAt?.toUtc() ?? this.readAt),
      createdAt: createdAt,
    );
  }

  factory NotificationItem.fromJson(Map<String, dynamic> json) {
    return NotificationItem(
      id: _requireNonEmptyString(json, 'id'),
      type: _requireNonEmptyString(json, 'type'),
      title: _requireString(json, 'title'),
      body: _optionalString(json, 'body'),
      link: _optionalString(json, 'link'),
      readAt: _optionalUtcDateTime(json, 'readAt'),
      createdAt: _requireUtcDateTime(json, 'createdAt'),
    );
  }

  Map<String, dynamic> toJson() => {
    'id': id,
    'type': type,
    'title': title,
    if (body != null) 'body': body,
    if (link != null) 'link': link,
    'readAt': readAt?.toUtc().toIso8601String(),
    'createdAt': createdAt.toUtc().toIso8601String(),
  };

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is NotificationItem &&
          id == other.id &&
          type == other.type &&
          title == other.title &&
          body == other.body &&
          link == other.link &&
          readAt == other.readAt &&
          createdAt == other.createdAt;

  @override
  int get hashCode =>
      Object.hash(id, type, title, body, link, readAt, createdAt);
}

/// Trang thông báo trả về từ `GET /api/v1/notifications` (object bọc, KHÔNG phải mảng JSON).
class NotificationPageResponse {
  NotificationPageResponse({
    required List<NotificationItem> items,
    required this.totalElements,
    required this.totalPages,
    required this.page,
    required this.size,
    required this.unreadCount,
  }) : items = List.unmodifiable(items);

  final List<NotificationItem> items;
  final int totalElements;
  final int totalPages;
  final int page;
  final int size;
  final int unreadCount;

  bool get hasNextPage => page + 1 < totalPages;

  /// Parse fail-closed từ payload `Dio` (`response.data`), chặn lỗi truyền nhầm `List`.
  factory NotificationPageResponse.parse(Object? raw) {
    if (raw is Map<String, dynamic>) {
      return NotificationPageResponse.fromJson(raw);
    }
    throw FormatException(
      'Expected JSON object for NotificationPageResponse, got ${raw.runtimeType}',
    );
  }

  factory NotificationPageResponse.fromJson(Map<String, dynamic> json) {
    final rawItems = _requireList(json, 'items');
    return NotificationPageResponse(
      items: rawItems
          .map((e) => NotificationItem.fromJson(_requireMap(e, 'items[]')))
          .toList(),
      totalElements: _requireNonNegativeInt(json, 'totalElements'),
      totalPages: _requireNonNegativeInt(json, 'totalPages'),
      page: _requireNonNegativeInt(json, 'page'),
      size: _requireNonNegativeInt(json, 'size'),
      unreadCount: _requireNonNegativeInt(json, 'unreadCount'),
    );
  }

  Map<String, dynamic> toJson() => {
    'items': items.map((e) => e.toJson()).toList(),
    'totalElements': totalElements,
    'totalPages': totalPages,
    'page': page,
    'size': size,
    'unreadCount': unreadCount,
  };

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is NotificationPageResponse &&
          listEquals(items, other.items) &&
          totalElements == other.totalElements &&
          totalPages == other.totalPages &&
          page == other.page &&
          size == other.size &&
          unreadCount == other.unreadCount;

  @override
  int get hashCode => Object.hash(
    Object.hashAll(items),
    totalElements,
    totalPages,
    page,
    size,
    unreadCount,
  );
}

String _requireString(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is String) return value;
  throw FormatException('Expected String for "$key", got ${value.runtimeType}');
}

String _requireNonEmptyString(Map<String, dynamic> json, String key) {
  final value = _requireString(json, key);
  if (value.isNotEmpty) return value;
  throw FormatException('Expected non-empty String for "$key"');
}

String? _optionalString(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value == null) return null;
  if (value is String) return value;
  throw FormatException(
    'Expected String? for "$key", got ${value.runtimeType}',
  );
}

int _requireNonNegativeInt(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is int && value >= 0) return value;
  throw FormatException(
    'Expected non-negative int for "$key", got ${value.runtimeType} ($value)',
  );
}

DateTime _requireUtcDateTime(Map<String, dynamic> json, String key) {
  final raw = _requireNonEmptyString(json, key);
  final parsed = DateTime.tryParse(raw);
  if (parsed != null) return parsed.toUtc();
  throw FormatException('Invalid ISO-8601 timestamp for "$key": "$raw"');
}

DateTime? _optionalUtcDateTime(Map<String, dynamic> json, String key) {
  final raw = _optionalString(json, key);
  if (raw == null || raw.isEmpty) return null;
  final parsed = DateTime.tryParse(raw);
  if (parsed != null) return parsed.toUtc();
  throw FormatException('Invalid ISO-8601 timestamp for "$key": "$raw"');
}

List<dynamic> _requireList(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is List<dynamic>) return value;
  throw FormatException('Expected List for "$key", got ${value.runtimeType}');
}

Map<String, dynamic> _requireMap(Object? value, String context) {
  if (value is Map<String, dynamic>) return value;
  throw FormatException(
    'Expected JSON object for "$context", got ${value.runtimeType}',
  );
}
