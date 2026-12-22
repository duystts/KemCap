import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/features/auth/models/user_summary.dart';
import 'package:kemcap_mobile/features/auth/providers/auth_provider.dart';
import 'package:kemcap_mobile/features/profile/data/profile_repository.dart';
import 'package:kemcap_mobile/features/profile/models/profile_models.dart';
import 'package:kemcap_mobile/features/profile/presentation/profile_tab.dart';
import 'package:kemcap_mobile/features/scheduling/models/enrollment_dto.dart';
import 'package:material_ui/material_ui.dart';

class _FakeAuth extends AuthNotifier {
  _FakeAuth(this.user);

  final UserSummary user;

  @override
  AuthState build() => AuthState(user: user, isInitialized: true);

  @override
  Future<void> reloadMe() async {}
}

class _FakeProfileRepo extends ProfileRepository {
  _FakeProfileRepo({this.teacherProfileFails = false}) : super(Dio());

  final bool teacherProfileFails;
  String? updatedPhone;

  @override
  Future<void> updateMe(UpdateMeRequest req) async =>
      updatedPhone = req.toJson()['phone'] as String?;

  @override
  Future<AssignedTeacherDto?> fetchMyTeacher() async => null;

  @override
  Future<List<EnrollmentDto>> fetchMyEnrollments(String studentId) async =>
      const [
        EnrollmentDto(
          id: 'e1',
          studentId: 'u1',
          packageId: 'p1',
          sessionsTotal: 10,
          sessionsReserved: 1,
          sessionsConsumed: 2,
          sessionsRemaining: 7,
          sessionMinutes: 60,
          status: EnrollmentStatus.active,
          source: EnrollmentSource.admin,
          version: 1,
        ),
      ];

  @override
  Future<StatementDto> fetchStatement(String enrollmentId) async =>
      StatementDto(
        enrollmentId: enrollmentId,
        amountDueVnd: 3000000,
        amountPaidVnd: 2000000,
        debtVnd: 1000000,
        payments: [
          PaymentItem(
            id: 'pm1',
            amountVnd: 2000000,
            paidAt: '2026-12-20',
            method: PaymentMethod.bankTransfer,
            adjustment: false,
            recordedBy: 'a1',
            recordedAt: DateTime.utc(2026, 12, 20),
          ),
        ],
      );

  @override
  Future<TeacherProfileDto> fetchTeacherProfile(String teacherId) async {
    if (teacherProfileFails) {
      throw DioException(requestOptions: RequestOptions(path: '/teachers'));
    }
    return TeacherProfileDto(userId: teacherId, specialties: const ['IELTS']);
  }
}

Future<_FakeProfileRepo> _pumpProfile(
  WidgetTester tester,
  UserRole role, {
  _FakeProfileRepo? repo,
}) async {
  tester.view.physicalSize = const Size(800, 2000);
  tester.view.devicePixelRatio = 1.0;
  addTearDown(tester.view.reset);
  final fake = repo ?? _FakeProfileRepo();
  final user = UserSummary(
    id: 'u1',
    email: 'u@kemcap.test',
    fullName: 'Người dùng',
    role: role,
    timezone: 'Asia/Ho_Chi_Minh',
  );
  await tester.pumpWidget(
    ProviderScope(
      overrides: [
        authProvider.overrideWith(() => _FakeAuth(user)),
        profileRepositoryProvider.overrideWithValue(fake),
      ],
      child: const MaterialApp(home: ProfileTab()),
    ),
  );
  await tester.pumpAndSettle();
  return fake;
}

void main() {
  final phoneField = find.widgetWithText(TextFormField, 'Số điện thoại');

  testWidgets('Validate SĐT trước khi PATCH /me và gửi dạng chuẩn hóa', (
    tester,
  ) async {
    final repo = await _pumpProfile(tester, UserRole.student);

    await tester.enterText(phoneField, '0912 345');
    await tester.tap(find.text('Lưu'));
    await tester.pump();
    expect(find.text(phoneErrorMessage), findsOneWidget);
    expect(repo.updatedPhone, isNull);

    await tester.enterText(phoneField, '0912 345 678');
    await tester.tap(find.text('Lưu'));
    await tester.pumpAndSettle();
    expect(repo.updatedPhone, '0912345678');
  });

  testWidgets('Học viên: chưa có GV phụ trách và xem sao kê StatementDto', (
    tester,
  ) async {
    await _pumpProfile(tester, UserRole.student);
    expect(find.text('Chưa có giáo viên phụ trách'), findsOneWidget);

    await tester.tap(find.text('Gói 10 buổi · còn 7 buổi'));
    await tester.pumpAndSettle();
    for (final text in [
      'Học phí:',
      'Đã đóng:',
      'Còn nợ:',
      '20/12/2026 · Chuyển khoản',
    ]) {
      expect(find.textContaining(text), findsOneWidget);
    }
  });

  testWidgets(
    'Giáo viên: có Link phòng học, không có Gói học, validate https',
    (tester) async {
      await _pumpProfile(tester, UserRole.teacher);
      expect(find.text('Link phòng học'), findsOneWidget);
      expect(find.text('Gói học & thanh toán'), findsNothing);
      expect(find.text('IELTS'), findsOneWidget);

      await tester.enterText(
        find.widgetWithText(TextFormField, 'Link phòng học (https://...)'),
        'http://x',
      );
      await tester.tap(find.text('Lưu link'));
      await tester.pump();
      expect(find.text('Link phải bắt đầu bằng https://'), findsOneWidget);
    },
  );

  testWidgets('Giáo viên: tải hồ sơ lỗi thì không hiện form lưu', (
    tester,
  ) async {
    await _pumpProfile(
      tester,
      UserRole.teacher,
      repo: _FakeProfileRepo(teacherProfileFails: true),
    );
    expect(find.text('Thử lại'), findsOneWidget);
    expect(find.text('Lưu hồ sơ'), findsNothing);
    expect(find.text('Lưu link'), findsNothing);
  });
}
