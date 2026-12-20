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
}
