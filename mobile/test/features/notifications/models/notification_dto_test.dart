import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/features/notifications/models/notification_dto.dart';

void main() {
  group('NotificationPageResponse & NotificationItem', () {
    test('parse đầy đủ trang thông báo, chuẩn hóa UTC và nhãn loại thông báo', () {
      final raw = <String, dynamic>{
        'items': [
          {
            'id': 'noti-1',
            'type': 'LEARNING_PATH_APPROVED',
            'title': 'Lộ trình học đã được duyệt',
            'body': 'Giáo viên đã cập nhật lộ trình IELTS 6.5 cho bạn.',
            'link': '/student/learning-path',
            'readAt': null,
            'createdAt': '2026-12-20T15:30:00+07:00',
          },
          {
            'id': 'noti-2',
            'type': 'PATH_DRAFT_READY',
            'title': 'Có bản nháp lộ trình mới',
            'body': null,
            'link': null,
            'readAt': '2026-12-20T09:00:00Z',
            'createdAt': '2026-12-20T08:30:00Z',
          },
        ],
        'totalElements': 25,
        'totalPages': 2,
        'page': 0,
        'size': 20,
        'unreadCount': 3,
      };

      final page = NotificationPageResponse.parse(raw);

      expect(page.totalElements, 25);
      expect(page.totalPages, 2);
      expect(page.page, 0);
      expect(page.size, 20);
      expect(page.unreadCount, 3);
      expect(page.hasNextPage, isTrue);
      expect(page.items, hasLength(2));

      final unread = page.items[0];
      expect(unread.id, 'noti-1');
      expect(unread.isUnread, isTrue);
      expect(unread.typeLabel, 'Lộ trình học');
      expect(unread.createdAt, DateTime.utc(2026, 12, 20, 8, 30));

      final read = page.items[1];
      expect(read.isUnread, isFalse);
      expect(read.typeLabel, 'Bản nháp lộ trình');
      expect(read.readAt, DateTime.utc(2026, 12, 20, 9));

      final marked = unread.copyWith(
        readAt: DateTime.parse('2026-12-20T16:00:00+07:00'),
      );
      expect(marked.isUnread, isFalse);
      expect(marked.readAt, DateTime.utc(2026, 12, 20, 9));

      expect(NotificationPageResponse.fromJson(page.toJson()), page);
    });

    test('parse trang rỗng và trang cuối có hasNextPage = false', () {
      final page = NotificationPageResponse.fromJson(<String, dynamic>{
        'items': <dynamic>[],
        'totalElements': 0,
        'totalPages': 0,
        'page': 0,
        'size': 20,
        'unreadCount': 0,
      });

      expect(page.items, isEmpty);
      expect(page.unreadCount, 0);
      expect(page.hasNextPage, isFalse);
    });

    test('chặn lỗi truyền nhầm List thay vì Object bọc (Pitfall #1)', () {
      expect(
        () => NotificationPageResponse.parse(<dynamic>[]),
        throwsFormatException,
      );
    });

    test('fail-closed khi thiếu trường bắt buộc hoặc timestamp không hợp lệ', () {
      expect(
        () => NotificationItem.fromJson(<String, dynamic>{
          'id': 'noti-1',
          'type': 'GENERAL',
          'title': 'Thiếu createdAt',
        }),
        throwsFormatException,
      );

      expect(
        () => NotificationItem.fromJson(<String, dynamic>{
          'id': 'noti-1',
          'type': 'GENERAL',
          'title': 'Sai createdAt',
          'createdAt': 'not-a-timestamp',
        }),
        throwsFormatException,
      );

      expect(
        () => NotificationPageResponse.fromJson(<String, dynamic>{
          'items': <dynamic>[],
          'totalElements': 0,
          'totalPages': 0,
          'page': 0,
          'size': 20,
          'unreadCount': -1,
        }),
        throwsFormatException,
      );
    });
  });
}
