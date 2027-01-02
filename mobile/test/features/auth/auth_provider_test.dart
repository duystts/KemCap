import 'dart:typed_data';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/core/storage/token_storage.dart';
import 'package:kemcap_mobile/features/auth/data/auth_repository.dart';
import 'package:kemcap_mobile/features/auth/models/user_summary.dart';
import 'package:kemcap_mobile/features/auth/providers/auth_provider.dart';

class _FakeTokenStorage extends TokenStorage {}

class _FakeAuthRepository extends AuthRepository {
  _FakeAuthRepository({
    this.initialUser,
    this.meResponse,
    this.meError,
  }) : super(dio: Dio(), storage: _FakeTokenStorage());

  final UserSummary? initialUser;
  final UserSummary? meResponse;
  final Object? meError;
  int fetchMeCalls = 0;

  @override
  Future<UserSummary?> restoreSession() async => initialUser;

  @override
  Future<UserSummary> fetchMe() async {
    fetchMeCalls++;
    final err = meError;
    if (err != null) {
      throw err;
    }
    final res = meResponse;
    if (res != null) {
      return res;
    }
    throw StateError('meResponse not configured');
  }

  @override
  Future<StudentStatus> fetchStudentStatus() async =>
      const StudentStatus(prospect: false);
}

class _NetworkErrorAdapter implements HttpClientAdapter {
  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) {
    return Future.error(
      DioException.connectionError(
        requestOptions: options,
        reason: 'Connection refused',
      ),
    );
  }

  @override
  void close({bool force = false}) {}
}

void main() {
  const initialUser = UserSummary(
    id: 's-1',
    email: 'student1@demo.local',
    fullName: 'Nguyễn Minh Anh',
    role: UserRole.student,
    timezone: 'Asia/Ho_Chi_Minh',
    consentRequired: false,
    currentPolicyVersion: '2026-12-v1',
  );

  test('markConsentRequired bật consentRequired ngay và gọi reloadMe để cập nhật phiên bản chính sách', () async {
    final repo = _FakeAuthRepository(
      initialUser: initialUser,
      meResponse: initialUser.copyWith(
        consentRequired: true,
        currentPolicyVersion: '2026-12-v2',
      ),
    );
    final container = ProviderContainer(
      overrides: [authRepositoryProvider.overrideWithValue(repo)],
    );
    addTearDown(container.dispose);

    final notifier = container.read(authProvider.notifier);
    // Chờ _restore() hoàn tất để có user hiện tại.
    await Future<void>.delayed(Duration.zero);
    expect(container.read(authProvider).user?.currentPolicyVersion, '2026-12-v1');
    expect(container.read(authProvider).isConsentRequired, isFalse);

    notifier.markConsentRequired();
    expect(container.read(authProvider).isConsentRequired, isTrue);

    await Future<void>.delayed(Duration.zero);
    expect(repo.fetchMeCalls, 1);
    expect(container.read(authProvider).isConsentRequired, isTrue);
    expect(container.read(authProvider).user?.currentPolicyVersion, '2026-12-v2');
  });

  test('markConsentRequired giữ nguyên consentRequired=true khi reloadMe lỗi mạng', () async {
    final repo = _FakeAuthRepository(
      initialUser: initialUser,
      meError: Exception('Network down'),
    );
    final container = ProviderContainer(
      overrides: [authRepositoryProvider.overrideWithValue(repo)],
    );
    addTearDown(container.dispose);

    final notifier = container.read(authProvider.notifier);
    await Future<void>.delayed(Duration.zero);

    notifier.markConsentRequired();
    expect(container.read(authProvider).isConsentRequired, isTrue);

    await Future<void>.delayed(Duration.zero);
    expect(repo.fetchMeCalls, 1);
    expect(container.read(authProvider).isConsentRequired, isTrue);
  });

  test('login lỗi mạng trả thông báo thân thiện, không lộ API_BASE_URL hoặc backend', () async {
    final dio = Dio(BaseOptions(baseUrl: 'http://localhost:8080/api/v1'))
      ..httpClientAdapter = _NetworkErrorAdapter();
    final repo = AuthRepository(dio: dio, storage: _FakeTokenStorage());

    await expectLater(
      repo.login(email: 'user@example.com', password: 'secret'),
      throwsA(
        isA<AuthException>().having(
          (e) => e.message,
          'message',
          allOf(
            'Không thể kết nối máy chủ. Vui lòng kiểm tra kết nối mạng và thử lại.',
            isNot(contains('API_BASE_URL')),
            isNot(contains('backend')),
          ),
        ),
      ),
    );
  });
}
