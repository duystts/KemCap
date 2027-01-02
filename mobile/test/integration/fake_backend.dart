import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';

const String kStudent = 'student1@demo.local';
const String kTeacher = 'teacher1@demo.local';
const String kAdmin = 'admin@demo.local';
const String kPassword = 'Demo@1234';

/// 10:00 ngày 30/12/2026 giờ Việt Nam.
final DateTime kNow = DateTime.utc(2026, 12, 30, 3);

String hoursFromNow(int h) => kNow.add(Duration(hours: h)).toIso8601String();

typedef Json = Map<String, dynamic>;

const Json _owners = {'studentId': 's-1', 'teacherId': 't-1'};

/// Backend giả ở tầng HTTP, có trạng thái: ghi ở tab này thì tab khác đọc thấy.
class FakeBackend implements HttpClientAdapter {
  final Map<String, Json> users = {
    kStudent: _user('s-1', kStudent, 'Nguyễn Minh Anh', 'STUDENT'),
    kTeacher: _user('t-1', kTeacher, 'Nguyễn Thị Lan', 'TEACHER'),
    kAdmin: _user('a-1', kAdmin, 'Giáo vụ', 'ADMIN'),
  };
  final List<Json> sessions = [
    _session('ses-next', hoursFromNow(5), hoursFromNow(6)),
    _session('ses-ended', hoursFromNow(-3), hoursFromNow(-2)),
  ];
  final List<Json> notifications = [
    _notification('n-1', 'Nhắc lịch học', '/student/schedule'),
    _notification('n-2', 'Lộ trình đã duyệt', '/student/learning-path'),
  ];
  int remaining = 5;
  int slotHour = 8;
  bool prospect = false;

  String validToken = 'access-0';
  int refreshCalls = 0;
  bool refreshRevoked = false;
  String _email = '';

  final List<String> log = [];

  /// Request chưa được giả lập: test phải kết thúc với danh sách rỗng.
  final List<String> unhandled = [];

  static Json _user(String id, String email, String name, String role) => {
    'id': id,
    'email': email,
    'fullName': name,
    'role': role,
    'timezone': 'Asia/Ho_Chi_Minh',
    'consentRequired': false,
    'currentPolicyVersion': '2026-12',
  };

  static Json _session(String id, String startsAt, String endsAt) => {
    'id': id,
    'enrollmentId': 'en-1',
    ..._owners,
    'startsAt': startsAt,
    'endsAt': endsAt,
    'status': 'BOOKED',
    'version': 0,
  };

  void notify(String id, String title, String link) =>
      notifications.insert(0, _notification(id, title, link));

  static Json _notification(String id, String title, String link) => {
    'id': id,
    'type': 'SESSION_REMINDER',
    'title': title,
    'link': link,
    'createdAt': hoursFromNow(-1),
  };

  Json _byId(List<Json> items, String id) =>
      items.firstWhere((e) => e['id'] == id);

  @override
  void close({bool force = false}) {}

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    final path = options.uri.path.replaceFirst('/api/v1', '');
    final call = '${options.method} $path';
    log.add(call);
    if (!path.startsWith('/auth/') &&
        options.headers['Authorization'] != 'Bearer $validToken') {
      return _json({'code': 'TOKEN_EXPIRED'}, 401);
    }
    final Json data = options.data is Map ? options.data as Json : const {};
    final query = options.uri.queryParameters;

    switch (call) {
      case 'POST /auth/login':
        if (data['password'] != kPassword) {
          const detail = 'Email hoặc mật khẩu không đúng';
          return _json({'code': 'UNAUTHENTICATED', 'detail': detail}, 401);
        }
        _email = data['email'] as String;
        return _tokens('refresh-1');
      case 'POST /auth/refresh':
        refreshCalls++;
        if (refreshRevoked) return _json({'code': 'UNAUTHENTICATED'}, 401);
        validToken = 'access-refreshed-$refreshCalls';
        return _tokens('refresh-2');
      case 'POST /auth/logout':
        return _noContent();
      case 'GET /me':
        return _json(users[_email]);
      case 'GET /me/student-status':
        return _json({'prospect': prospect});
      case 'GET /me/teacher':
        return _json({'code': 'NOT_FOUND'}, 404);
      case 'GET /students':
        if (_email != kTeacher && _email != kAdmin) {
          return _json({'code': 'FORBIDDEN'}, 403);
        }
        final student = users[kStudent]!;
        return _json([
          {
            'id': student['id'],
            'fullName': student['fullName'],
            'email': student['email'],
            'status': 'ACTIVE',
            'selfReportedLevel': null,
            'teacherIds': ['t-1'],
            'needsConsulting': false,
          },
        ]);
      case 'GET /session-feedback/mine':
        return _json(<Object>[]);
      case 'GET /enrollments':
        return _json([
          {
            'id': 'en-1',
            ..._owners,
            'packageId': 'p-1',
            'sessionsTotal': 10,
            'sessionsReserved': 10 - remaining,
            'sessionsConsumed': 0,
            'sessionsRemaining': remaining,
            'sessionMinutes': 60,
            'status': 'ACTIVE',
            'version': 0,
          },
        ]);
      case 'GET /enrollments/en-1/slots':
        return _json([
          {
            'startsAt': hoursFromNow(slotHour),
            'endsAt': hoursFromNow(slotHour + 1),
          },
        ]);
      case 'GET /sessions':
        return _json(sessions.where((s) => _matches(s, query)).toList());
      case 'POST /sessions':
        final start = data['startsAt'] as String;
        sessions.add(_session('ses-new', start, hoursFromNow(9)));
        remaining--;
        return _json(sessions.last);
      case 'POST /sessions/ses-ended/outcome':
        return _json(
          _byId(sessions, 'ses-ended')..['status'] = data['outcome'],
        );
      case 'GET /notifications':
        // Thông báo thuộc về học viên; tài khoản khác không thấy.
        final mine = _email == kStudent ? notifications : const <Json>[];
        return _json({
          'items': mine,
          'totalElements': mine.length,
          'totalPages': 1,
          'page': 0,
          'size': 20,
          'unreadCount': mine.where((n) => n['readAt'] == null).length,
        });
      case 'POST /notifications/read-all':
        for (final n in notifications) {
          n['readAt'] = hoursFromNow(0);
        }
        return _noContent();
    }
    final read = RegExp(r'^POST /notifications/(.+)/read$').firstMatch(call);
    if (read != null) {
      _byId(notifications, read[1]!)['readAt'] = hoursFromNow(0);
      return _noContent();
    }
    unhandled.add(call);
    return _json({'code': 'INTERNAL_ERROR'}, 500);
  }

  bool _matches(Json s, Map<String, String> query) {
    final ended = !DateTime.parse(s['endsAt'] as String).isAfter(kNow);
    if (query['outcomePending'] == 'true') {
      return ended && s['status'] == 'BOOKED';
    }
    if (query['from'] != null && ended) return false;
    return query['status'] == null || query['status'] == s['status'];
  }

  ResponseBody _tokens(String refresh) =>
      _json({'accessToken': validToken, 'user': users[_email]}, 200, refresh);

  ResponseBody _noContent() => ResponseBody.fromString('', 204);

  ResponseBody _json(Object? body, [int status = 200, String? refresh]) =>
      ResponseBody.fromString(
        jsonEncode(body),
        status,
        headers: {
          Headers.contentTypeHeader: [Headers.jsonContentType],
          if (refresh != null) 'set-cookie': ['refresh_token=$refresh; Path=/'],
        },
      );
}
