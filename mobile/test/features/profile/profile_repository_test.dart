import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/core/network/api_error.dart';
import 'package:kemcap_mobile/features/profile/data/profile_repository.dart';
import 'package:kemcap_mobile/features/profile/models/profile_models.dart';

ProfileRepository _repo(int status, String code) => ProfileRepository(
  Dio()
    ..interceptors.add(
      InterceptorsWrapper(
        onRequest: (options, handler) => handler.reject(
          DioException.badResponse(
            statusCode: status,
            requestOptions: options,
            response: Response(
              requestOptions: options,
              statusCode: status,
              data: {'code': code},
            ),
          ),
        ),
      ),
    ),
);

void main() {
  final calls = <String, Future<Object?> Function(ProfileRepository)>{
    'updateMe': (r) => r.updateMe(const UpdateMeRequest(fullName: 'A')),
    'fetchMyTeacher': (r) => r.fetchMyTeacher(),
    'fetchMyEnrollments': (r) => r.fetchMyEnrollments('s1'),
    'fetchStatement': (r) => r.fetchStatement('e1'),
    'fetchTeacherProfile': (r) => r.fetchTeacherProfile('t1'),
    'updateTeacherProfile': (r) => r.updateTeacherProfile(
      't1',
      UpdateTeacherProfileRequest(specialties: []),
    ),
    'updateMeetingUrl': (r) => r.updateMeetingUrl('t1', null),
  };
  for (final MapEntry(key: name, value: call) in calls.entries) {
    test('$name đổi DioException thành ApiError', () {
      expect(
        call(_repo(403, 'FORBIDDEN')),
        throwsA(isA<ApiError>().having((e) => e.code, 'code', 'FORBIDDEN')),
      );
    });
  }

  test('fetchMyTeacher trả null khi backend trả 404', () async {
    expect(await _repo(404, 'NOT_FOUND').fetchMyTeacher(), isNull);
  });
}
