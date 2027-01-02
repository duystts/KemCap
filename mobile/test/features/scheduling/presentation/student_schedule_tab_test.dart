import 'dart:async';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/core/network/api_error.dart';
import 'package:kemcap_mobile/core/utils/date_time_utils.dart';
import 'package:kemcap_mobile/features/auth/models/user_summary.dart';
import 'package:kemcap_mobile/features/auth/providers/auth_provider.dart';
import 'package:kemcap_mobile/features/profile/data/profile_repository.dart';
import 'package:kemcap_mobile/features/profile/models/profile_models.dart';
import 'package:kemcap_mobile/features/scheduling/data/scheduling_repository.dart';
import 'package:kemcap_mobile/features/scheduling/models/scheduling_models.dart';
import 'package:kemcap_mobile/features/scheduling/presentation/student_schedule_tab.dart';
import 'package:kemcap_mobile/features/scheduling/presentation/widgets/session_detail_sheet.dart';
import 'package:kemcap_mobile/features/scheduling/presentation/widgets/session_feedback_card.dart';
import 'package:kemcap_mobile/features/scheduling/presentation/widgets/slot_picker.dart';
import 'package:kemcap_mobile/features/scheduling/providers/student_home_provider.dart';
import 'package:kemcap_mobile/features/scheduling/providers/student_schedule_provider.dart';
import 'package:material_ui/material_ui.dart';

class _FakeAuthNotifier extends AuthNotifier {
  _FakeAuthNotifier(this._initial);

  final AuthState _initial;

  @override
  AuthState build() => _initial;

  void setAuthState(AuthState next) => state = next;
}

class _FakeSchedulingRepository extends SchedulingRepository {
  _FakeSchedulingRepository({
    this.enrollmentsHandler,
    this.sessionsHandler,
    this.myFeedbackHandler,
    this.slotsHandler,
    this.bookHandler,
    this.cancelPreviewHandler,
    this.cancelHandler,
    this.rescheduleHandler,
    this.submitFeedbackHandler,
  }) : super(Dio());

  Future<List<EnrollmentDto>> Function(String? studentId)? enrollmentsHandler;
  Future<List<SessionDto>> Function({
    String? studentId,
    SessionStatus? status,
    DateTime? from,
    int? page,
    int? size,
  })? sessionsHandler;
  Future<List<SessionFeedbackDto>> Function()? myFeedbackHandler;
  Future<List<SlotDto>> Function({
    required String enrollmentId,
    DateTime? from,
    DateTime? to,
  })? slotsHandler;
  Future<SessionDto> Function({
    required String enrollmentId,
    required DateTime startsAt,
  })? bookHandler;
  Future<CancelPreviewDto> Function(String sessionId)? cancelPreviewHandler;
  Future<SessionDto> Function({required String sessionId, String? reason})?
  cancelHandler;
  Future<SessionDto> Function({
    required String sessionId,
    required DateTime newStartsAt,
  })? rescheduleHandler;
  Future<SessionFeedbackDto> Function({
    required String sessionId,
    required int stars,
    String? comment,
  })? submitFeedbackHandler;
  int fetchEnrollmentsCalls = 0;
  int fetchSessionsCalls = 0;
  int fetchMyFeedbackCalls = 0;
  int fetchSlotsCalls = 0;
  int bookCalls = 0;
  int cancelPreviewCalls = 0;
  int cancelCalls = 0;
  int rescheduleCalls = 0;
  int submitFeedbackCalls = 0;
  int fetchStatusCalls = 0;

  final List<({String enrollmentId, DateTime? from, DateTime? to})> slotQueries =
      [];
  final List<({String sessionId, String? reason})> cancelArgs = [];
  final List<({String sessionId, DateTime newStartsAt})> rescheduleArgs = [];
  final List<({String enrollmentId, DateTime startsAt})> bookArgs = [];

  @override
  Future<StudentStatusDto> fetchStudentStatus() async {
    fetchStatusCalls++;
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
    if (enrollmentsHandler != null) return enrollmentsHandler!(studentId);
    return const [];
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
    if (sessionsHandler != null) {
      return sessionsHandler!(
        studentId: studentId,
        status: status,
        from: from,
        page: page,
        size: size,
      );
    }
    return const [];
  }

  @override
  Future<List<SessionFeedbackDto>> fetchMyFeedback() async {
    fetchMyFeedbackCalls++;
    if (myFeedbackHandler != null) return myFeedbackHandler!();
    return const [];
  }

  @override
  Future<List<SlotDto>> fetchSlots({
    required String enrollmentId,
    DateTime? from,
    DateTime? to,
  }) async {
    fetchSlotsCalls++;
    slotQueries.add((enrollmentId: enrollmentId, from: from, to: to));
    if (slotsHandler != null) {
      return slotsHandler!(enrollmentId: enrollmentId, from: from, to: to);
    }
    return const [];
  }

  @override
  Future<SessionDto> bookSession({
    required String enrollmentId,
    required DateTime startsAt,
  }) async {
    bookCalls++;
    bookArgs.add((enrollmentId: enrollmentId, startsAt: startsAt));
    if (bookHandler != null) {
      return bookHandler!(enrollmentId: enrollmentId, startsAt: startsAt);
    }
    return _session(
      id: 'ses-booked-new',
      enrollmentId: enrollmentId,
      startsAt: startsAt,
      endsAt: startsAt.add(const Duration(hours: 1)),
    );
  }

  @override
  Future<CancelPreviewDto> previewCancelSession(String sessionId) async {
    cancelPreviewCalls++;
    if (cancelPreviewHandler != null) return cancelPreviewHandler!(sessionId);
    return CancelPreviewDto(
      willConsume: false,
      cutoffAt: _fixedNow.add(const Duration(hours: 12)),
    );
  }

  @override
  Future<SessionDto> cancelSession(String sessionId, {String? reason}) async {
    cancelCalls++;
    cancelArgs.add((sessionId: sessionId, reason: reason));
    if (cancelHandler != null) {
      return cancelHandler!(sessionId: sessionId, reason: reason);
    }
    return _session(
      id: sessionId,
      startsAt: _fixedNow.add(const Duration(days: 2)),
      endsAt: _fixedNow.add(const Duration(days: 2, hours: 1)),
      status: SessionStatus.cancelledOnTime,
      cancelReason: reason,
    );
  }

  @override
  Future<SessionDto> rescheduleSession({
    required String sessionId,
    required DateTime newStartsAt,
  }) async {
    rescheduleCalls++;
    rescheduleArgs.add((sessionId: sessionId, newStartsAt: newStartsAt));
    if (rescheduleHandler != null) {
      return rescheduleHandler!(sessionId: sessionId, newStartsAt: newStartsAt);
    }
    return _session(
      id: 'ses-rescheduled',
      startsAt: newStartsAt,
      endsAt: newStartsAt.add(const Duration(hours: 1)),
    );
  }

  @override
  Future<SessionFeedbackDto> submitFeedback({
    required String sessionId,
    required int stars,
    String? comment,
  }) async {
    submitFeedbackCalls++;
    if (submitFeedbackHandler != null) {
      return submitFeedbackHandler!(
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
      createdAt: _fixedNow,
    );
  }
}

final _fixedNow = DateTime.utc(2026, 12, 20, 10);

const _userA = UserSummary(
  id: 'stu-1',
  email: 'nhat@kemcap.vn',
  fullName: 'Nguyễn Văn Nhật',
  role: UserRole.student,
  timezone: 'Asia/Ho_Chi_Minh',
);

const _userB = UserSummary(
  id: 'stu-2',
  email: 'khac@kemcap.vn',
  fullName: 'Học Viên Khác',
  role: UserRole.student,
  timezone: 'Asia/Ho_Chi_Minh',
);

EnrollmentDto _enrollment({
  String id = 'enr-1',
  String studentId = 'stu-1',
  EnrollmentStatus status = EnrollmentStatus.active,
  int remaining = 8,
  int total = 12,
  int sessionMinutes = 60,
  DateTime? expiresAt,
}) {
  return EnrollmentDto(
    id: id,
    studentId: studentId,
    teacherId: 'tch-1',
    packageId: 'pkg-1',
    sessionsTotal: total,
    sessionsReserved: 1,
    sessionsConsumed: total - remaining - 1 < 0 ? 0 : total - remaining - 1,
    sessionsRemaining: remaining,
    sessionMinutes: sessionMinutes,
    expiresAt: expiresAt,
    status: status,
    source: EnrollmentSource.self,
    version: 1,
  );
}

SessionDto _session({
  required String id,
  String enrollmentId = 'enr-1',
  String studentId = 'stu-1',
  required DateTime startsAt,
  required DateTime endsAt,
  SessionStatus status = SessionStatus.booked,
  String? cancelReason,
  InterruptionDecision? interruptionDecision,
}) {
  return SessionDto(
    id: id,
    enrollmentId: enrollmentId,
    teacherId: 'tch-1',
    studentId: studentId,
    startsAt: startsAt,
    endsAt: endsAt,
    status: status,
    cancelReason: cancelReason,
    interruptionDecision: interruptionDecision,
    version: 1,
  );
}

SlotDto _slot(DateTime startsAt, {int minutes = 60}) {
  return SlotDto(
    startsAt: startsAt,
    endsAt: startsAt.add(Duration(minutes: minutes)),
  );
}
class _FakeProfileRepository extends ProfileRepository {
  _FakeProfileRepository() : super(Dio());

  @override
  Future<AssignedTeacherDto?> fetchMyTeacher() async => null;
}

Future<({ProviderContainer container, _FakeAuthNotifier authNotifier})>
_pumpScheduleTab(
  WidgetTester tester, {
  required _FakeSchedulingRepository repo,
  UserSummary? user = _userA,
  int initialTabIndex = 0,
  ValueChanged<SessionDto>? onJoinTap,
  DateTime? now,
}) async {
  final authNotifier = _FakeAuthNotifier(
    AuthState(isInitialized: true, user: user),
  );
  final container = ProviderContainer(
    overrides: [
      authProvider.overrideWith(() => authNotifier),
      schedulingRepositoryProvider.overrideWithValue(repo),
      profileRepositoryProvider.overrideWithValue(_FakeProfileRepository()),
      schedulingClockProvider.overrideWithValue(() => now ?? _fixedNow),
    ],
  );
  addTearDown(container.dispose);

  await tester.pumpWidget(
    UncontrolledProviderScope(
      container: container,
      child: MaterialApp(
        home: StudentScheduleTab(
          initialTabIndex: initialTabIndex,
          onJoinTap: onJoinTap,
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
  return (container: container, authNotifier: authNotifier);
}

void main() {
  group('StudentScheduleTab - danh sách buổi & phân trang', () {
    testWidgets('tách đúng Sắp tới (tăng dần) và Lịch sử (giảm dần, gồm cả BOOKED quá hạn)', (
      tester,
    ) async {
      final upcomingLate = _session(
        id: 'ses-up-2',
        startsAt: _fixedNow.add(const Duration(days: 3)),
        endsAt: _fixedNow.add(const Duration(days: 3, hours: 1)),
      );
      final upcomingSoon = _session(
        id: 'ses-up-1',
        startsAt: _fixedNow.add(const Duration(days: 1)),
        endsAt: _fixedNow.add(const Duration(days: 1, hours: 1)),
      );
      final pastBooked = _session(
        id: 'ses-past-booked',
        startsAt: _fixedNow.subtract(const Duration(hours: 2)),
        endsAt: _fixedNow.subtract(const Duration(hours: 1)),
      );
      final completed = _session(
        id: 'ses-completed',
        startsAt: _fixedNow.subtract(const Duration(days: 2)),
        endsAt: _fixedNow.subtract(const Duration(days: 2)).add(
          const Duration(hours: 1),
        ),
        status: SessionStatus.completed,
      );
      final cancelled = _session(
        id: 'ses-cancelled',
        startsAt: _fixedNow.subtract(const Duration(days: 5)),
        endsAt: _fixedNow.subtract(const Duration(days: 5)).add(
          const Duration(hours: 1),
        ),
        status: SessionStatus.cancelledOnTime,
        cancelReason: 'Bận việc riêng',
      );
      final interrupted = _session(
        id: 'ses-interrupted',
        startsAt: _fixedNow.subtract(const Duration(days: 4)),
        endsAt: _fixedNow.subtract(const Duration(days: 4)).add(
          const Duration(hours: 1),
        ),
        status: SessionStatus.interrupted,
        interruptionDecision: InterruptionDecision.makeUp,
      );

      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async => [
          upcomingLate,
          upcomingSoon,
          pastBooked,
          completed,
          cancelled,
          interrupted,
        ],
      );

      await _pumpScheduleTab(tester, repo: repo);

      expect(find.text('Sắp tới (2)'), findsOneWidget);
      expect(find.text('Lịch sử (4)'), findsOneWidget);

      final dySoon = tester
          .getTopLeft(find.byKey(const ValueKey('session_card_ses-up-1')))
          .dy;
      final dyLate = tester
          .getTopLeft(find.byKey(const ValueKey('session_card_ses-up-2')))
          .dy;
      expect(dySoon, lessThan(dyLate));

      await tester.tap(find.byKey(const ValueKey('filter_history')));
      await tester.pumpAndSettle();

      final dyPastBooked = tester
          .getTopLeft(
            find.byKey(const ValueKey('session_card_ses-past-booked')),
          )
          .dy;
      final dyCompleted = tester
          .getTopLeft(find.byKey(const ValueKey('session_card_ses-completed')))
          .dy;
      final dyInterrupted = tester
          .getTopLeft(
            find.byKey(const ValueKey('session_card_ses-interrupted')),
          )
          .dy;
      final dyCancelled = tester
          .getTopLeft(find.byKey(const ValueKey('session_card_ses-cancelled')))
          .dy;
      expect(dyPastBooked, lessThan(dyCompleted));
      expect(dyCompleted, lessThan(dyInterrupted));
      expect(dyInterrupted, lessThan(dyCancelled));
    });

    testWidgets('trạng thái rỗng ở Sắp tới có nút Đặt lịch ngay chuyển sang tab Đặt lịch', (
      tester,
    ) async {
      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => const [],
      );

      await _pumpScheduleTab(tester, repo: repo);

      expect(find.text('Bạn chưa có buổi học sắp tới.'), findsOneWidget);
      await tester.tap(find.byKey(const ValueKey('empty_upcoming_book_cta')));
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('no_active_enrollment_card')),
        findsOneWidget,
      );
      expect(find.text('Bạn chưa có gói học nào khả dụng'), findsOneWidget);
    });

    testWidgets('loadMoreSessions tải trang 1 theo thứ tự startsAt ASC của BE, gộp trùng id và ẩn nút khi < 200', (
      tester,
    ) async {
      // Khớp BE SessionRepository.search (ORDER BY startsAt ASC): trang 0 chứa 200 buổi cũ nhất.
      final page0 = List.generate(
        kSchedulePageSize,
        (i) => _session(
          id: 'ses-p0-$i',
          startsAt: _fixedNow
              .subtract(const Duration(days: 300))
              .add(Duration(hours: i)),
          endsAt: _fixedNow
              .subtract(const Duration(days: 300))
              .add(Duration(hours: i + 1)),
          status: SessionStatus.completed,
        ),
      );
      final pagesRequested = <int?>[];
      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async {
          if (status == SessionStatus.booked && from != null) return const [];
          pagesRequested.add(page);
          if (page == 0) return page0;
          return [
            page0.last,
            _session(
              id: 'ses-p1-newer',
              startsAt: _fixedNow.subtract(const Duration(days: 1)),
              endsAt: _fixedNow.subtract(const Duration(days: 1)).add(
                const Duration(hours: 1),
              ),
              status: SessionStatus.completed,
            ),
          ];
        },
      );

      final ctx = await _pumpScheduleTab(tester, repo: repo);
      await tester.tap(find.byKey(const ValueKey('filter_history')));
      await tester.pumpAndSettle();

      var data = ctx.container.read(studentScheduleProvider).requireValue;
      expect(data.hasMoreSessions, isTrue);
      expect(data.allSessions, hasLength(kSchedulePageSize));

      await ctx.container
          .read(studentScheduleProvider.notifier)
          .loadMoreSessions();
      await tester.pumpAndSettle();

      data = ctx.container.read(studentScheduleProvider).requireValue;
      expect(pagesRequested, [0, 1]);
      expect(data.allSessions, hasLength(kSchedulePageSize + 1));
      expect(data.hasMoreSessions, isFalse);
      expect(
        find.byKey(const ValueKey('load_more_sessions_button')),
        findsNothing,
      );
    });
  });

  group('StudentScheduleTab - đặt lịch 30 ngày & mã lỗi', () {
    testWidgets('SlotPicker hiển thị 30 ngày, query UTC đúng múi giờ VN và reset slot khi đổi gói', (
      tester,
    ) async {
      final slotStart = DateTime.utc(2026, 12, 20, 12);
      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [
          _enrollment(id: 'enr-1', remaining: 5, sessionMinutes: 60),
          _enrollment(id: 'enr-2', remaining: 0, sessionMinutes: 45),
        ],
        slotsHandler: ({required enrollmentId, from, to}) async {
          if (enrollmentId == 'enr-1') return [_slot(slotStart)];
          return [_slot(slotStart.add(const Duration(hours: 2)), minutes: 45)];
        },
      );

      await _pumpScheduleTab(tester, repo: repo, initialTabIndex: 1);

      final today = DateTimeUtils.todayDateString(
        now: _fixedNow,
        timeZone: 'Asia/Ho_Chi_Minh',
      );
      final day29 = DateTimeUtils.addDays(today, 29);

      expect(find.byKey(ValueKey('slot_day_$today')), findsOneWidget);
      expect(find.text('Hôm nay'), findsOneWidget);

      await tester.scrollUntilVisible(
        find.byKey(ValueKey('slot_day_$day29')),
        200,
        scrollable: find.descendant(
          of: find.byKey(const ValueKey('slot_day_strip')),
          matching: find.byType(Scrollable),
        ),
      );
      expect(find.byKey(ValueKey('slot_day_$day29')), findsOneWidget);

      // Ngày đầu tiên theo Asia/Ho_Chi_Minh (2026-12-20): [2026-12-19T17:00Z, 2026-12-20T17:00Z)
      expect(
        repo.slotQueries.first.from,
        DateTime.utc(2026, 12, 19, 17),
      );
      expect(
        repo.slotQueries.first.to,
        DateTime.utc(2026, 12, 20, 17),
      );

      await tester.tap(
        find.byKey(ValueKey('slot_item_${slotStart.toIso8601String()}')),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('booking_confirmation_bar')),
        findsOneWidget,
      );

      await tester.tap(find.byKey(const ValueKey('enrollment_card_enr-2')));
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('booking_confirmation_bar')),
        findsNothing,
      );
      expect(
        find.byKey(const ValueKey('zero_sessions_warning')),
        findsOneWidget,
      );
      expect(repo.slotQueries.last.enrollmentId, 'enr-2');
    });

    testWidgets('đặt lịch thành công chuyển về Lịch của tôi, hiện SnackBar và invalidate studentHomeProvider', (
      tester,
    ) async {
      final slotStart = DateTime.utc(2026, 12, 21, 12);
      final sessions = <SessionDto>[];
      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async =>
            List.of(sessions),
        slotsHandler: ({required enrollmentId, from, to}) async => [
          _slot(slotStart),
        ],
        bookHandler: ({required enrollmentId, required startsAt}) async {
          final created = _session(
            id: 'ses-new-1',
            enrollmentId: enrollmentId,
            startsAt: startsAt,
            endsAt: startsAt.add(const Duration(hours: 1)),
          );
          sessions.add(created);
          return created;
        },
      );

      final ctx = await _pumpScheduleTab(
        tester,
        repo: repo,
        initialTabIndex: 1,
      );
      await ctx.container.read(studentHomeProvider.future);
      expect(repo.fetchStatusCalls, 1);

      await tester.tap(
        find.byKey(ValueKey('slot_item_${slotStart.toIso8601String()}')),
      );
      await tester.pumpAndSettle();

      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_booking_button')),
      );
      await tester.tap(find.byKey(const ValueKey('confirm_booking_button')));
      await tester.pumpAndSettle();

      expect(repo.bookCalls, 1);
      expect(find.text('Đặt lịch học thành công!'), findsOneWidget);
      expect(
        find.byKey(const ValueKey('session_card_ses-new-1')),
        findsOneWidget,
      );
      await ctx.container.read(studentHomeProvider.future);
      expect(repo.fetchStatusCalls, 2);
    });

    testWidgets('đặt lịch lỗi 409 SLOT_TAKEN xóa slot, tải lại slots và báo lỗi', (
      tester,
    ) async {
      final slotStart = DateTime.utc(2026, 12, 21, 12);
      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        slotsHandler: ({required enrollmentId, from, to}) async => [
          _slot(slotStart),
        ],
        bookHandler: ({required enrollmentId, required startsAt}) async {
          throw const ApiError(status: 409, code: 'SLOT_TAKEN', message: '');
        },
      );

      await _pumpScheduleTab(tester, repo: repo, initialTabIndex: 1);
      final initialSlotFetches = repo.fetchSlotsCalls;

      await tester.tap(
        find.byKey(ValueKey('slot_item_${slotStart.toIso8601String()}')),
      );
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_booking_button')),
      );
      await tester.tap(find.byKey(const ValueKey('confirm_booking_button')));
      await tester.pumpAndSettle();

      expect(repo.fetchSlotsCalls, greaterThan(initialSlotFetches));
      expect(
        find.byKey(const ValueKey('booking_confirmation_bar')),
        findsNothing,
      );
      expect(
        find.text('Khung giờ này vừa có người đặt, vui lòng chọn giờ khác.'),
        findsOneWidget,
      );
    });

    for (final errorCase in [
      (
        code: 'NO_SESSIONS_LEFT',
        expected: 'Gói học đã hết buổi. Vui lòng liên hệ giáo vụ để gia hạn.',
      ),
      (
        code: 'ENROLLMENT_NOT_ACTIVE',
        expected:
            'Gói học chưa kích hoạt (chờ thanh toán), đã hết hạn hoặc đã hủy.',
      ),
      (code: 'ANONYMIZED', expected: 'Hồ sơ đã được ẩn danh hóa.'),
    ]) {
      testWidgets('đặt lịch lỗi ${errorCase.code} hiển thị thông báo tiếng Việt đúng', (
        tester,
      ) async {
        final slotStart = DateTime.utc(2026, 12, 21, 12);
        final repo = _FakeSchedulingRepository(
          enrollmentsHandler: (_) async => [_enrollment()],
          slotsHandler: ({required enrollmentId, from, to}) async => [
            _slot(slotStart),
          ],
          bookHandler: ({required enrollmentId, required startsAt}) async {
            throw ApiError(status: 422, code: errorCase.code, message: '');
          },
        );

        await _pumpScheduleTab(tester, repo: repo, initialTabIndex: 1);
        await tester.tap(
          find.byKey(ValueKey('slot_item_${slotStart.toIso8601String()}')),
        );
        await tester.pumpAndSettle();
        await tester.ensureVisible(
          find.byKey(const ValueKey('confirm_booking_button')),
        );
        await tester.tap(find.byKey(const ValueKey('confirm_booking_button')));
        await tester.pumpAndSettle();

        expect(find.text(errorCase.expected), findsOneWidget);
      });
    }
  });

  group('SessionDetailSheet - cancel-preview, hủy, đổi lịch, vào phòng, đánh giá', () {
    testWidgets('willConsume = true hiện cảnh báo đỏ và ẩn nút Đổi lịch', (
      tester,
    ) async {
      final upcoming = _session(
        id: 'ses-late',
        startsAt: _fixedNow.add(const Duration(hours: 6)),
        endsAt: _fixedNow.add(const Duration(hours: 7)),
      );
      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async => [upcoming],
        cancelPreviewHandler: (_) async => CancelPreviewDto(
          willConsume: true,
          cutoffAt: upcoming.startsAt.subtract(const Duration(hours: 12)),
        ),
      );

      await _pumpScheduleTab(tester, repo: repo);
      await tester.tap(find.byKey(const ValueKey('session_card_ses-late')));
      await tester.pumpAndSettle();

      expect(find.byKey(const ValueKey('cancel_late_warning')), findsOneWidget);
      expect(
        find.text(
          'Hủy muộn (dưới 12 tiếng): Bạn vẫn sẽ bị tính trừ 1 buổi học.',
        ),
        findsOneWidget,
      );
      expect(
        find.text(
          'Đã quá hạn đổi lịch. Bạn vẫn có thể hủy muộn và bị tính 1 buổi.',
        ),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('open_reschedule_button')),
        findsNothing,
      );
      expect(find.byKey(const ValueKey('open_cancel_button')), findsOneWidget);
    });

    testWidgets('willConsume = false hiện hoàn buổi và mở được Đổi lịch', (
      tester,
    ) async {
      final upcoming = _session(
        id: 'ses-ontime',
        startsAt: _fixedNow.add(const Duration(days: 2)),
        endsAt: _fixedNow.add(const Duration(days: 2, hours: 1)),
      );
      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async => [upcoming],
        cancelPreviewHandler: (_) async => CancelPreviewDto(
          willConsume: false,
          cutoffAt: upcoming.startsAt.subtract(const Duration(hours: 12)),
        ),
      );

      await _pumpScheduleTab(tester, repo: repo);
      await tester.tap(find.byKey(const ValueKey('session_card_ses-ontime')));
      await tester.pumpAndSettle();

      expect(find.byKey(const ValueKey('cancel_ontime_info')), findsOneWidget);
      expect(
        find.text(
          'Hủy đúng hạn (trên 12 tiếng): Bạn sẽ được hoàn lại 1 buổi vào gói.',
        ),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('open_reschedule_button')),
        findsOneWidget,
      );
    });

    testWidgets('cancel-preview lỗi fail-closed: ẩn hủy/đổi lịch và cho thử lại', (
      tester,
    ) async {
      final upcoming = _session(
        id: 'ses-preview-err',
        startsAt: _fixedNow.add(const Duration(days: 2)),
        endsAt: _fixedNow.add(const Duration(days: 2, hours: 1)),
      );
      var shouldFail = true;
      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async => [upcoming],
        cancelPreviewHandler: (_) async {
          if (shouldFail) {
            throw const ApiError(
              status: 503,
              code: 'NETWORK_ERROR',
              message: '',
              isNetworkError: true,
            );
          }
          return CancelPreviewDto(
            willConsume: false,
            cutoffAt: upcoming.startsAt.subtract(const Duration(hours: 12)),
          );
        },
      );

      await _pumpScheduleTab(tester, repo: repo);
      await tester.tap(
        find.byKey(const ValueKey('session_card_ses-preview-err')),
      );
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('cancel_preview_error')),
        findsOneWidget,
      );
      expect(find.byKey(const ValueKey('open_cancel_button')), findsNothing);
      expect(
        find.byKey(const ValueKey('open_reschedule_button')),
        findsNothing,
      );

      shouldFail = false;
      await tester.tap(find.byKey(const ValueKey('cancel_preview_retry')));
      await tester.pumpAndSettle();

      expect(repo.cancelPreviewCalls, 2);
      expect(find.byKey(const ValueKey('open_cancel_button')), findsOneWidget);
      expect(
        find.byKey(const ValueKey('open_reschedule_button')),
        findsOneWidget,
      );
    });

    testWidgets('hủy để trống gửi lý do mặc định học viên; hủy có lý do gửi text đã trim', (
      tester,
    ) async {
      final s1 = _session(
        id: 'ses-cancel-1',
        startsAt: _fixedNow.add(const Duration(days: 2)),
        endsAt: _fixedNow.add(const Duration(days: 2, hours: 1)),
      );
      final s2 = _session(
        id: 'ses-cancel-2',
        startsAt: _fixedNow.add(const Duration(days: 3)),
        endsAt: _fixedNow.add(const Duration(days: 3, hours: 1)),
      );
      final stateSessions = [s1, s2];
      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async =>
            List.of(stateSessions),
        cancelHandler: ({required sessionId, reason}) async {
          final idx = stateSessions.indexWhere((s) => s.id == sessionId);
          final updated = stateSessions[idx].copyWith(
            status: SessionStatus.cancelledOnTime,
          );
          stateSessions[idx] = updated;
          return updated;
        },
      );

      await _pumpScheduleTab(tester, repo: repo);

      await tester.tap(find.byKey(const ValueKey('session_card_ses-cancel-1')));
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('open_cancel_button')),
      );
      await tester.tap(find.byKey(const ValueKey('open_cancel_button')));
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_cancel_button')),
      );
      await tester.tap(find.byKey(const ValueKey('confirm_cancel_button')));
      await tester.pumpAndSettle();

      expect(
        repo.cancelArgs.first.reason,
        SessionDetailSheet.defaultStudentCancelReason,
      );
      expect(find.text('Đã hủy buổi học thành công!'), findsOneWidget);

      await tester.tap(find.byKey(const ValueKey('session_card_ses-cancel-2')));
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('open_cancel_button')),
      );
      await tester.tap(find.byKey(const ValueKey('open_cancel_button')));
      await tester.pumpAndSettle();
      await tester.enterText(
        find.byKey(const ValueKey('cancel_reason_input')),
        '  Bận công tác  ',
      );
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_cancel_button')),
      );
      await tester.tap(find.byKey(const ValueKey('confirm_cancel_button')));
      await tester.pumpAndSettle();

      expect(repo.cancelArgs.last.reason, 'Bận công tác');
    });

    testWidgets('đổi lịch thành công, xử lý 409 SLOT_TAKEN và 409 CANCEL_WINDOW_PASSED', (
      tester,
    ) async {
      final upcoming = _session(
        id: 'ses-rs-1',
        startsAt: _fixedNow.add(const Duration(days: 2)),
        endsAt: _fixedNow.add(const Duration(days: 2, hours: 1)),
      );
      final slotStart = DateTime.utc(2026, 12, 20, 12);
      var mode = 'SLOT_TAKEN';
      var latePreview = false;

      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async => [upcoming],
        slotsHandler: ({required enrollmentId, from, to}) async => [
          _slot(slotStart),
        ],
        cancelPreviewHandler: (_) async => CancelPreviewDto(
          willConsume: latePreview,
          cutoffAt: upcoming.startsAt.subtract(const Duration(hours: 12)),
        ),
        rescheduleHandler: ({required sessionId, required newStartsAt}) async {
          if (mode == 'SLOT_TAKEN') {
            throw const ApiError(status: 409, code: 'SLOT_TAKEN', message: '');
          }
          if (mode == 'CANCEL_WINDOW_PASSED') {
            latePreview = true;
            throw const ApiError(
              status: 409,
              code: 'CANCEL_WINDOW_PASSED',
              message: '',
            );
          }
          return _session(
            id: 'ses-rs-new',
            startsAt: newStartsAt,
            endsAt: newStartsAt.add(const Duration(hours: 1)),
          );
        },
      );

      await _pumpScheduleTab(tester, repo: repo);
      await tester.tap(find.byKey(const ValueKey('session_card_ses-rs-1')));
      await tester.pumpAndSettle();

      await tester.ensureVisible(
        find.byKey(const ValueKey('open_reschedule_button')),
      );
      await tester.tap(find.byKey(const ValueKey('open_reschedule_button')));
      await tester.pumpAndSettle();

      final slotKey = ValueKey('slot_item_${slotStart.toIso8601String()}');
      final beforeSlotCalls = repo.fetchSlotsCalls;
      await tester.ensureVisible(find.byKey(slotKey));
      await tester.tap(find.byKey(slotKey));
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_reschedule_button')),
      );
      await tester.tap(find.byKey(const ValueKey('confirm_reschedule_button')));
      await tester.pumpAndSettle();

      expect(repo.fetchSlotsCalls, greaterThan(beforeSlotCalls));
      expect(
        find.byKey(const ValueKey('session_sheet_error')),
        findsOneWidget,
      );

      mode = 'CANCEL_WINDOW_PASSED';
      await tester.ensureVisible(find.byKey(slotKey));
      await tester.tap(find.byKey(slotKey));
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_reschedule_button')),
      );
      await tester.tap(find.byKey(const ValueKey('confirm_reschedule_button')));
      await tester.pumpAndSettle();

      expect(find.byKey(const ValueKey('cancel_late_warning')), findsOneWidget);
      expect(
        find.byKey(const ValueKey('open_reschedule_button')),
        findsNothing,
      );

      // Đổi lịch thành công trên một phiên khác
      latePreview = false;
      mode = 'OK';
      await tester.tap(find.byTooltip('Đóng'));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey('session_card_ses-rs-1')));
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('open_reschedule_button')),
      );
      await tester.tap(find.byKey(const ValueKey('open_reschedule_button')));
      await tester.pumpAndSettle();
      await tester.ensureVisible(find.byKey(slotKey));
      await tester.tap(find.byKey(slotKey));
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_reschedule_button')),
      );
      await tester.tap(find.byKey(const ValueKey('confirm_reschedule_button')));
      await tester.pumpAndSettle();

      expect(find.text('Đã đổi lịch buổi học!'), findsOneWidget);
    });

    testWidgets('BOOKED đã qua startsAt không gọi cancel-preview; phòng học bật/tắt theo khung giờ', (
      tester,
    ) async {
      final pastBooked = _session(
        id: 'ses-past',
        startsAt: _fixedNow.subtract(const Duration(minutes: 5)),
        endsAt: _fixedNow.add(const Duration(minutes: 55)),
      );
      final futureBooked = _session(
        id: 'ses-future',
        startsAt: _fixedNow.add(const Duration(hours: 2)),
        endsAt: _fixedNow.add(const Duration(hours: 3)),
      );
      SessionDto? joined;
      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async => [
          pastBooked,
          futureBooked,
        ],
      );

      await _pumpScheduleTab(
        tester,
        repo: repo,
        onJoinTap: (session) => joined = session,
      );

      await tester.tap(find.byKey(const ValueKey('session_card_ses-past')));
      await tester.pumpAndSettle();

      expect(repo.cancelPreviewCalls, 0);
      expect(find.byKey(const ValueKey('past_booked_note')), findsOneWidget);
      await tester.tap(find.byKey(const ValueKey('join_room_button')));
      await tester.pumpAndSettle();
      expect(joined?.id, 'ses-past');

      await tester.tap(find.byTooltip('Đóng'));
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const ValueKey('session_card_ses-future')));
      await tester.pumpAndSettle();
      final joinButton = tester.widget<FilledButton>(
        find.byKey(const ValueKey('join_room_button')),
      );
      expect(joinButton.onPressed, isNull);
    });

    testWidgets('đánh giá buổi COMPLETED: gửi thành công, read-only, lỗi inline, ẩn khi quá hạn & ghi chú INTERRUPTED/cancelReason', (
      tester,
    ) async {
      final unrated = _session(
        id: 'ses-unrated',
        startsAt: _fixedNow.subtract(const Duration(days: 2)),
        endsAt: _fixedNow.subtract(const Duration(days: 2)).add(
          const Duration(hours: 1),
        ),
        status: SessionStatus.completed,
      );
      final alreadyRated = _session(
        id: 'ses-rated',
        startsAt: _fixedNow.subtract(const Duration(days: 3)),
        endsAt: _fixedNow.subtract(const Duration(days: 3)).add(
          const Duration(hours: 1),
        ),
        status: SessionStatus.completed,
      );
      final expired = _session(
        id: 'ses-expired',
        startsAt: _fixedNow.subtract(const Duration(days: 10)),
        endsAt: _fixedNow.subtract(const Duration(days: 10)).add(
          const Duration(hours: 1),
        ),
        status: SessionStatus.completed,
      );
      final interrupted = _session(
        id: 'ses-int',
        startsAt: _fixedNow.subtract(const Duration(days: 4)),
        endsAt: _fixedNow.subtract(const Duration(days: 4)).add(
          const Duration(hours: 1),
        ),
        status: SessionStatus.interrupted,
        interruptionDecision: InterruptionDecision.makeUp,
        cancelReason: 'Mất điện',
      );
      var failFeedback = true;

      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async => [
          unrated,
          alreadyRated,
          expired,
          interrupted,
        ],
        myFeedbackHandler: () async => [
          SessionFeedbackDto(
            sessionId: 'ses-rated',
            studentId: 'stu-1',
            teacherId: 'tch-1',
            stars: 4,
            comment: 'Rất ổn định',
            createdAt: _fixedNow.subtract(const Duration(days: 1)),
          ),
        ],
        submitFeedbackHandler: ({required sessionId, required stars, comment}) async {
          if (failFeedback) {
            throw const ApiError(
              status: 500,
              code: 'INTERNAL_ERROR',
              message: '',
            );
          }
          return SessionFeedbackDto(
            sessionId: sessionId,
            studentId: 'stu-1',
            teacherId: 'tch-1',
            stars: stars,
            comment: comment,
            createdAt: _fixedNow,
          );
        },
      );

      await _pumpScheduleTab(tester, repo: repo);
      await tester.tap(find.byKey(const ValueKey('filter_history')));
      await tester.pumpAndSettle();

      // Đã đánh giá -> read-only
      await tester.tap(find.byKey(const ValueKey('session_card_ses-rated')));
      await tester.pumpAndSettle();
      expect(find.text('Đánh giá của bạn'), findsOneWidget);
      expect(find.text('Mức chấm: 4/5 sao'), findsOneWidget);
      expect(find.text('Rất ổn định'), findsOneWidget);
      await tester.tap(find.byTooltip('Đóng'));
      await tester.pumpAndSettle();

      // Quá 7 ngày chưa đánh giá -> ẩn card
      await tester.tap(find.byKey(const ValueKey('session_card_ses-expired')));
      await tester.pumpAndSettle();
      expect(find.byType(SessionFeedbackCard), findsNothing);
      await tester.tap(find.byTooltip('Đóng'));
      await tester.pumpAndSettle();

      // INTERRUPTED MAKE_UP + cancelReason
      await tester.tap(find.byKey(const ValueKey('session_card_ses-int')));
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('interrupted_makeup_note')),
        findsOneWidget,
      );
      expect(find.text('Mất điện'), findsOneWidget);
      await tester.tap(find.byTooltip('Đóng'));
      await tester.pumpAndSettle();

      // Chưa đánh giá: lỗi inline -> gửi thành công -> chuyển sang read-only
      await tester.tap(find.byKey(const ValueKey('session_card_ses-unrated')));
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('feedback_star_ses-unrated_5')),
      );
      await tester.tap(
        find.byKey(const ValueKey('feedback_star_ses-unrated_5')),
      );
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('feedback_submit_ses-unrated')),
      );
      await tester.tap(
        find.byKey(const ValueKey('feedback_submit_ses-unrated')),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('detail_feedback_error')),
        findsOneWidget,
      );

      failFeedback = false;
      await tester.tap(
        find.byKey(const ValueKey('feedback_submit_ses-unrated')),
      );
      await tester.pumpAndSettle();
      expect(find.text('Đánh giá của bạn'), findsOneWidget);
      expect(find.text('Mức chấm: 5/5 sao'), findsOneWidget);
    });
  });

  group('Lifecycle & Concurrency (flutter-riverpod-hardening)', () {
    testWidgets('đổi tài khoản stu-1 -> null -> stu-2 xóa cache, 0 API khi user == null và chặn stale refresh', (
      tester,
    ) async {
      final staleRefresh = Completer<List<SessionDto>>();
      var stu1Calls = 0;

      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (studentId) async => [_enrollment(studentId: studentId!)],
        sessionsHandler: ({studentId, status, from, page, size}) async {
          if (studentId == 'stu-1') {
            if (status == SessionStatus.booked && from != null) {
              return [
                _session(
                  id: 'ses-user-a',
                  studentId: 'stu-1',
                  startsAt: _fixedNow.add(const Duration(days: 1)),
                  endsAt: _fixedNow.add(const Duration(days: 1, hours: 1)),
                ),
              ];
            }
            stu1Calls++;
            if (stu1Calls >= 2) return staleRefresh.future;
            return [
              _session(
                id: 'ses-user-a',
                studentId: 'stu-1',
                startsAt: _fixedNow.add(const Duration(days: 1)),
                endsAt: _fixedNow.add(const Duration(days: 1, hours: 1)),
              ),
            ];
          }
          return [
            _session(
              id: 'ses-user-b',
              studentId: 'stu-2',
              startsAt: _fixedNow.add(const Duration(days: 2)),
              endsAt: _fixedNow.add(const Duration(days: 2, hours: 1)),
            ),
          ];
        },
      );

      final ctx = await _pumpScheduleTab(tester, repo: repo, user: _userA);
      expect(
        find.byKey(const ValueKey('session_card_ses-user-a')),
        findsOneWidget,
      );

      // Bắt đầu refresh của stu-1 rồi giữ treo bằng Completer
      final pendingRefresh = ctx.container
          .read(studentScheduleProvider.notifier)
          .refresh();
      await tester.pump();

      // Đăng xuất -> user == null -> 0 API call bổ sung
      final enrollmentsBeforeNull = repo.fetchEnrollmentsCalls;
      final sessionsBeforeNull = repo.fetchSessionsCalls;
      final slotsBeforeNull = repo.fetchSlotsCalls;
      final previewBeforeNull = repo.cancelPreviewCalls;

      ctx.authNotifier.setAuthState(const AuthState(isInitialized: true));
      await tester.pumpAndSettle();

      final slotsWhenNull = await ctx.container.read(
        availableSlotsProvider((
          enrollmentId: 'enr-1',
          dateString: '2026-12-20',
          timeZone: 'Asia/Ho_Chi_Minh',
          refreshToken: 0,
        )).future,
      );
      final previewWhenNull = await ctx.container.read(
        cancelPreviewProvider('ses-user-a').future,
      );

      expect(slotsWhenNull, isEmpty);
      expect(previewWhenNull, isNull);
      expect(repo.fetchEnrollmentsCalls, enrollmentsBeforeNull);
      expect(repo.fetchSessionsCalls, sessionsBeforeNull);
      expect(repo.fetchSlotsCalls, slotsBeforeNull);
      expect(repo.cancelPreviewCalls, previewBeforeNull);
      expect(
        find.byKey(const ValueKey('session_card_ses-user-a')),
        findsNothing,
      );

      // Đăng nhập tài khoản B
      ctx.authNotifier.setAuthState(
        const AuthState(isInitialized: true, user: _userB),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('session_card_ses-user-b')),
        findsOneWidget,
      );

      // Response cũ của stu-1 hoàn tất trễ -> KHÔNG được ghi đè state của stu-2
      staleRefresh.complete([
        _session(
          id: 'ses-stale-a',
          studentId: 'stu-1',
          startsAt: _fixedNow.add(const Duration(days: 1)),
          endsAt: _fixedNow.add(const Duration(days: 1, hours: 1)),
        ),
      ]);
      await pendingRefresh;
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('session_card_ses-user-b')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('session_card_ses-stale-a')),
        findsNothing,
      );
    });

    testWidgets('single-flight coalescing cho retry() và bấm đúp book/cancel/reschedule', (
      tester,
    ) async {
      var failInitial = true;
      final retryCompleter = Completer<List<EnrollmentDto>>();
      final bookCompleter = Completer<SessionDto>();
      final cancelCompleter = Completer<SessionDto>();
      final slotStart = DateTime.utc(2026, 12, 20, 12);
      final existing = _session(
        id: 'ses-coalesce',
        startsAt: _fixedNow.add(const Duration(days: 2)),
        endsAt: _fixedNow.add(const Duration(days: 2, hours: 1)),
      );

      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async {
          if (failInitial) {
            throw const ApiError(
              status: 503,
              code: 'NETWORK_ERROR',
              message: '',
              isNetworkError: true,
            );
          }
          return retryCompleter.future;
        },
        sessionsHandler: ({studentId, status, from, page, size}) async => [existing],
        slotsHandler: ({required enrollmentId, from, to}) async => [
          _slot(slotStart),
        ],
        bookHandler: ({required enrollmentId, required startsAt}) =>
            bookCompleter.future,
        cancelHandler: ({required sessionId, reason}) => cancelCompleter.future,
      );

      final ctx = await _pumpScheduleTab(tester, repo: repo);
      // Riverpod 3 retry: (_, _) => null -> chỉ gọi đúng 1 lần khi build() lỗi
      expect(repo.fetchEnrollmentsCalls, 1);

      failInitial = false;
      final notifier = ctx.container.read(studentScheduleProvider.notifier);
      final r1 = notifier.retry();
      final r2 = notifier.refresh();
      await tester.pump();
      expect(find.byType(CircularProgressIndicator), findsOneWidget);
      expect(repo.fetchEnrollmentsCalls, 2);

      retryCompleter.complete([_enrollment()]);
      await Future.wait([r1, r2]);
      await tester.pumpAndSettle();

      // Bấm đúp nút đặt lịch
      await tester.tap(find.byKey(const ValueKey('schedule_segment_book')));
      await tester.pumpAndSettle();
      await tester.tap(
        find.byKey(ValueKey('slot_item_${slotStart.toIso8601String()}')),
      );
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_booking_button')),
      );
      await tester.tap(find.byKey(const ValueKey('confirm_booking_button')));
      await tester.pump();
      await tester.tap(
        find.byKey(const ValueKey('confirm_booking_button')),
        warnIfMissed: false,
      );
      await tester.pump();
      expect(repo.bookCalls, 1);

      bookCompleter.complete(existing);
      await tester.pumpAndSettle();

      // Bấm đúp nút xác nhận hủy
      await tester.tap(
        find.byKey(const ValueKey('session_card_ses-coalesce')),
      );
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('open_cancel_button')),
      );
      await tester.tap(find.byKey(const ValueKey('open_cancel_button')));
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_cancel_button')),
      );
      await tester.tap(find.byKey(const ValueKey('confirm_cancel_button')));
      await tester.pump();
      await tester.tap(
        find.byKey(const ValueKey('confirm_cancel_button')),
        warnIfMissed: false,
      );
      await tester.pump();
      expect(repo.cancelCalls, 1);

      cancelCompleter.complete(
        existing.copyWith(status: SessionStatus.cancelledOnTime),
      );
      await tester.pumpAndSettle();
    });

    testWidgets('unmount UI giữa chừng khi bookSession và cancelSession đang bay không ném exception', (
      tester,
    ) async {
      final bookCompleter = Completer<SessionDto>();
      final cancelCompleter = Completer<SessionDto>();
      final slotStart = DateTime.utc(2026, 12, 20, 12);
      final existing = _session(
        id: 'ses-unmount',
        startsAt: _fixedNow.add(const Duration(days: 2)),
        endsAt: _fixedNow.add(const Duration(days: 2, hours: 1)),
      );

      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async => [existing],
        slotsHandler: ({required enrollmentId, from, to}) async => [
          _slot(slotStart),
        ],
        bookHandler: ({required enrollmentId, required startsAt}) =>
            bookCompleter.future,
        cancelHandler: ({required sessionId, reason}) => cancelCompleter.future,
      );

      final authNotifier = _FakeAuthNotifier(
        const AuthState(isInitialized: true, user: _userA),
      );
      final container = ProviderContainer(
        overrides: [
          authProvider.overrideWith(() => authNotifier),
          schedulingRepositoryProvider.overrideWithValue(repo),
          schedulingClockProvider.overrideWithValue(() => _fixedNow),
        ],
      );
      addTearDown(container.dispose);

      await tester.pumpWidget(
        UncontrolledProviderScope(
          container: container,
          child: const MaterialApp(
            home: StudentScheduleTab(initialTabIndex: 1),
          ),
        ),
      );
      await tester.pumpAndSettle();

      await tester.tap(
        find.byKey(ValueKey('slot_item_${slotStart.toIso8601String()}')),
      );
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_booking_button')),
      );
      await tester.tap(find.byKey(const ValueKey('confirm_booking_button')));
      await tester.pump();

      await tester.pumpWidget(
        UncontrolledProviderScope(
          container: container,
          child: const MaterialApp(home: SizedBox.shrink()),
        ),
      );
      bookCompleter.complete(
        _session(
          id: 'ses-after-unmount',
          startsAt: slotStart,
          endsAt: slotStart.add(const Duration(hours: 1)),
        ),
      );
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);

      // Unmount giữa chừng khi cancelSession đang bay
      await tester.pumpWidget(
        UncontrolledProviderScope(
          container: container,
          child: const MaterialApp(
            home: StudentScheduleTab(initialTabIndex: 0),
          ),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey('session_card_ses-unmount')));
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('open_cancel_button')),
      );
      await tester.tap(find.byKey(const ValueKey('open_cancel_button')));
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_cancel_button')),
      );
      await tester.tap(find.byKey(const ValueKey('confirm_cancel_button')));
      await tester.pump();

      await tester.pumpWidget(
        UncontrolledProviderScope(
          container: container,
          child: const MaterialApp(home: SizedBox.shrink()),
        ),
      );
      cancelCompleter.completeError(
        const ApiError(
          status: 500,
          code: 'NETWORK_ERROR',
          message: '',
          isNetworkError: true,
        ),
      );
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
    });
  });

  group('SlotPicker - retry & empty state', () {
    testWidgets('SlotPicker lỗi hiện nút Thử lại và empty state hiện thông báo thân thiện', (
      tester,
    ) async {
      var shouldFail = true;
      final repo = _FakeSchedulingRepository(
        slotsHandler: ({required enrollmentId, from, to}) async {
          if (shouldFail) {
            throw const ApiError(
              status: 503,
              code: 'NETWORK_ERROR',
              message: '',
              isNetworkError: true,
            );
          }
          return const [];
        },
      );

      final container = ProviderContainer(
        overrides: [
          authProvider.overrideWith(
            () => _FakeAuthNotifier(
              const AuthState(isInitialized: true, user: _userA),
            ),
          ),
          schedulingRepositoryProvider.overrideWithValue(repo),
          schedulingClockProvider.overrideWithValue(() => _fixedNow),
        ],
      );
      addTearDown(container.dispose);

      await tester.pumpWidget(
        UncontrolledProviderScope(
          container: container,
          child: MaterialApp(
            home: Scaffold(
              body: SingleChildScrollView(
                child: SlotPicker(
                  enrollmentId: 'enr-1',
                  timeZone: 'Asia/Ho_Chi_Minh',
                  selectedSlot: null,
                  onSelectSlot: (_) {},
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.byKey(const ValueKey('slot_picker_retry')), findsOneWidget);
      shouldFail = false;
      await tester.tap(find.byKey(const ValueKey('slot_picker_retry')));
      await tester.pumpAndSettle();

      expect(
        find.text('Không có khung giờ rảnh nào trong ngày này.'),
        findsOneWidget,
      );
    });
  });

  group('Adversarial & A11y Regression Tests', () {
    testWidgets('đổi tài khoản khi đang chọn slot ở tab Đặt lịch reset sạch local state', (
      tester,
    ) async {
      final slotStart = DateTime.utc(2026, 12, 20, 12);
      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (studentId) async => [
          _enrollment(
            id: studentId == 'stu-1' ? 'enr-a' : 'enr-b',
            studentId: studentId!,
          ),
        ],
        slotsHandler: ({required enrollmentId, from, to}) async => [
          _slot(slotStart),
        ],
      );

      final ctx = await _pumpScheduleTab(
        tester,
        repo: repo,
        user: _userA,
        initialTabIndex: 1,
      );

      await tester.tap(
        find.byKey(ValueKey('slot_item_${slotStart.toIso8601String()}')),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('booking_confirmation_bar')),
        findsOneWidget,
      );

      ctx.authNotifier.setAuthState(
        const AuthState(isInitialized: true, user: _userB),
      );
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('booking_confirmation_bar')),
        findsNothing,
      );
      expect(find.byKey(const ValueKey('enrollment_card_enr-b')), findsOneWidget);
      expect(repo.bookCalls, 0);
    });

    testWidgets('đổi tài khoản khi SessionDetailSheet đang mở ẩn ngay thông tin buổi cũ', (
      tester,
    ) async {
      final sessionA = _session(
        id: 'ses-open-a',
        studentId: 'stu-1',
        startsAt: _fixedNow.add(const Duration(days: 2)),
        endsAt: _fixedNow.add(const Duration(days: 2, hours: 1)),
      );
      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (studentId) async => [
          _enrollment(studentId: studentId!),
        ],
        sessionsHandler: ({studentId, status, from, page, size}) async =>
            studentId == 'stu-1' ? [sessionA] : const [],
      );

      final ctx = await _pumpScheduleTab(tester, repo: repo, user: _userA);
      await tester.tap(find.byKey(const ValueKey('session_card_ses-open-a')));
      await tester.pumpAndSettle();
      expect(find.byKey(const ValueKey('open_cancel_button')), findsOneWidget);

      ctx.authNotifier.setAuthState(
        const AuthState(isInitialized: true, user: _userB),
      );
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('session_auth_changed_banner')),
        findsOneWidget,
      );
      expect(find.byKey(const ValueKey('open_cancel_button')), findsNothing);
      expect(find.byKey(const ValueKey('join_room_button')), findsNothing);
    });

    testWidgets('loadMoreSessions cạnh tranh với refresh() bỏ trang cũ, không ghi đè hoặc nhảy trang', (
      tester,
    ) async {
      final page0 = List.generate(
        kSchedulePageSize,
        (i) => _session(
          id: 'ses-p0-$i',
          startsAt: _fixedNow.subtract(Duration(hours: 2 + i)),
          endsAt: _fixedNow.subtract(Duration(hours: 1 + i)),
          status: SessionStatus.completed,
        ),
      );
      final stalePage1 = Completer<List<SessionDto>>();
      var freshVersionLoaded = false;

      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async {
          if (status == SessionStatus.booked && from != null) return const [];
          if (page == 1) return stalePage1.future;
          if (!freshVersionLoaded) return page0;
          return [
            _session(
              id: 'ses-fresh-0',
              startsAt: _fixedNow.add(const Duration(days: 1)),
              endsAt: _fixedNow.add(const Duration(days: 1, hours: 1)),
            ),
          ];
        },
      );

      final ctx = await _pumpScheduleTab(tester, repo: repo);
      final notifier = ctx.container.read(studentScheduleProvider.notifier);

      final pendingLoadMore = notifier.loadMoreSessions();
      await tester.pump();

      freshVersionLoaded = true;
      await notifier.refresh();
      await tester.pumpAndSettle();

      stalePage1.complete([
        _session(
          id: 'ses-stale-p1',
          startsAt: _fixedNow.subtract(const Duration(days: 40)),
          endsAt: _fixedNow.subtract(const Duration(days: 40)).add(
            const Duration(hours: 1),
          ),
          status: SessionStatus.completed,
        ),
      ]);
      await pendingLoadMore;
      await tester.pumpAndSettle();

      final data = ctx.container.read(studentScheduleProvider).requireValue;
      expect(data.allSessions.map((s) => s.id), ['ses-fresh-0']);
      expect(data.loadedPages, 1);
      expect(data.hasMoreSessions, isFalse);
    });

    testWidgets('stale refresh hoàn tất sau bookSession không làm mất buổi vừa đặt', (
      tester,
    ) async {
      final staleRefresh = Completer<List<SessionDto>>();
      final slotStart = DateTime.utc(2026, 12, 21, 12);
      var phase = 0;

      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async {
          if (phase == 0) return const [];
          if (phase == 1) return staleRefresh.future;
          return [
            _session(
              id: 'ses-after-book',
              startsAt: slotStart,
              endsAt: slotStart.add(const Duration(hours: 1)),
            ),
          ];
        },
        bookHandler: ({required enrollmentId, required startsAt}) async =>
            _session(
              id: 'ses-after-book',
              enrollmentId: enrollmentId,
              startsAt: startsAt,
              endsAt: startsAt.add(const Duration(hours: 1)),
            ),
      );

      final ctx = await _pumpScheduleTab(tester, repo: repo);
      final notifier = ctx.container.read(studentScheduleProvider.notifier);

      phase = 1;
      final pendingStale = notifier.refresh();
      await tester.pump();

      phase = 2;
      await notifier.bookSession(enrollmentId: 'enr-1', startsAt: slotStart);
      staleRefresh.complete(const []);
      await pendingStale;
      await tester.pumpAndSettle();

      final data = ctx.container.read(studentScheduleProvider).requireValue;
      expect(data.sessionById('ses-after-book'), isNotNull);
    });

    testWidgets('NO_SESSIONS_LEFT xóa slot đã chọn và gọi refresh', (
      tester,
    ) async {
      final slotStart = DateTime.utc(2026, 12, 21, 12);
      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        slotsHandler: ({required enrollmentId, from, to}) async => [
          _slot(slotStart),
        ],
        bookHandler: ({required enrollmentId, required startsAt}) async {
          throw const ApiError(
            status: 422,
            code: 'NO_SESSIONS_LEFT',
            message: '',
          );
        },
      );

      await _pumpScheduleTab(tester, repo: repo, initialTabIndex: 1);
      final enrollmentsBefore = repo.fetchEnrollmentsCalls;

      await tester.tap(
        find.byKey(ValueKey('slot_item_${slotStart.toIso8601String()}')),
      );
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_booking_button')),
      );
      await tester.tap(find.byKey(const ValueKey('confirm_booking_button')));
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('booking_confirmation_bar')),
        findsNothing,
      );
      expect(repo.fetchEnrollmentsCalls, greaterThan(enrollmentsBefore));
    });

    testWidgets('nút load_more_sessions_button báo SnackBar khi lỗi và cho tải lại', (
      tester,
    ) async {
      final page0 = List.generate(
        kSchedulePageSize,
        (i) => _session(
          id: 'ses-lm-$i',
          startsAt: _fixedNow.subtract(Duration(hours: 2 + i)),
          endsAt: _fixedNow.subtract(Duration(hours: 1 + i)),
          status: SessionStatus.completed,
        ),
      );
      var failPage1 = true;

      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async {
          if (status == SessionStatus.booked && from != null) return const [];
          if (page == 0) return page0;
          if (failPage1) {
            throw const ApiError(
              status: 503,
              code: 'NETWORK_ERROR',
              message: '',
              isNetworkError: true,
            );
          }
          return [
            _session(
              id: 'ses-lm-extra',
              startsAt: _fixedNow.subtract(const Duration(days: 60)),
              endsAt: _fixedNow.subtract(const Duration(days: 60)).add(
                const Duration(hours: 1),
              ),
              status: SessionStatus.completed,
            ),
          ];
        },
      );

      final ctx = await _pumpScheduleTab(tester, repo: repo);
      await tester.tap(find.byKey(const ValueKey('filter_history')));
      await tester.pumpAndSettle();

      // Kiểm tra SnackBar khi _handleLoadMore lỗi qua button UI (dùng ensureVisible trên ListView)
      final loadMoreFinder = find.byKey(
        const ValueKey('load_more_sessions_button'),
      );
      await tester.dragUntilVisible(
        loadMoreFinder,
        find.byType(ListView),
        const Offset(0, -1500),
      );
      await tester.tap(loadMoreFinder);
      await tester.pumpAndSettle();

      expect(find.text('Không thể kết nối máy chủ.'), findsOneWidget);

      ScaffoldMessenger.of(
        tester.element(find.byType(Scaffold)),
      ).hideCurrentSnackBar();
      await tester.pumpAndSettle();

      failPage1 = false;
      await tester.tap(loadMoreFinder);
      await tester.pumpAndSettle();

      final data = ctx.container.read(studentScheduleProvider).requireValue;
      expect(data.sessionById('ses-lm-extra'), isNotNull);
    });

    testWidgets('onJoinTap == null khi phòng đang mở hiển thị trạng thái Chưa thể vào lớp', (
      tester,
    ) async {
      final openSession = _session(
        id: 'ses-room-unwired',
        startsAt: _fixedNow.subtract(const Duration(minutes: 5)),
        endsAt: _fixedNow.add(const Duration(minutes: 55)),
      );
      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async => [
          openSession,
        ],
      );

      await _pumpScheduleTab(tester, repo: repo);
      await tester.tap(
        find.byKey(const ValueKey('session_card_ses-room-unwired')),
      );
      await tester.pumpAndSettle();

      expect(find.text('Chưa thể vào lớp'), findsOneWidget);
      final button = tester.widget<FilledButton>(
        find.byKey(const ValueKey('join_room_button')),
      );
      expect(button.onPressed, isNull);
    });

    testWidgets('cancelSession lỗi hiện inline banner và FEEDBACK_EXISTS không hiện banner trùng', (
      tester,
    ) async {
      final upcoming = _session(
        id: 'ses-cancel-err',
        startsAt: _fixedNow.add(const Duration(days: 2)),
        endsAt: _fixedNow.add(const Duration(days: 2, hours: 1)),
      );
      final completed = _session(
        id: 'ses-fb-exists',
        startsAt: _fixedNow.subtract(const Duration(days: 2)),
        endsAt: _fixedNow.subtract(const Duration(days: 2)).add(
          const Duration(hours: 1),
        ),
        status: SessionStatus.completed,
      );
      var syncedFeedback = false;

      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async => [
          upcoming,
          completed,
        ],
        cancelHandler: ({required sessionId, reason}) async {
          throw const ApiError(
            status: 409,
            code: 'INVALID_STATE_TRANSITION',
            message: '',
          );
        },
        myFeedbackHandler: () async {
          if (!syncedFeedback) return const [];
          return [
            SessionFeedbackDto(
              sessionId: 'ses-fb-exists',
              studentId: 'stu-1',
              teacherId: 'tch-1',
              stars: 5,
              comment: 'Đã chấm từ thiết bị khác',
              createdAt: _fixedNow,
            ),
          ];
        },
        submitFeedbackHandler: ({required sessionId, required stars, comment}) async {
          syncedFeedback = true;
          throw const ApiError(
            status: 409,
            code: 'FEEDBACK_EXISTS',
            message: '',
          );
        },
      );

      await _pumpScheduleTab(tester, repo: repo);
      await tester.tap(
        find.byKey(const ValueKey('session_card_ses-cancel-err')),
      );
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('open_cancel_button')),
      );
      await tester.tap(find.byKey(const ValueKey('open_cancel_button')));
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_cancel_button')),
      );
      await tester.tap(find.byKey(const ValueKey('confirm_cancel_button')));
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('session_sheet_error')),
        findsOneWidget,
      );
      await tester.ensureVisible(find.byTooltip('Đóng'));
      await tester.tap(find.byTooltip('Đóng'));
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const ValueKey('filter_history')));
      await tester.pumpAndSettle();
      await tester.tap(
        find.byKey(const ValueKey('session_card_ses-fb-exists')),
      );
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('feedback_star_ses-fb-exists_5')),
      );
      await tester.tap(
        find.byKey(const ValueKey('feedback_star_ses-fb-exists_5')),
      );
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('feedback_submit_ses-fb-exists')),
      );
      await tester.tap(
        find.byKey(const ValueKey('feedback_submit_ses-fb-exists')),
      );
      await tester.pumpAndSettle();

      expect(find.text('Đánh giá của bạn'), findsOneWidget);
      expect(find.text('Đã chấm từ thiết bị khác'), findsOneWidget);
      expect(
        find.byKey(const ValueKey('detail_feedback_error')),
        findsNothing,
      );
    });

    testWidgets('bấm đúp xác nhận đổi lịch chỉ gọi 1 request và unmount giữa chừng không lỗi', (
      tester,
    ) async {
      final rescheduleCompleter = Completer<SessionDto>();
      final upcoming = _session(
        id: 'ses-rs-dbl',
        startsAt: _fixedNow.add(const Duration(days: 2)),
        endsAt: _fixedNow.add(const Duration(days: 2, hours: 1)),
      );
      final slotStart = DateTime.utc(2026, 12, 20, 12);
      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async => [upcoming],
        slotsHandler: ({required enrollmentId, from, to}) async => [
          _slot(slotStart),
        ],
        rescheduleHandler: ({required sessionId, required newStartsAt}) =>
            rescheduleCompleter.future,
      );

      final container = ProviderContainer(
        overrides: [
          authProvider.overrideWith(
            () => _FakeAuthNotifier(
              const AuthState(isInitialized: true, user: _userA),
            ),
          ),
          schedulingRepositoryProvider.overrideWithValue(repo),
          schedulingClockProvider.overrideWithValue(() => _fixedNow),
        ],
      );
      addTearDown(container.dispose);

      await tester.pumpWidget(
        UncontrolledProviderScope(
          container: container,
          child: const MaterialApp(home: StudentScheduleTab()),
        ),
      );
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const ValueKey('session_card_ses-rs-dbl')));
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('open_reschedule_button')),
      );
      await tester.tap(find.byKey(const ValueKey('open_reschedule_button')));
      await tester.pumpAndSettle();
      final slotKey = ValueKey('slot_item_${slotStart.toIso8601String()}');
      await tester.ensureVisible(find.byKey(slotKey));
      await tester.tap(find.byKey(slotKey));
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_reschedule_button')),
      );
      await tester.tap(find.byKey(const ValueKey('confirm_reschedule_button')));
      await tester.pump();
      await tester.tap(
        find.byKey(const ValueKey('confirm_reschedule_button')),
        warnIfMissed: false,
      );
      await tester.pump();
      expect(repo.rescheduleCalls, 1);

      await tester.pumpWidget(
        UncontrolledProviderScope(
          container: container,
          child: const MaterialApp(home: SizedBox.shrink()),
        ),
      );
      rescheduleCompleter.complete(
        _session(
          id: 'ses-rs-done',
          startsAt: slotStart,
          endsAt: slotStart.add(const Duration(hours: 1)),
        ),
      );
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
    });

    testWidgets('không overflow ở cỡ chữ 2.0x và đạt guideline vùng chạm + nhãn', (
      tester,
    ) async {
      final slotStart = DateTime.utc(2026, 12, 20, 12);
      final upcoming = _session(
        id: 'ses-a11y',
        startsAt: _fixedNow.add(const Duration(days: 1)),
        endsAt: _fixedNow.add(const Duration(days: 1, hours: 1)),
      );
      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async => [upcoming],
        slotsHandler: ({required enrollmentId, from, to}) async => [
          _slot(slotStart),
        ],
      );

      final container = ProviderContainer(
        overrides: [
          authProvider.overrideWith(
            () => _FakeAuthNotifier(
              const AuthState(isInitialized: true, user: _userA),
            ),
          ),
          schedulingRepositoryProvider.overrideWithValue(repo),
          schedulingClockProvider.overrideWithValue(() => _fixedNow),
        ],
      );
      addTearDown(container.dispose);

      tester.view.physicalSize = const Size(360, 800);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);

      await tester.pumpWidget(
        UncontrolledProviderScope(
          container: container,
          child: MaterialApp(
            builder: (context, child) => MediaQuery(
              data: MediaQuery.of(context).copyWith(
                textScaler: const TextScaler.linear(2.0),
              ),
              child: child!,
            ),
            home: const StudentScheduleTab(initialTabIndex: 1),
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
      await expectLater(tester, meetsGuideline(androidTapTargetGuideline));
      await expectLater(tester, meetsGuideline(labeledTapTargetGuideline));

      await tester.tap(find.byKey(const ValueKey('schedule_segment_sessions')));
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);

      await tester.tap(find.byKey(const ValueKey('session_card_ses-a11y')));
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
    });

    testWidgets('>= 200 buổi cũ (startsAt ASC) vẫn hiện Sắp tới, giữ buổi vừa đặt sau reload và SlotPicker đủ ngày +30', (
      tester,
    ) async {
      final page0 = List.generate(
        kSchedulePageSize,
        (i) => _session(
          id: 'ses-old-$i',
          startsAt: _fixedNow
              .subtract(const Duration(days: 400))
              .add(Duration(hours: i)),
          endsAt: _fixedNow
              .subtract(const Duration(days: 400))
              .add(Duration(hours: i + 1)),
          status: SessionStatus.completed,
        ),
      );
      final futureBooked = _session(
        id: 'ses-future-safe',
        startsAt: _fixedNow.add(const Duration(days: 3)),
        endsAt: _fixedNow.add(const Duration(days: 3, hours: 1)),
      );
      final newSlotStart = DateTime.utc(2026, 12, 22, 12);
      final upcomingList = [futureBooked];

      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async {
          if (status == SessionStatus.booked && from != null) {
            return List.of(upcomingList);
          }
          return page0;
        },
        slotsHandler: ({required enrollmentId, from, to}) async => [
          _slot(newSlotStart),
        ],
        bookHandler: ({required enrollmentId, required startsAt}) async {
          final created = _session(
            id: 'ses-booked-201',
            enrollmentId: enrollmentId,
            startsAt: startsAt,
            endsAt: startsAt.add(const Duration(hours: 1)),
          );
          upcomingList.add(created);
          return created;
        },
      );

      await _pumpScheduleTab(tester, repo: repo);
      expect(
        find.byKey(const ValueKey('session_card_ses-future-safe')),
        findsOneWidget,
      );

      await tester.tap(find.byKey(const ValueKey('schedule_segment_book')));
      await tester.pumpAndSettle();

      final today = DateTimeUtils.todayDateString(
        now: _fixedNow,
        timeZone: 'Asia/Ho_Chi_Minh',
      );
      final day30 = DateTimeUtils.addDays(today, 30);
      await tester.scrollUntilVisible(
        find.byKey(ValueKey('slot_day_$day30')),
        200,
        scrollable: find.descendant(
          of: find.byKey(const ValueKey('slot_day_strip')),
          matching: find.byType(Scrollable),
        ),
      );
      expect(find.byKey(ValueKey('slot_day_$day30')), findsOneWidget);

      await tester.ensureVisible(
        find.byKey(ValueKey('slot_item_${newSlotStart.toIso8601String()}')),
      );
      await tester.tap(
        find.byKey(ValueKey('slot_item_${newSlotStart.toIso8601String()}')),
      );
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_booking_button')),
      );
      await tester.tap(find.byKey(const ValueKey('confirm_booking_button')));
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('session_card_ses-booked-201')),
        findsOneWidget,
      );
    });

    testWidgets('kéo RefreshIndicator ở tab Đặt lịch tải lại slots và ẩn slot cũ khi gói đã chọn bị loại sau refresh', (
      tester,
    ) async {
      final slotStart = DateTime.utc(2026, 12, 21, 12);
      var dropFirstEnrollment = false;

      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => dropFirstEnrollment
            ? [_enrollment(id: 'enr-2', sessionMinutes: 45)]
            : [
                _enrollment(id: 'enr-1', sessionMinutes: 60),
                _enrollment(id: 'enr-2', sessionMinutes: 45),
              ],
        slotsHandler: ({required enrollmentId, from, to}) async => [
          _slot(slotStart),
        ],
      );

      final ctx = await _pumpScheduleTab(
        tester,
        repo: repo,
        initialTabIndex: 1,
      );
      await tester.tap(
        find.byKey(ValueKey('slot_item_${slotStart.toIso8601String()}')),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('booking_confirmation_bar')),
        findsOneWidget,
      );

      final slotsBeforeRefresh = repo.fetchSlotsCalls;
      await tester.fling(
        find.byType(ListView).first,
        const Offset(0, 300),
        1000,
      );
      await tester.pumpAndSettle();
      expect(repo.fetchSlotsCalls, greaterThan(slotsBeforeRefresh));

      // Gói enr-1 biến mất sau refresh -> không được giữ slot cũ để đặt nhầm sang enr-2
      dropFirstEnrollment = true;
      await ctx.container.read(studentScheduleProvider.notifier).refresh();
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('booking_confirmation_bar')),
        findsNothing,
      );
    });

    testWidgets('loadMoreSessions reset isLoadingMore khi mutation lỗi reload, coalesce sau bookSession và không rethrow lỗi superseded', (
      tester,
    ) async {
      final page0 = List.generate(
        kSchedulePageSize,
        (i) => _session(
          id: 'ses-sr-$i',
          startsAt: _fixedNow
              .subtract(const Duration(days: 300))
              .add(Duration(hours: i)),
          endsAt: _fixedNow
              .subtract(const Duration(days: 300))
              .add(Duration(hours: i + 1)),
          status: SessionStatus.completed,
        ),
      );
      final lm1Completer = Completer<List<SessionDto>>();
      final reloadCompleter = Completer<List<SessionDto>>();
      var failLoad = false;
      var holdReload = false;
      var page1Calls = 0;

      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async {
          if (failLoad) {
            throw const ApiError(
              status: 503,
              code: 'NETWORK_ERROR',
              message: '',
              isNetworkError: true,
            );
          }
          if (status == SessionStatus.booked && from != null) return const [];
          if (page == 0) {
            if (holdReload) return reloadCompleter.future;
            return page0;
          }
          page1Calls++;
          if (page1Calls == 1) return lm1Completer.future;
          return const [];
        },
        bookHandler: ({required enrollmentId, required startsAt}) async =>
            _session(
              id: 'ses-sr-booked',
              enrollmentId: enrollmentId,
              startsAt: startsAt,
              endsAt: startsAt.add(const Duration(hours: 1)),
            ),
      );

      final ctx = await _pumpScheduleTab(tester, repo: repo);
      final notifier = ctx.container.read(studentScheduleProvider.notifier);

      final lm1 = notifier.loadMoreSessions();
      await tester.pump();
      expect(
        ctx.container.read(studentScheduleProvider).requireValue.isLoadingMore,
        isTrue,
      );

      failLoad = true;
      await notifier.bookSession(
        enrollmentId: 'enr-1',
        startsAt: _fixedNow.add(const Duration(days: 2)),
      );
      await tester.pumpAndSettle();
      expect(
        ctx.container.read(studentScheduleProvider).requireValue.isLoadingMore,
        isFalse,
      );

      // lỗi từ lm1 bị supersede -> không rethrow
      lm1Completer.completeError(
        const ApiError(
          status: 500,
          code: 'NETWORK_ERROR',
          message: '',
          isNetworkError: true,
        ),
      );
      await lm1;
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);

      // _reloadAfterMutation đang treo -> loadMoreSessions coalesce vào _refreshInFlight
      failLoad = false;
      holdReload = true;
      final bookFuture = notifier.bookSession(
        enrollmentId: 'enr-1',
        startsAt: _fixedNow.add(const Duration(days: 3)),
      );
      await tester.pump();
      final lm2 = notifier.loadMoreSessions();
      await tester.pump();
      expect(page1Calls, 1);

      reloadCompleter.complete(page0);
      await Future.wait([bookFuture, lm2]);
      await tester.pumpAndSettle();
      expect(
        ctx.container.read(studentScheduleProvider).requireValue.loadedPages,
        1,
      );
    });

    testWidgets('biên đóng phòng học exact now == endsAt + 15m đóng phòng khớp JoinService', (
      tester,
    ) async {
      final exactClose = _session(
        id: 'ses-exact-close',
        startsAt: _fixedNow.subtract(const Duration(minutes: 75)),
        endsAt: _fixedNow.subtract(const Duration(minutes: 15)),
      );
      final repo = _FakeSchedulingRepository(
        enrollmentsHandler: (_) async => [_enrollment()],
        sessionsHandler: ({studentId, status, from, page, size}) async => [
          exactClose,
        ],
      );

      await _pumpScheduleTab(tester, repo: repo, onJoinTap: (_) {});
      await tester.tap(find.byKey(const ValueKey('filter_history')));
      await tester.pumpAndSettle();
      // Đảm bảo session status BOOKED (đã hết giờ) vẫn không mở nút vào lớp
      final data = await repo.fetchSessions();
      expect(data.single.id, 'ses-exact-close');
      await tester.tap(
        find.byKey(const ValueKey('session_card_ses-exact-close')),
      );
      await tester.pumpAndSettle();
      expect(find.text('Phòng học đã đóng'), findsOneWidget);
      final btn = tester.widget<FilledButton>(
        find.byKey(const ValueKey('join_room_button')),
      );
      expect(btn.onPressed, isNull);
    });
  });
}
