import 'dart:async';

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

class _NarrowStatementRepo extends _FakeProfileRepo {
  @override
  Future<StatementDto> fetchStatement(String enrollmentId) async =>
      StatementDto(
        enrollmentId: enrollmentId,
        amountDueVnd: 120000000,
        amountPaidVnd: 95000000,
        debtVnd: 25000000,
        payments: [
          PaymentItem(
            id: 'pm1',
            amountVnd: 95000000,
            paidAt: '2026-12-20',
            method: PaymentMethod.bankTransfer,
            adjustment: true,
            recordedBy: 'a1',
            recordedAt: DateTime.utc(2026, 12, 20),
          ),
        ],
      );
}

class _FakeAuth extends AuthNotifier {
  _FakeAuth(this.user);

  final UserSummary user;

  @override
  AuthState build() => AuthState(user: user, isInitialized: true);

  @override
  Future<void> reloadMe() async {
    if (reloaded != null) setUser(reloaded!);
  }

  /// Dữ liệu server trả về ở lần `reloadMe()` kế tiếp.
  UserSummary? reloaded;
  int logoutCalls = 0;
  final Completer<void> pendingLogout = Completer();

  void setUser(UserSummary next) =>
      state = AuthState(user: next, isInitialized: true);

  @override
  Future<void> logout() {
    logoutCalls++;
    return pendingLogout.future;
  }
}

class _FakeProfileRepo extends ProfileRepository {
  _FakeProfileRepo({this.teacherProfileFails = false}) : super(Dio());

  bool teacherProfileFails;
  int teacherCalls = 0;
  int updateProfileCalls = 0;
  Completer<void>? pendingUpdateMe;
  TeacherProfileDto profile = TeacherProfileDto(
    userId: 'u1',
    specialties: ['IELTS'],
  );
  String? updatedPhone;

  @override
  Future<void> updateMe(UpdateMeRequest req) async {
    updatedPhone = req.toJson()['phone'] as String?;
    await pendingUpdateMe?.future;
  }

  @override
  Future<TeacherProfileDto> updateTeacherProfile(
    String teacherId,
    UpdateTeacherProfileRequest req,
  ) async {
    updateProfileCalls++;
    return profile;
  }

  @override
  Future<TeacherProfileDto> updateMeetingUrl(
    String teacherId,
    String? meetingUrl,
  ) async => profile;

  @override
  Future<AssignedTeacherDto?> fetchMyTeacher() async {
    teacherCalls++;
    return null;
  }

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
    return profile;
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

  _FakeAuth authOf(WidgetTester tester) =>
      ProviderScope.containerOf(tester.element(find.byType(ProfileTab)))
              .read(authProvider.notifier)
          as _FakeAuth;

  UserSummary user(String id, {String name = 'Người dùng', String? phone}) =>
      UserSummary(
        id: id,
        email: 'u@kemcap.test',
        fullName: name,
        phone: phone,
        role: UserRole.student,
        timezone: 'Asia/Ho_Chi_Minh',
      );

  final bioField = find.widgetWithText(TextFormField, 'Giới thiệu');
  final specialtiesField = find.widgetWithText(
    TextFormField,
    'Chuyên môn (phân cách bằng dấu phẩy)',
  );
  final urlField = find.widgetWithText(
    TextFormField,
    'Link phòng học (https://...)',
  );

  testWidgets('Đổi tài khoản học viên thì tải lại giáo viên phụ trách', (
    tester,
  ) async {
    final repo = await _pumpProfile(tester, UserRole.student);
    expect(repo.teacherCalls, 1);
    authOf(tester).setUser(user('u2'));
    await tester.pumpAndSettle();
    expect(repo.teacherCalls, 2);
  });

  testWidgets('Đổi tài khoản khi đang lưu thì không báo kết quả cho user mới', (
    tester,
  ) async {
    final repo = _FakeProfileRepo()..pendingUpdateMe = Completer();
    await _pumpProfile(tester, UserRole.student, repo: repo);
    await tester.tap(find.text('Lưu'));
    await tester.pump();
    authOf(tester).setUser(user('u2'));
    await tester.pumpAndSettle();
    repo.pendingUpdateMe!.complete();
    await tester.pumpAndSettle();
    expect(find.byType(SnackBar), findsNothing);
    expect(tester.takeException(), isNull);
  });

  testWidgets('Lưu xong điền giá trị server; dữ liệu mới không đè ô sửa dở', (
    tester,
  ) async {
    await _pumpProfile(tester, UserRole.student);
    final auth = authOf(tester)
      ..reloaded = user('u1', name: 'Tên mới', phone: '0912345678');
    await tester.enterText(phoneField, '0912 345 678');
    await tester.tap(find.text('Lưu'));
    await tester.pumpAndSettle();
    expect(find.text('0912345678'), findsOneWidget);
    expect(find.text('Tên mới'), findsOneWidget);
    expect(find.text('Đã lưu thông tin.'), findsOneWidget);

    await tester.enterText(phoneField, '0999');
    auth.setUser(user('u1', name: 'Tên khác', phone: '0900000000'));
    await tester.pumpAndSettle();
    expect(find.text('0999'), findsOneWidget);
    expect(find.text('Tên khác'), findsOneWidget);
  });

  testWidgets('Giáo viên: chặn lưu khi vượt giới hạn backend', (tester) async {
    final repo = await _pumpProfile(tester, UserRole.teacher);
    Future<void> save() async {
      await tester.tap(find.text('Lưu hồ sơ'));
      await tester.pumpAndSettle();
    }

    await tester.enterText(bioField, 'a' * 5001);
    await tester.enterText(specialtiesField, List.filled(21, 'x').join(','));
    await save();
    expect(find.text('Tối đa 5000 ký tự.'), findsOneWidget);
    expect(find.text('Tối đa 20 chuyên môn.'), findsOneWidget);

    await tester.enterText(specialtiesField, 'x' * 101);
    await save();
    expect(find.text('Mỗi chuyên môn tối đa 100 ký tự.'), findsOneWidget);
    expect(repo.updateProfileCalls, 0);

    await tester.enterText(bioField, 'a' * 5000);
    await tester.enterText(specialtiesField, List.filled(20, 'x').join(','));
    await save();
    expect(repo.updateProfileCalls, 1);
  });

  testWidgets('Giáo viên: lưu xong tải lại hồ sơ, giữ link đang sửa dở', (
    tester,
  ) async {
    final repo = await _pumpProfile(tester, UserRole.teacher);
    await tester.enterText(bioField, 'Bio nhập');
    await tester.enterText(urlField, 'https://dang-sua');
    repo.profile = TeacherProfileDto(
      userId: 'u1',
      bio: 'Bio từ server',
      specialties: ['IELTS'],
      meetingUrl: 'https://server',
    );
    await tester.tap(find.text('Lưu hồ sơ'));
    await tester.pumpAndSettle();
    expect(find.text('Bio từ server'), findsOneWidget);
    expect(find.text('https://dang-sua'), findsOneWidget);

    // Tải lại lỗi thì form vẫn còn.
    repo.teacherProfileFails = true;
    await tester.tap(find.text('Lưu link'));
    await tester.pumpAndSettle();
    expect(find.text('https://dang-sua'), findsOneWidget);
    expect(find.text('Lưu hồ sơ'), findsOneWidget);
  });

  testWidgets('Sao kê không tràn ngang trên màn hình hẹp 360x800', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(360, 800);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    final repo = _NarrowStatementRepo();
    final user = UserSummary(
      id: 'u1',
      email: 'u@kemcap.test',
      fullName: 'Người dùng',
      role: UserRole.student,
      timezone: 'Asia/Ho_Chi_Minh',
    );
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          authProvider.overrideWith(() => _FakeAuth(user)),
          profileRepositoryProvider.overrideWithValue(repo),
        ],
        child: const MaterialApp(home: ProfileTab()),
      ),
    );
    await tester.pumpAndSettle();

    final tile = find.text('Gói 10 buổi · còn 7 buổi');
    await tester.ensureVisible(tile);
    await tester.tap(tile);
    await tester.pumpAndSettle();

    expect(find.textContaining('(Điều chỉnh)'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('Đăng xuất: khóa nút trong lúc chờ', (tester) async {
    await _pumpProfile(tester, UserRole.student);
    final auth = authOf(tester);
    final button = find.widgetWithText(OutlinedButton, 'Đăng xuất');
    await tester.tap(button);
    await tester.tap(button, warnIfMissed: false);
    await tester.pumpAndSettle();
    expect(find.byType(AlertDialog), findsOneWidget);
    await tester.tap(find.widgetWithText(FilledButton, 'Đăng xuất'));
    await tester.pumpAndSettle();
    expect(tester.widget<OutlinedButton>(button).onPressed, isNull);
    await tester.tap(button);
    await tester.pumpAndSettle();
    expect(find.byType(AlertDialog), findsNothing);
    expect(auth.logoutCalls, 1);
    auth.pendingLogout.complete();
    await tester.pumpAndSettle();
  });
}
