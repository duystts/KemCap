import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_client.dart';
import '../models/availability_dto.dart';

final availabilityRepositoryProvider = Provider<AvailabilityRepository>(
  (ref) => AvailabilityRepository(ref.watch(dioProvider)),
);

/// Trả thông điệp lỗi tiếng Việt nếu khung mới không hợp lệ hoặc chồng lấn khung cùng ngày; null nếu hợp lệ.
String? validateNewRule(
  List<AvailabilityRuleDto> existing,
  AvailabilityRuleDto candidate,
) {
  if (candidate.endHm.compareTo(candidate.startHm) <= 0) {
    return 'Giờ bắt đầu phải trước giờ kết thúc';
  }
  final overlapped = existing.any(
    (r) =>
        r.dayOfWeek == candidate.dayOfWeek &&
        candidate.startHm.compareTo(r.endHm) < 0 &&
        candidate.endHm.compareTo(r.startHm) > 0,
  );
  if (overlapped) {
    return 'Khung giờ này bị trùng hoặc chồng lấn với khung giờ đã có trong ngày!';
  }
  return null;
}

class AvailabilityRepository {
  const AvailabilityRepository(this._dio);

  final Dio _dio;

  Future<List<AvailabilityRuleDto>> fetchRules(String teacherId) async {
    final res = await _dio.get<List<dynamic>>(
      '/teachers/$teacherId/availability',
    );
    return (res.data ?? const [])
        .map((e) => AvailabilityRuleDto.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<List<AvailabilityRuleDto>> saveRules(
    String teacherId,
    List<AvailabilityRuleDto> rules,
  ) async {
    final res = await _dio.put<List<dynamic>>(
      '/teachers/$teacherId/availability',
      data: rules.map((r) => r.toJson()).toList(),
    );
    return (res.data ?? const [])
        .map((e) => AvailabilityRuleDto.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<List<AvailabilityExceptionDto>> fetchExceptions(
    String teacherId,
  ) async {
    final res = await _dio.get<List<dynamic>>(
      '/teachers/$teacherId/availability/exceptions',
    );
    return (res.data ?? const [])
        .map(
          (e) => AvailabilityExceptionDto.fromJson(e as Map<String, dynamic>),
        )
        .toList();
  }

  Future<AvailabilityExceptionDto> addException(
    String teacherId,
    AvailabilityExceptionRequest req,
  ) async {
    final res = await _dio.post<Map<String, dynamic>>(
      '/teachers/$teacherId/availability/exceptions',
      data: req.toJson(),
    );
    return AvailabilityExceptionDto.fromJson(res.data!);
  }

  Future<void> deleteException(String teacherId, String exceptionId) =>
      _dio.delete<void>(
        '/teachers/$teacherId/availability/exceptions/$exceptionId',
      );
}
