import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/core/network/api_error.dart';
import 'package:kemcap_mobile/features/auth/models/user_summary.dart';
import 'package:kemcap_mobile/features/auth/providers/auth_provider.dart';
import 'package:kemcap_mobile/features/scheduling/data/scheduling_repository.dart';
import 'package:kemcap_mobile/features/scheduling/models/scheduling_models.dart';
import 'package:kemcap_mobile/features/scheduling/presentation/student_home_tab.dart';
import 'package:kemcap_mobile/features/scheduling/providers/student_home_provider.dart';
import 'package:material_ui/material_ui.dart';

class _FakeAuthNotifier extends AuthNotifier {
  _FakeAuthNotifier(this._state);

  final AuthState _state;

  @override
  AuthState build() => _state;
}

class _FakeSchedulingRepository extends SchedulingRepository {
  _FakeSchedulingRepository({
    this.statusHandler,
    this.enrollments = const [],
    this.bookedSessions = const [],
    this.completedSessions = const [],
    this.myFeedback = const [],
    this.submitHandler,
  }) : super(Dio());

  Future<StudentStatusDto> Function()? statusHandler;
  List<EnrollmentDto> enrollments;
  List<SessionDto> bookedSessions;
  List<SessionDto> completedSessions;
  List<SessionFeedbackDto> myFeedback;
  Future<SessionFeedbackDto> Function({
    required String sessionId,
    required int stars,
    String? comment,
  })? submitHandler;

  int fetchStatusCalls = 0;
  int fetchEnrollmentsCalls = 0;
  int fetchSessionsCalls = 0;
  int fetchMyFeedbackCalls = 0;
  final List<({String sessionId, int stars, String? comment})> submittedArgs =
      [];

  @override
  Future<StudentStatusDto> fetchStudentStatus() async {
    fetchStatusCalls++;
    if (statusHandler != null) return statusHandler!();
    return const StudentStatusDto(prospect: false);
  }

  @override
  Future<List<EnrollmentDto>> fetchEnrollments({
    String? studentId,
    String? teacherId,
    EnrollmentStatus? status,
    EnrollmentSource? source,
    bool? teacherMissing,
  }) async {
    fetchEnrollmentsCalls++;
    return enrollments;
  }

  @override
  Future<List<SessionDto>> fetchSessions({
    DateTime? from,
    DateTime? to,
    String? teacherId,
    String? studentId,
    SessionStatus? status,
    bool? outcomePending,
    int? page,
    int? size,
  }) async {
    fetchSessionsCalls++;
    if (status == SessionStatus.booked) return bookedSessions;
    if (status == SessionStatus.completed) return completedSessions;
    return const [];
  }

  @override
  Future<List<SessionFeedbackDto>> fetchMyFeedback() async {
    fetchMyFeedbackCalls++;
    return myFeedback;
  }

  @override
  Future<SessionFeedbackDto> submitFeedback({
    required String sessionId,
    required int stars,
    String? comment,
  }) async {
    submittedArgs.add((sessionId: sessionId, stars: stars, comment: comment));
    if (submitHandler != null) {
      return submitHandler!(
        sessionId: sessionId,
        stars: stars,
        comment: comment,
      );
    }
    return SessionFeedbackDto(
      sessionId: sessionId,
      studentId: 'stu-1',
      teacherId: 'tch-1',
      stars: stars,
      comment: comment,
      createdAt: DateTime.utc(2026, 12, 20, 10),
    );
  }
}

final _fixedNow = DateTime.utc(2026, 12, 20, 10);

const _defaultUser = UserSummary(
  id: 'stu-1',
  email: 'nhat@kemcap.vn',
  fullName: 'Nguyễn Văn Nhật',
  role: UserRole.student,
  timezone: 'Asia/Ho_Chi_Minh',
);

EnrollmentDto _enrollment({
  required String id,
  required EnrollmentStatus status,
  required int remaining,
}) {
  return EnrollmentDto(
    id: id,
    studentId: 'stu-1',
    teacherId: 'tch-1',
    packageId: 'pkg-1',
    sessionsTotal: 12,
    sessionsReserved: 0,
    sessionsConsumed: 12 - remaining,
    sessionsRemaining: remaining,
    sessionMinutes: 60,
    status: status,
    source: EnrollmentSource.self,
    version: 1,
  );
}

SessionDto _session({
  required String id,
  required SessionStatus status,
  required DateTime startsAt,
  required DateTime endsAt,
  String? teacherName,
}) {
  return SessionDto(
    id: id,
    enrollmentId: 'enr-1',
    teacherId: 'tch-1',
    studentId: 'stu-1',
    startsAt: startsAt,
    endsAt: endsAt,
    status: status,
    version: 1,
    teacherName: teacherName,
  );
}

Future<void> _pumpHome(
  WidgetTester tester, {
  required _FakeSchedulingRepository repo,
  UserSummary user = _defaultUser,
  VoidCallback? onBookTap,
  VoidCallback? onPackagesTap,
  ValueChanged<SessionDto>? onSessionTap,
  VoidCallback? onNotificationsTap,
  VoidCallback? onProfileTap,
}) async {
  tester.view.physicalSize = const Size(800, 1600);
  tester.view.devicePixelRatio = 1.0;
  addTearDown(() {
    tester.view.resetPhysicalSize();
    tester.view.resetDevicePixelRatio();
  });

  await tester.pumpWidget(
    ProviderScope(
      overrides: [
        authProvider.overrideWith(
          () => _FakeAuthNotifier(AuthState(user: user, isInitialized: true)),
        ),
        schedulingRepositoryProvider.overrideWithValue(repo),
        schedulingClockProvider.overrideWithValue(() => _fixedNow),
      ],
      child: MaterialApp(
        home: StudentHomeTab(
          onBookTap: onBookTap,
          onPackagesTap: onPackagesTap,
          onSessionTap: onSessionTap,
          onNotificationsTap: onNotificationsTap,
          onProfileTap: onProfileTap,
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('cộng đúng buổi còn lại của các gói ACTIVE và giới hạn 3 buổi sắp tới theo giờ VN', (
    tester,
  ) async {
    SessionDto? tappedSession;
    var packagesTapped = false;

    final repo = _FakeSchedulingRepository(
      enrollments: [
        _enrollment(id: 'e1', status: EnrollmentStatus.active, remaining: 5),
        _enrollment(id: 'e2', status: EnrollmentStatus.active, remaining: 7),
        _enrollment(id: 'e3', status: EnrollmentStatus.exhausted, remaining: 0),
        _enrollment(id: 'e4', status: EnrollmentStatus.expired, remaining: 9),
        _enrollment(
          id: 'e5',
          status: EnrollmentStatus.pendingPayment,
          remaining: 10,
        ),
      ],
      bookedSessions: [
        _session(
          id: 'past',
          status: SessionStatus.booked,
          startsAt: DateTime.utc(2026, 12, 20, 8),
          endsAt: DateTime.utc(2026, 12, 20, 9),
          teacherName: 'Buổi cũ',
        ),
        _session(
          id: 's4',
          status: SessionStatus.booked,
          startsAt: DateTime.utc(2026, 12, 24, 12),
          endsAt: DateTime.utc(2026, 12, 24, 13),
          teacherName: 'Cô Bốn',
        ),
        _session(
          id: 's2',
          status: SessionStatus.booked,
          startsAt: DateTime.utc(2026, 12, 22, 12),
          endsAt: DateTime.utc(2026, 12, 22, 13),
          teacherName: 'Cô Hai',
        ),
        _session(
          id: 's1',
          status: SessionStatus.booked,
          startsAt: DateTime.utc(2026, 12, 21, 12),
          endsAt: DateTime.utc(2026, 12, 21, 13),
          teacherName: 'Cô Một',
        ),
        _session(
          id: 's3',
          status: SessionStatus.booked,
          startsAt: DateTime.utc(2026, 12, 23, 12),
          endsAt: DateTime.utc(2026, 12, 23, 13),
          teacherName: 'Cô Ba',
        ),
      ],
    );

    await _pumpHome(
      tester,
      repo: repo,
      onSessionTap: (s) => tappedSession = s,
      onPackagesTap: () => packagesTapped = true,
    );

    expect(find.text('12'), findsOneWidget);
    expect(find.text('2 gói đang dùng'), findsOneWidget);
    expect(find.text('Đang dùng'), findsOneWidget);

    // Giờ UTC 12:00 -> UTC+7 là 19:00.
    expect(find.text('21/12/2026 19:00'), findsOneWidget);
    expect(find.text('22/12/2026 19:00'), findsOneWidget);
    expect(find.text('23/12/2026 19:00'), findsOneWidget);
    expect(find.text('24/12/2026 19:00'), findsNothing);
    expect(find.textContaining('Buổi cũ'), findsNothing);

    await tester.tap(find.text('21/12/2026 19:00'));
    await tester.pump();
    expect(tappedSession?.id, 's1');

    await tester.tap(find.text('Xem gói học'));
    await tester.pump();
    expect(packagesTapped, isTrue);
  });

  testWidgets('hiển thị trạng thái rỗng khi chưa có gói active và buổi sắp tới', (
    tester,
  ) async {
    var bookTapped = false;
    final repo = _FakeSchedulingRepository();

    await _pumpHome(tester, repo: repo, onBookTap: () => bookTapped = true);

    expect(find.text('Chưa có gói đang dùng.'), findsOneWidget);
    expect(find.text('Chưa có buổi nào.'), findsOneWidget);
    expect(find.text('Không có buổi học nào cần đánh giá.'), findsOneWidget);

    await tester.tap(find.text('Đặt lịch'));
    await tester.pump();
    expect(bookTapped, isTrue);
  });

  testWidgets('PROSPECT có gói chờ duyệt hiện hướng dẫn và không gọi dư API buổi/gói/feedback', (
    tester,
  ) async {
    var notificationsTapped = false;
    var profileTapped = false;
    final repo = _FakeSchedulingRepository(
      statusHandler: () async => const StudentStatusDto(
        prospect: true,
        pendingSelfEnrollmentId: 'enr-p',
        pendingPackageName: 'Giao tiếp 10 buổi',
      ),
    );

    await _pumpHome(
      tester,
      repo: repo,
      onNotificationsTap: () => notificationsTapped = true,
      onProfileTap: () => profileTapped = true,
    );

    expect(find.text('Chào mừng Nguyễn Văn Nhật'), findsOneWidget);
    expect(find.text('Chờ thanh toán'), findsOneWidget);
    expect(
      find.text(
        'Gói "Giao tiếp 10 buổi" của bạn đang chờ kích hoạt sau khi thanh toán.',
      ),
      findsOneWidget,
    );
    expect(find.text('Làm test thử'), findsOneWidget);
    expect(find.text('Xem gói mở bán'), findsOneWidget);
    expect(find.text('Yêu cầu tư vấn'), findsOneWidget);

    expect(repo.fetchSessionsCalls, 0);
    expect(repo.fetchEnrollmentsCalls, 0);
    expect(repo.fetchMyFeedbackCalls, 0);

    await tester.tap(find.text('Xem thông báo'));
    await tester.tap(find.text('Mở hồ sơ cá nhân'));
    expect(notificationsTapped, isTrue);
    expect(profileTapped, isTrue);
  });

  testWidgets('PROSPECT không có gói chờ duyệt ẩn badge Chờ thanh toán', (
    tester,
  ) async {
    final repo = _FakeSchedulingRepository(
      statusHandler: () async => const StudentStatusDto(prospect: true),
    );

    await _pumpHome(tester, repo: repo);

    expect(find.text('Chào mừng Nguyễn Văn Nhật'), findsOneWidget);
    expect(find.text('Chờ thanh toán'), findsNothing);
    expect(repo.fetchSessionsCalls, 0);
  });

  testWidgets('lọc đúng cửa sổ 7 ngày, khóa nút gửi khi 0 sao và gửi đánh giá thành công', (
    tester,
  ) async {
    final repo = _FakeSchedulingRepository(
      completedSessions: [
        _session(
          id: 'to-rate',
          status: SessionStatus.completed,
          startsAt: DateTime.utc(2026, 12, 18, 12),
          endsAt: DateTime.utc(2026, 12, 18, 13),
        ),
        _session(
          id: 'already-rated',
          status: SessionStatus.completed,
          startsAt: DateTime.utc(2026, 12, 19, 12),
          endsAt: DateTime.utc(2026, 12, 19, 13),
        ),
        _session(
          id: 'expired',
          status: SessionStatus.completed,
          startsAt: DateTime.utc(2026, 12, 12, 12),
          endsAt: DateTime.utc(2026, 12, 12, 13),
        ),
      ],
      myFeedback: [
        SessionFeedbackDto(
          sessionId: 'already-rated',
          studentId: 'stu-1',
          teacherId: 'tch-1',
          stars: 4,
          createdAt: DateTime.utc(2026, 12, 19, 14),
        ),
      ],
    );

    await _pumpHome(tester, repo: repo);

    expect(find.byKey(const ValueKey('feedback_card_to-rate')), findsOneWidget);
    expect(
      find.byKey(const ValueKey('feedback_card_already-rated')),
      findsNothing,
    );
    expect(find.byKey(const ValueKey('feedback_card_expired')), findsNothing);

    final submitFinder = find.byKey(const ValueKey('feedback_submit_to-rate'));
    expect(tester.widget<FilledButton>(submitFinder).onPressed, isNull);

    await tester.tap(find.byKey(const ValueKey('feedback_star_to-rate_5')));
    await tester.enterText(
      find.byKey(const ValueKey('feedback_comment_to-rate')),
      'Giáo viên nhiệt tình',
    );
    await tester.pump();
    expect(tester.widget<FilledButton>(submitFinder).onPressed, isNotNull);

    await tester.tap(submitFinder);
    await tester.pumpAndSettle();

    expect(repo.submittedArgs.single.sessionId, 'to-rate');
    expect(repo.submittedArgs.single.stars, 5);
    expect(repo.submittedArgs.single.comment, 'Giáo viên nhiệt tình');
    expect(find.text('Cảm ơn bạn đã đánh giá buổi học!'), findsOneWidget);
    expect(find.text('Không có buổi học nào cần đánh giá.'), findsOneWidget);
  });

  testWidgets('xử lý 409 FEEDBACK_EXISTS đồng bộ lại danh sách và ẩn card', (
    tester,
  ) async {
    final repo = _FakeSchedulingRepository(
      completedSessions: [
        _session(
          id: 'dup',
          status: SessionStatus.completed,
          startsAt: DateTime.utc(2026, 12, 19, 12),
          endsAt: DateTime.utc(2026, 12, 19, 13),
        ),
      ],
    );
    repo.submitHandler = ({
      required String sessionId,
      required int stars,
      String? comment,
    }) async {
      repo.myFeedback = [
        SessionFeedbackDto(
          sessionId: sessionId,
          studentId: 'stu-1',
          teacherId: 'tch-1',
          stars: stars,
          createdAt: _fixedNow,
        ),
      ];
      throw const ApiError(
        status: 409,
        code: 'FEEDBACK_EXISTS',
        message: 'Conflict',
      );
    };

    await _pumpHome(tester, repo: repo);
    expect(repo.fetchMyFeedbackCalls, 1);

    await tester.tap(find.byKey(const ValueKey('feedback_star_dup_4')));
    await tester.pump();
    await tester.tap(find.byKey(const ValueKey('feedback_submit_dup')));
    await tester.pumpAndSettle();

    expect(repo.fetchMyFeedbackCalls, 2);
    expect(find.text('Bạn đã đánh giá buổi học này.'), findsOneWidget);
    expect(find.byKey(const ValueKey('feedback_card_dup')), findsNothing);
  });

  testWidgets('xử lý 422 FEEDBACK_WINDOW_CLOSED báo lỗi và ẩn card', (
    tester,
  ) async {
    final repo = _FakeSchedulingRepository(
      completedSessions: [
        _session(
          id: 'late',
          status: SessionStatus.completed,
          startsAt: DateTime.utc(2026, 12, 19, 12),
          endsAt: DateTime.utc(2026, 12, 19, 13),
        ),
      ],
      submitHandler: ({
        required String sessionId,
        required int stars,
        String? comment,
      }) async => throw const ApiError(
        status: 422,
        code: 'FEEDBACK_WINDOW_CLOSED',
        message: '',
      ),
    );

    await _pumpHome(tester, repo: repo);

    await tester.tap(find.byKey(const ValueKey('feedback_star_late_3')));
    await tester.pump();
    await tester.tap(find.byKey(const ValueKey('feedback_submit_late')));
    await tester.pumpAndSettle();

    expect(
      find.text('Đã quá 7 ngày nên không đánh giá được nữa.'),
      findsOneWidget,
    );
    expect(find.byKey(const ValueKey('feedback_card_late')), findsNothing);
  });

  testWidgets('lỗi mạng khi tải ban đầu hiện nút Thử lại và tải lại thành công', (
    tester,
  ) async {
    var fail = true;
    final repo = _FakeSchedulingRepository(
      statusHandler: () async {
        if (fail) {
          throw const ApiError(
            status: 0,
            code: 'NETWORK_ERROR',
            message: 'Không thể kết nối máy chủ.',
            isNetworkError: true,
          );
        }
        return const StudentStatusDto(prospect: false);
      },
      enrollments: [
        _enrollment(id: 'e1', status: EnrollmentStatus.active, remaining: 4),
      ],
    );

    await _pumpHome(tester, repo: repo);
    expect(find.text('Không thể kết nối máy chủ.'), findsOneWidget);
    expect(find.text('Thử lại'), findsOneWidget);

    fail = false;
    await tester.tap(find.text('Thử lại'));
    await tester.pumpAndSettle();

    expect(find.text('4'), findsOneWidget);
    expect(find.text('1 gói đang dùng'), findsOneWidget);
  });

  testWidgets('kéo xuống RefreshIndicator tải lại dữ liệu mới', (tester) async {
    final repo = _FakeSchedulingRepository(
      enrollments: [
        _enrollment(id: 'e1', status: EnrollmentStatus.active, remaining: 3),
      ],
    );

    await _pumpHome(tester, repo: repo);
    expect(find.text('3'), findsOneWidget);

    repo.enrollments = [
      _enrollment(id: 'e1', status: EnrollmentStatus.active, remaining: 9),
    ];
    await tester.fling(find.byType(ListView), const Offset(0, 300), 1000);
    await tester.pumpAndSettle();

    expect(repo.fetchStatusCalls, 2);
    expect(find.text('9'), findsOneWidget);
  });
}
