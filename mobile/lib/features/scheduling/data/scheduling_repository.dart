import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/network/api_client.dart';
import '../../../core/network/api_error.dart';
import '../models/scheduling_models.dart';

final schedulingRepositoryProvider = Provider<SchedulingRepository>((ref) {
  return SchedulingRepository(ref.watch(dioProvider));
});

class SchedulingRepository {
  const SchedulingRepository(this._dio);

  static const int maxFeedbackCommentLength = 2000;
  static const String defaultCancelReason = 'Học viên yêu cầu hủy';

  final Dio _dio;

  Future<StudentStatusDto> fetchStudentStatus() => _run(() async {
    final response = await _dio.get<dynamic>('/me/student-status');
    return _parseObject(
      response.data,
      StudentStatusDto.fromJson,
      'student-status',
    );
  });

  Future<List<EnrollmentDto>> fetchEnrollments({
    String? studentId,
    String? teacherId,
    EnrollmentStatus? status,
    EnrollmentSource? source,
    bool? teacherMissing,
  }) => _run(() async {
    final query = <String, dynamic>{
      if (studentId != null && studentId.isNotEmpty) 'studentId': studentId,
      if (teacherId != null && teacherId.isNotEmpty) 'teacherId': teacherId,
      if (status != null) 'status': status.toApi(),
      if (source != null) 'source': source.toApi(),
      'teacherMissing': ?teacherMissing,
    };
    final response = await _dio.get<dynamic>(
      '/enrollments',
      queryParameters: query.isEmpty ? null : query,
    );
    return _parseList(response.data, EnrollmentDto.fromJson, 'enrollments');
  });

  Future<List<SessionDto>> fetchSessions({
    DateTime? from,
    DateTime? to,
    String? teacherId,
    String? studentId,
    SessionStatus? status,
    bool? outcomePending,
    int? page,
    int? size,
  }) => _run(() async {
    final query = <String, dynamic>{
      if (from != null) 'from': from.toUtc().toIso8601String(),
      if (to != null) 'to': to.toUtc().toIso8601String(),
      if (teacherId != null && teacherId.isNotEmpty) 'teacherId': teacherId,
      if (studentId != null && studentId.isNotEmpty) 'studentId': studentId,
      if (status != null) 'status': status.toApi(),
      'outcomePending': ?outcomePending,
      'page': ?page,
      'size': ?size,
    };
    final response = await _dio.get<dynamic>(
      '/sessions',
      queryParameters: query.isEmpty ? null : query,
    );
    return _parseList(response.data, SessionDto.fromJson, 'sessions');
  });

  Future<SessionDto> fetchSession(String sessionId) => _run(() async {
    final response = await _dio.get<dynamic>('/sessions/$sessionId');
    return _parseObject(response.data, SessionDto.fromJson, 'session');
  });

  Future<List<SessionFeedbackDto>> fetchMyFeedback() => _run(() async {
    final response = await _dio.get<dynamic>('/session-feedback/mine');
    return _parseList(
      response.data,
      SessionFeedbackDto.fromJson,
      'session-feedback/mine',
    );
  });

  Future<SessionFeedbackDto> submitFeedback({
    required String sessionId,
    required int stars,
    String? comment,
  }) {
    if (stars < 1 || stars > 5) {
      throw RangeError.range(stars, 1, 5, 'stars');
    }
    final trimmed = comment?.trim();
    if (trimmed != null && trimmed.length > maxFeedbackCommentLength) {
      throw ArgumentError.value(
        trimmed.length,
        'comment',
        'Nhận xét tối đa $maxFeedbackCommentLength ký tự.',
      );
    }
    return _run(() async {
      final response = await _dio.post<dynamic>(
        '/sessions/$sessionId/feedback',
        data: <String, dynamic>{
          'stars': stars,
          if (trimmed != null && trimmed.isNotEmpty) 'comment': trimmed,
        },
      );
      return _parseObject(
        response.data,
        SessionFeedbackDto.fromJson,
        'session-feedback',
      );
    });
  }

  Future<List<SlotDto>> fetchSlots({
    required String enrollmentId,
    DateTime? from,
    DateTime? to,
  }) => _run(() async {
    final query = <String, dynamic>{
      if (from != null) 'from': from.toUtc().toIso8601String(),
      if (to != null) 'to': to.toUtc().toIso8601String(),
    };
    final response = await _dio.get<dynamic>(
      '/enrollments/$enrollmentId/slots',
      queryParameters: query.isEmpty ? null : query,
    );
    return _parseList(response.data, SlotDto.fromJson, 'slots');
  });

  Future<SessionDto> bookSession({
    required String enrollmentId,
    required DateTime startsAt,
  }) => _run(() async {
    final response = await _dio.post<dynamic>(
      '/sessions',
      data: <String, dynamic>{
        'enrollmentId': enrollmentId,
        'startsAt': startsAt.toUtc().toIso8601String(),
      },
    );
    return _parseObject(response.data, SessionDto.fromJson, 'session');
  });

  Future<CancelPreviewDto> previewCancelSession(String sessionId) => _run(
    () async {
      final response = await _dio.get<dynamic>(
        '/sessions/$sessionId/cancel-preview',
      );
      return _parseObject(
        response.data,
        CancelPreviewDto.fromJson,
        'cancel-preview',
      );
    },
  );

  Future<SessionDto> cancelSession(String sessionId, {String? reason}) =>
      _run(() async {
        final trimmed = reason?.trim();
        final response = await _dio.post<dynamic>(
          '/sessions/$sessionId/cancel',
          data: <String, dynamic>{
            'reason': (trimmed != null && trimmed.isNotEmpty)
                ? trimmed
                : defaultCancelReason,
          },
        );
        return _parseObject(response.data, SessionDto.fromJson, 'session');
      });

  Future<SessionDto> rescheduleSession({
    required String sessionId,
    required DateTime newStartsAt,
  }) => _run(() async {
    final response = await _dio.post<dynamic>(
      '/sessions/$sessionId/reschedule',
      data: <String, dynamic>{
        'newStartsAt': newStartsAt.toUtc().toIso8601String(),
      },
    );
    return _parseObject(response.data, SessionDto.fromJson, 'session');
  });

  Future<SessionDto> recordOutcome({
    required String sessionId,
    required SessionStatus outcome,
    String? note,
  }) => _run(() async {
    final response = await _dio.post<dynamic>(
      '/sessions/$sessionId/outcome',
      data: <String, dynamic>{
        'outcome': outcome.toApi(),
        'note': note?.trim() ?? '',
      },
    );
    return _parseObject(response.data, SessionDto.fromJson, 'session');
  });

  Future<T> _run<T>(Future<T> Function() action) async {
    try {
      return await action();
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  T _parseObject<T>(
    dynamic data,
    T Function(Map<String, dynamic>) fromJson,
    String context,
  ) {
    if (data is Map<String, dynamic>) return fromJson(data);
    if (data is Map) return fromJson(Map<String, dynamic>.from(data));
    throw FormatException('Expected JSON object for $context.');
  }

  List<T> _parseList<T>(
    dynamic data,
    T Function(Map<String, dynamic>) fromJson,
    String context,
  ) {
    if (data is! List) {
      throw FormatException('Expected JSON array for $context.');
    }
    return data
        .map((item) => _parseObject(item, fromJson, '$context item'))
        .toList(growable: false);
  }
}
