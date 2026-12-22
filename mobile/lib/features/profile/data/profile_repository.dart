import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_client.dart';
import '../../scheduling/models/enrollment_dto.dart';
import '../models/profile_models.dart';

final profileRepositoryProvider = Provider<ProfileRepository>(
  (ref) => ProfileRepository(ref.watch(dioProvider)),
);

class ProfileRepository {
  const ProfileRepository(this._dio);

  final Dio _dio;

  Future<void> updateMe(UpdateMeRequest req) =>
      _dio.patch<void>('/me', data: req.toJson());

  /// Chưa có giáo viên phụ trách thì backend trả 404 → `null`.
  Future<AssignedTeacherDto?> fetchMyTeacher() async {
    try {
      final res = await _dio.get<Map<String, dynamic>>('/me/teacher');
      return AssignedTeacherDto.fromJson(res.data!);
    } on DioException catch (e) {
      if (e.response?.statusCode == 404) return null;
      rethrow;
    }
  }

  Future<List<EnrollmentDto>> fetchMyEnrollments(String studentId) async {
    final res = await _dio.get<List<dynamic>>(
      '/enrollments',
      queryParameters: {'studentId': studentId},
    );
    return (res.data ?? const [])
        .map((e) => EnrollmentDto.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<StatementDto> fetchStatement(String enrollmentId) async {
    final res = await _dio.get<Object?>('/enrollments/$enrollmentId/payments');
    return StatementDto.parse(res.data);
  }

  Future<TeacherProfileDto> fetchTeacherProfile(String teacherId) async {
    final res = await _dio.get<Map<String, dynamic>>(
      '/teachers/$teacherId/profile',
    );
    return TeacherProfileDto.fromJson(res.data!);
  }

  Future<TeacherProfileDto> updateTeacherProfile(
    String teacherId,
    UpdateTeacherProfileRequest req,
  ) async {
    final res = await _dio.put<Map<String, dynamic>>(
      '/teachers/$teacherId/profile',
      data: req.toJson(),
    );
    return TeacherProfileDto.fromJson(res.data!);
  }

  /// `null` hoặc chuỗi rỗng ⇒ xóa link phòng học.
  Future<TeacherProfileDto> updateMeetingUrl(
    String teacherId,
    String? meetingUrl,
  ) async {
    final url = meetingUrl?.trim();
    final res = await _dio.put<Map<String, dynamic>>(
      '/teachers/$teacherId/meeting-url',
      data: {'meetingUrl': (url == null || url.isEmpty) ? null : url},
    );
    return TeacherProfileDto.fromJson(res.data!);
  }
}
