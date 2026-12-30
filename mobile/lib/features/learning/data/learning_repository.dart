import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/network/api_client.dart';
import '../../../core/network/api_error.dart';
import '../models/assignment_dto.dart';
import '../models/assignment_validator.dart';
import '../models/learning_path_dto.dart';
import '../models/proficiency_dto.dart';
import '../models/progress_dto.dart';
import '../models/session_report_dto.dart';
import '../models/student_summary_dto.dart';

final learningRepositoryProvider = Provider<LearningRepository>((ref) {
  return LearningRepository(dio: ref.watch(dioProvider));
});

/// Repository cho domain `learning` (đồng bộ với `frontend/src/lib/api/learning.ts`).
class LearningRepository {
  LearningRepository({required this.dio});

  final Dio dio;

  Future<T> _guard<T>(Future<T> Function() run) async {
    try {
      return await run();
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  Map<String, dynamic> _asMap(dynamic data) {
    if (data is Map<String, dynamic>) return data;
    if (data is Map) return Map<String, dynamic>.from(data);
    throw FormatException('Expected JSON object, got ${data.runtimeType}');
  }

  List<Map<String, dynamic>> _asMapList(dynamic data) {
    if (data is! List) {
      throw FormatException('Expected JSON list, got ${data.runtimeType}');
    }
    return data.map(_asMap).toList();
  }

  /// Chưa có lộ trình (404) trả về `null` thay vì ném lỗi.
  Future<LearningPathDto?> fetchLearningPath(String studentId) async {
    try {
      final res = await dio.get<dynamic>(
        '/students/$studentId/learning-path',
      );
      return LearningPathDto.fromJson(_asMap(res.data));
    } on DioException catch (e) {
      final err = ApiError.fromDioException(e);
      if (err.status == 404) return null;
      throw err;
    }
  }

  Future<List<LearningPathDto>> fetchArchivedPaths(String studentId) {
    return _guard(() async {
      final res = await dio.get<dynamic>(
        '/students/$studentId/learning-paths/archived',
      );
      return _asMapList(res.data).map(LearningPathDto.fromJson).toList();
    });
  }

  Future<ProgressDto> fetchProgress(String studentId) {
    return _guard(() async {
      final res = await dio.get<dynamic>('/students/$studentId/progress');
      return ProgressDto.fromJson(_asMap(res.data));
    });
  }

  Future<ProficiencyDto> fetchProficiency(String studentId) {
    return _guard(() async {
      final res = await dio.get<dynamic>('/students/$studentId/proficiency');
      return ProficiencyDto.fromJson(_asMap(res.data));
    });
  }

  Future<SessionReportDto> fetchSessionReport(String sessionId) {
    return _guard(() async {
      final res = await dio.get<dynamic>('/sessions/$sessionId/report');
      return SessionReportDto.fromJson(_asMap(res.data));
    });
  }

  Future<List<AssignmentDto>> fetchAssignments({
    String? studentId,
    String? status,
  }) {
    return _guard(() async {
      final res = await dio.get<dynamic>(
        '/assignments',
        queryParameters: {
          if (studentId != null && studentId.isNotEmpty) 'studentId': studentId,
          if (status != null && status.isNotEmpty) 'status': status,
        },
      );
      return _asMapList(res.data).map(AssignmentDto.fromJson).toList();
    });
  }

  Future<AssignmentDto> submitAssignment(String id, String textAnswer) {
    return _guard(() async {
      final res = await dio.put<dynamic>(
        '/assignments/$id/submission',
        data: {'textAnswer': textAnswer},
      );
      return AssignmentDto.fromJson(_asMap(res.data));
    });
  }

  Future<List<ReportListItem>> fetchSessionReports({String? status}) {
    return _guard(() async {
      final res = await dio.get<dynamic>(
        '/session-reports',
        queryParameters: {
          if (status != null && status.isNotEmpty) 'status': status,
        },
      );
      return _asMapList(res.data).map(ReportListItem.fromJson).toList();
    });
  }

  Future<SessionReportDto> submitSessionReport(
    String sessionId,
    SubmitReportRequest request,
  ) {
    return _guard(() async {
      final res = await dio.put<dynamic>(
        '/sessions/$sessionId/report',
        data: request.toJson(),
      );
      return SessionReportDto.fromJson(_asMap(res.data));
    });
  }

  Future<List<StudentSummaryDto>> fetchStudents({
    String? q,
    String? teacherId,
    String? status,
    bool? needsConsulting,
  }) {
    return _guard(() async {
      final res = await dio.get<dynamic>(
        '/students',
        queryParameters: {
          if (q != null && q.trim().isNotEmpty) 'q': q.trim(),
          if (teacherId != null && teacherId.isNotEmpty) 'teacherId': teacherId,
          if (status != null && status.isNotEmpty) 'status': status,
          'needsConsulting': ?needsConsulting,
        },
      );
      return _asMapList(res.data).map(StudentSummaryDto.fromJson).toList();
    });
  }

  Future<AssignmentDto> gradeAssignment(
    String id, {
    required double score,
    String? feedback,
  }) {
    return _guard(() async {
      AssignmentValidator.validateScore(score);
      final normalizedScore = score == 0 ? 0.0 : score;
      final trimmedFeedback = feedback?.trim();
      final res = await dio.post<dynamic>(
        '/assignments/$id/grade',
        data: {
          'score': normalizedScore,
          if (trimmedFeedback != null && trimmedFeedback.isNotEmpty)
            'feedback': trimmedFeedback,
        },
      );
      return AssignmentDto.fromJson(_asMap(res.data));
    });
  }
}
