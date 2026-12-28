import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/network/api_client.dart';
import '../../../core/network/api_error.dart';
import '../models/join_info_dto.dart';

final classroomRepositoryProvider = Provider<ClassroomRepository>((ref) {
  return ClassroomRepository(ref.watch(dioProvider));
});

class ClassroomRepository {
  const ClassroomRepository(this._dio);

  final Dio _dio;

  Future<JoinInfoDto> joinSession(String sessionId) async {
    try {
      final response = await _dio.post<dynamic>('/sessions/$sessionId/join');
      final data = response.data;
      if (data is Map<String, dynamic>) {
        return JoinInfoDto.fromJson(data);
      }
      if (data is Map) {
        return JoinInfoDto.fromJson(Map<String, dynamic>.from(data));
      }
      throw const FormatException('Expected JSON object for join info.');
    } on DioException catch (e) {
      if (e.error is ApiError) {
        throw e.error! as ApiError;
      }
      throw ApiError.fromDioException(e);
    }
  }
}
