import 'dart:async';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/core/network/api_error.dart';
import 'package:kemcap_mobile/features/auth/models/user_summary.dart';
import 'package:kemcap_mobile/features/auth/providers/auth_provider.dart';
import 'package:kemcap_mobile/features/learning/data/learning_repository.dart';
import 'package:kemcap_mobile/features/learning/models/student_summary_dto.dart';
import 'package:kemcap_mobile/features/scheduling/data/scheduling_repository.dart';
import 'package:kemcap_mobile/features/scheduling/models/scheduling_models.dart';
import 'package:kemcap_mobile/features/scheduling/presentation/teacher_schedule_tab.dart';
import 'package:kemcap_mobile/features/scheduling/providers/student_home_provider.dart';
import 'package:kemcap_mobile/features/scheduling/providers/teacher_schedule_provider.dart';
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
    this.sessionsHandler,
    this.outcomeHandler,
    this.cancelHandler,
  }) : super(Dio());

  Future<List<SessionDto>> Function({
    String? teacherId,
    SessionStatus? status,
    bool? outcomePending,
    int? page,
    int? size,
  })? sessionsHandler;
  Future<SessionDto> Function({
    required String sessionId,
    required SessionStatus outcome,
    String? note,
  })? outcomeHandler;
  Future<SessionDto> Function({required String sessionId, String? reason})?
  cancelHandler;

  int fetchSessionsCalls = 0;
  int cancelPreviewCalls = 0;
  int recordOutcomeCalls = 0;
  int cancelCalls = 0;

  final List<({String? teacherId, bool? outcomePending, int? page, int? size})>
  sessionQueries = [];
  final List<({String sessionId, SessionStatus outcome, String? note})>
  outcomeArgs = [];
  final List<({String sessionId, String? reason})> cancelArgs = [];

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
    sessionQueries.add((
      teacherId: teacherId,
      outcomePending: outcomePending,
      page: page,
      size: size,
    ));
    if (sessionsHandler != null) {
      return sessionsHandler!(
        teacherId: teacherId,
        status: status,
        outcomePending: outcomePending,
        page: page,
        size: size,
      );
    }
    return const [];
  }

  @override
  Future<CancelPreviewDto> previewCancelSession(String sessionId) async {
    cancelPreviewCalls++;
    throw const ApiError(status: 403, code: 'FORBIDDEN', message: 'Forbidden');
  }

  @override
  Future<SessionDto> recordOutcome({
    required String sessionId,
    required SessionStatus outcome,
    String? note,
  }) async {
    recordOutcomeCalls++;
    outcomeArgs.add((sessionId: sessionId, outcome: outcome, note: note));
    if (outcomeHandler != null) {
      return outcomeHandler!(
        sessionId: sessionId,
        outcome: outcome,
        note: note,
      );
    }
    return _session(
      id: sessionId,
      startsAt: _fixedNow.subtract(const Duration(hours: 2)),
      endsAt: _fixedNow.subtract(const Duration(hours: 1)),
      status: outcome,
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
      startsAt: _fixedNow.add(const Duration(days: 1)),
      endsAt: _fixedNow.add(const Duration(days: 1, hours: 1)),
      status: SessionStatus.teacherAbsent,
      cancelReason: reason,
    );
  }
}

class _FakeLearningRepository extends LearningRepository {
  _FakeLearningRepository({this.students = const [], this.studentsHandler})
    : super(dio: Dio());

  List<StudentSummaryDto> students;
  Future<List<StudentSummaryDto>> Function()? studentsHandler;
  int fetchStudentsCalls = 0;

  @override
  Future<List<StudentSummaryDto>> fetchStudents({
    String? q,
    String? teacherId,
    String? status,
    bool? needsConsulting,
  }) async {
    fetchStudentsCalls++;
    if (studentsHandler != null) return studentsHandler!();
    return students;
  }
}

final _fixedNow = DateTime.utc(2026, 12, 20, 10);

const _teacherA = UserSummary(
  id: 'tch-1',
  email: 'teacher1@demo.local',
  fullName: 'Giáo Viên Một',
  role: UserRole.teacher,
  timezone: 'Asia/Ho_Chi_Minh',
);

const _teacherB = UserSummary(
  id: 'tch-2',
  email: 'teacher2@demo.local',
  fullName: 'Giáo Viên Hai',
  role: UserRole.teacher,
  timezone: 'Asia/Ho_Chi_Minh',
);

SessionDto _session({
  required String id,
  String teacherId = 'tch-1',
  String studentId = 'stu-1',
  required DateTime startsAt,
  required DateTime endsAt,
  SessionStatus status = SessionStatus.booked,
  String? cancelledBy,
  String? cancelReason,
  InterruptionDecision? interruptionDecision,
}) {
  return SessionDto(
    id: id,
    enrollmentId: 'enr-1',
    teacherId: teacherId,
    studentId: studentId,
    startsAt: startsAt,
    endsAt: endsAt,
    status: status,
    cancelledBy: cancelledBy,
    cancelReason: cancelReason,
    interruptionDecision: interruptionDecision,
    version: 1,
  );
}

Future<({ProviderContainer container, _FakeAuthNotifier authNotifier})>
_pumpTeacherTab(
  WidgetTester tester, {
  required _FakeSchedulingRepository repo,
  _FakeLearningRepository? learningRepo,
  UserSummary? user = _teacherA,
  TeacherScheduleFilter initialFilter = TeacherScheduleFilter.upcoming,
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
      learningRepositoryProvider.overrideWithValue(
        learningRepo ?? _FakeLearningRepository(),
      ),
      schedulingClockProvider.overrideWithValue(() => now ?? _fixedNow),
    ],
  );
  addTearDown(container.dispose);

  await tester.pumpWidget(
    UncontrolledProviderScope(
      container: container,
      child: MaterialApp(
        home: TeacherScheduleTab(
          initialFilter: initialFilter,
          onJoinTap: onJoinTap,
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
  return (container: container, authNotifier: authNotifier);
}

void main() {
  group('TeacherScheduleTab - danh sách, outcomePending & phân trang', () {
    testWidgets('gọi đúng outcomePending=true, tách 3 nhóm và banner chuyển sang Chờ chốt', (
      tester,
    ) async {
      final upcomingSoon = _session(
        id: 'ses-up-1',
        startsAt: _fixedNow.add(const Duration(hours: 3)),
        endsAt: _fixedNow.add(const Duration(hours: 4)),
      );
      final upcomingLate = _session(
        id: 'ses-up-2',
        startsAt: _fixedNow.add(const Duration(days: 2)),
        endsAt: _fixedNow.add(const Duration(days: 2, hours: 1)),
      );
      final pendingOld = _session(
        id: 'ses-pend-old',
        startsAt: _fixedNow.subtract(const Duration(hours: 6)),
        endsAt: _fixedNow.subtract(const Duration(hours: 5)),
      );
      final pendingNew = _session(
        id: 'ses-pend-new',
        startsAt: _fixedNow.subtract(const Duration(hours: 3)),
        endsAt: _fixedNow.subtract(const Duration(hours: 2)),
      );
      final completed = _session(
        id: 'ses-done',
        startsAt: _fixedNow.subtract(const Duration(days: 1)),
        endsAt: _fixedNow.subtract(const Duration(days: 1)).add(
          const Duration(hours: 1),
        ),
        status: SessionStatus.completed,
      );

      final repo = _FakeSchedulingRepository(
        sessionsHandler: ({teacherId, status, outcomePending, page, size}) async {
          if (outcomePending == true) return [pendingNew, pendingOld];
                if (status == SessionStatus.booked) {
                  return [upcomingLate, upcomingSoon];
                }
          return [upcomingLate, upcomingSoon, pendingNew, completed];
        },
      );

      await _pumpTeacherTab(tester, repo: repo);

      expect(
        repo.sessionQueries.any(
          (q) => q.teacherId == 'tch-1' && q.page == 0 && q.size == 200,
        ),
        isTrue,
      );
      expect(
        repo.sessionQueries.any((q) => q.outcomePending == true),
        isTrue,
      );
      expect(find.text('Sắp tới (2)'), findsOneWidget);
      expect(find.text('Chờ chốt (2)'), findsOneWidget);
      expect(find.text('Lịch sử (1)'), findsOneWidget);
      expect(
        find.byKey(const ValueKey('pending_outcome_banner')),
        findsOneWidget,
      );

      final dySoon = tester
          .getTopLeft(
            find.byKey(const ValueKey('teacher_session_card_ses-up-1')),
          )
          .dy;
      final dyLate = tester
          .getTopLeft(
            find.byKey(const ValueKey('teacher_session_card_ses-up-2')),
          )
          .dy;
      expect(dySoon, lessThan(dyLate));

      await tester.tap(find.byKey(const ValueKey('pending_outcome_banner')));
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('pending_outcome_banner')),
        findsNothing,
      );
      final dyOld = tester
          .getTopLeft(
            find.byKey(const ValueKey('teacher_session_card_ses-pend-old')),
          )
          .dy;
      final dyNew = tester
          .getTopLeft(
            find.byKey(const ValueKey('teacher_session_card_ses-pend-new')),
          )
          .dy;
      expect(dyOld, lessThan(dyNew));
      expect(find.text('Cần chốt kết quả'), findsNWidgets(2));
    });

    testWidgets('trạng thái rỗng rõ ràng cho cả 3 bộ lọc', (tester) async {
      final repo = _FakeSchedulingRepository();
      await _pumpTeacherTab(tester, repo: repo);

      expect(find.text('Chưa có buổi dạy sắp tới.'), findsOneWidget);

      await tester.tap(find.byKey(const ValueKey('filter_teacher_pending')));
      await tester.pumpAndSettle();
      expect(find.text('Không có buổi nào chờ chốt kết quả.'), findsOneWidget);

      await tester.tap(find.byKey(const ValueKey('filter_teacher_history')));
      await tester.pumpAndSettle();
      expect(find.text('Chưa có lịch sử buổi dạy.'), findsOneWidget);
    });

    testWidgets('loadMoreSessions báo SnackBar khi lỗi, tải trang 1, gộp trùng ID và ẩn nút khi < 200', (
      tester,
    ) async {
      final page0 = List.generate(
        kTeacherSchedulePageSize,
        (i) => _session(
          id: 'ses-p0-$i',
          startsAt: _fixedNow.subtract(Duration(hours: 2 + i)),
          endsAt: _fixedNow.subtract(Duration(hours: 1 + i)),
          status: SessionStatus.completed,
        ),
      );
      var failPage1 = true;

      final repo = _FakeSchedulingRepository(
        sessionsHandler: ({teacherId, status, outcomePending, page, size}) async {
          if (outcomePending == true) return const [];
          if (status == SessionStatus.booked) return const [];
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
            page0.last,
            _session(
              id: 'ses-p1-extra',
              startsAt: _fixedNow.subtract(const Duration(days: 60)),
              endsAt: _fixedNow.subtract(const Duration(days: 60)).add(
                const Duration(hours: 1),
              ),
              status: SessionStatus.completed,
            ),
          ];
        },
      );

      final ctx = await _pumpTeacherTab(
        tester,
        repo: repo,
        initialFilter: TeacherScheduleFilter.history,
      );

      final loadMoreFinder = find.byKey(
        const ValueKey('teacher_load_more_button'),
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

      final data = ctx.container.read(teacherScheduleProvider).requireValue;
      expect(data.allSessions, hasLength(kTeacherSchedulePageSize + 1));
      expect(data.hasMoreSessions, isFalse);
      expect(loadMoreFinder, findsNothing);
    });
  });

  group('TeacherSessionDetailSheet - chốt kết quả, báo nghỉ & phòng học', () {
    testWidgets('BOOKED chưa tới startsAt ẩn form chốt kết quả và không bao giờ gọi cancel-preview', (
      tester,
    ) async {
      final future = _session(
        id: 'ses-future',
        startsAt: _fixedNow.add(const Duration(hours: 3)),
        endsAt: _fixedNow.add(const Duration(hours: 4)),
      );
      final repo = _FakeSchedulingRepository(
        sessionsHandler: ({teacherId, status, outcomePending, page, size}) async =>
            outcomePending == true ? const [] : [future],
      );

      await _pumpTeacherTab(tester, repo: repo);
      await tester.tap(
        find.byKey(const ValueKey('teacher_session_card_ses-future')),
      );
      await tester.pumpAndSettle();

      expect(repo.cancelPreviewCalls, 0);
      expect(
        find.byKey(const ValueKey('outcome_not_started_note')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('confirm_outcome_button')),
        findsNothing,
      );
      expect(
        find.byKey(const ValueKey('open_teacher_cancel_button')),
        findsOneWidget,
      );
    });

    for (final outcome in [
      SessionStatus.completed,
      SessionStatus.studentNoShow,
      SessionStatus.teacherAbsent,
      SessionStatus.interrupted,
    ]) {
      testWidgets('chốt kết quả ${outcome.toApi()} kèm ghi chú đã trim và chuyển sang Lịch sử', (
        tester,
      ) async {
        final pending = _session(
          id: 'ses-out-${outcome.toApi()}',
          startsAt: _fixedNow.subtract(const Duration(hours: 2)),
          endsAt: _fixedNow.subtract(const Duration(hours: 1)),
        );
        var finalized = false;

        final repo = _FakeSchedulingRepository(
          sessionsHandler: ({teacherId, status, outcomePending, page, size}) async {
                  if (outcomePending == true) {
                    return finalized ? const [] : [pending];
                  }
            if (status == SessionStatus.booked) return const [];
            return [finalized ? pending.copyWith(status: outcome) : pending];
          },
          outcomeHandler: ({required sessionId, required outcome, note}) async {
            finalized = true;
            return pending.copyWith(status: outcome);
          },
        );

        await _pumpTeacherTab(
          tester,
          repo: repo,
          initialFilter: TeacherScheduleFilter.pendingOutcome,
        );
        await tester.tap(
          find.byKey(ValueKey('teacher_session_card_${pending.id}')),
        );
        await tester.pumpAndSettle();

        await tester.ensureVisible(
          find.byKey(ValueKey('outcome_option_${outcome.toApi()}')),
        );
        await tester.tap(
          find.byKey(ValueKey('outcome_option_${outcome.toApi()}')),
        );
        await tester.pumpAndSettle();
        await tester.enterText(
          find.byKey(const ValueKey('outcome_note_input')),
          '  Ghi chú buổi học  ',
        );
        await tester.ensureVisible(
          find.byKey(const ValueKey('confirm_outcome_button')),
        );
        await tester.tap(find.byKey(const ValueKey('confirm_outcome_button')));
        await tester.pumpAndSettle();

        expect(repo.cancelPreviewCalls, 0);
        expect(repo.outcomeArgs.single.outcome, outcome);
        expect(repo.outcomeArgs.single.note, 'Ghi chú buổi học');
        expect(
          find.text('Đã chốt kết quả buổi học thành công!'),
          findsOneWidget,
        );
        expect(find.text('Chờ chốt (0)'), findsOneWidget);
        expect(find.text('Lịch sử (1)'), findsOneWidget);
      });
    }

    testWidgets('lỗi 409 INVALID_STATE_TRANSITION và SLOT_TAKEN hiện banner inline và gọi refresh', (
      tester,
    ) async {
      final pending = _session(
        id: 'ses-conflict',
        startsAt: _fixedNow.subtract(const Duration(hours: 2)),
        endsAt: _fixedNow.subtract(const Duration(hours: 1)),
      );
      var code = 'INVALID_STATE_TRANSITION';

      final repo = _FakeSchedulingRepository(
        sessionsHandler: ({teacherId, status, outcomePending, page, size}) async =>
            outcomePending == true
                ? [pending]
                : (status == SessionStatus.booked ? const [] : [pending]),
        outcomeHandler: ({required sessionId, required outcome, note}) async {
          throw ApiError(status: 409, code: code, message: '');
        },
      );

      await _pumpTeacherTab(
        tester,
        repo: repo,
        initialFilter: TeacherScheduleFilter.pendingOutcome,
      );
      await tester.tap(
        find.byKey(const ValueKey('teacher_session_card_ses-conflict')),
      );
      await tester.pumpAndSettle();

      final callsBefore = repo.fetchSessionsCalls;
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_outcome_button')),
      );
      await tester.tap(find.byKey(const ValueKey('confirm_outcome_button')));
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('teacher_sheet_error')),
        findsOneWidget,
      );
      expect(repo.fetchSessionsCalls, greaterThan(callsBefore));

      code = 'SLOT_TAKEN';
      final callsBefore2 = repo.fetchSessionsCalls;
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_outcome_button')),
      );
      await tester.tap(find.byKey(const ValueKey('confirm_outcome_button')));
      await tester.pumpAndSettle();

      expect(
        find.text('Khung giờ này vừa có người đặt, vui lòng chọn giờ khác.'),
        findsOneWidget,
      );
      expect(repo.fetchSessionsCalls, greaterThan(callsBefore2));
    });

    testWidgets('báo nghỉ bỏ trống gửi reason null, có lý do gửi chuỗi trim, lỗi hiện banner inline và không gọi cancel-preview', (
      tester,
    ) async {
      final s1 = _session(
        id: 'ses-c1',
        startsAt: _fixedNow.add(const Duration(days: 1)),
        endsAt: _fixedNow.add(const Duration(days: 1, hours: 1)),
      );
      final s2 = _session(
        id: 'ses-c2',
        startsAt: _fixedNow.add(const Duration(days: 2)),
        endsAt: _fixedNow.add(const Duration(days: 2, hours: 1)),
      );
      final sessions = [s1, s2];
      var failCancel = false;

      final repo = _FakeSchedulingRepository(
        sessionsHandler: ({teacherId, status, outcomePending, page, size}) async =>
            outcomePending == true ? const [] : List.of(sessions),
        cancelHandler: ({required sessionId, reason}) async {
          if (failCancel) {
            throw const ApiError(
              status: 500,
              code: 'INTERNAL_ERROR',
              message: '',
            );
          }
          final idx = sessions.indexWhere((s) => s.id == sessionId);
          final updated = sessions[idx].copyWith(
            status: SessionStatus.teacherAbsent,
          );
          sessions[idx] = updated;
          return updated;
        },
      );

      await _pumpTeacherTab(tester, repo: repo);

      await tester.tap(find.byKey(const ValueKey('teacher_session_card_ses-c1')));
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('open_teacher_cancel_button')),
      );
      await tester.tap(find.byKey(const ValueKey('open_teacher_cancel_button')));
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_teacher_cancel_button')),
      );
      await tester.tap(
        find.byKey(const ValueKey('confirm_teacher_cancel_button')),
      );
      await tester.pumpAndSettle();

      expect(repo.cancelPreviewCalls, 0);
      expect(repo.cancelArgs.first.reason, isNull);
      expect(find.text('Đã báo nghỉ buổi học.'), findsOneWidget);

      await tester.tap(find.byKey(const ValueKey('teacher_session_card_ses-c2')));
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('open_teacher_cancel_button')),
      );
      await tester.tap(find.byKey(const ValueKey('open_teacher_cancel_button')));
      await tester.pumpAndSettle();
      await tester.enterText(
        find.byKey(const ValueKey('teacher_cancel_reason_input')),
        '  Ốm đột xuất  ',
      );
      failCancel = true;
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_teacher_cancel_button')),
      );
      await tester.tap(
        find.byKey(const ValueKey('confirm_teacher_cancel_button')),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('teacher_sheet_error')),
        findsOneWidget,
      );

      failCancel = false;
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_teacher_cancel_button')),
      );
      await tester.tap(
        find.byKey(const ValueKey('confirm_teacher_cancel_button')),
      );
      await tester.pumpAndSettle();
      expect(repo.cancelArgs.last.reason, 'Ốm đột xuất');
    });

    testWidgets('buổi đã chốt hiển thị chỉ đọc outcome_locked_note, INTERRUPTED/MAKE_UP và phòng học theo khung giờ', (
      tester,
    ) async {
      final completed = _session(
        id: 'ses-done',
        startsAt: _fixedNow.subtract(const Duration(days: 1)),
        endsAt: _fixedNow.subtract(const Duration(days: 1)).add(
          const Duration(hours: 1),
        ),
        status: SessionStatus.completed,
      );
      final interrupted = _session(
        id: 'ses-int',
        startsAt: _fixedNow.subtract(const Duration(days: 2)),
        endsAt: _fixedNow.subtract(const Duration(days: 2)).add(
          const Duration(hours: 1),
        ),
        status: SessionStatus.interrupted,
        interruptionDecision: InterruptionDecision.makeUp,
        cancelReason: 'Rớt mạng',
      );
      final roomOpen = _session(
        id: 'ses-room',
        startsAt: _fixedNow.subtract(const Duration(minutes: 5)),
        endsAt: _fixedNow.add(const Duration(minutes: 55)),
      );
      SessionDto? joined;
      final repo = _FakeSchedulingRepository(
        sessionsHandler: ({teacherId, status, outcomePending, page, size}) async =>
            outcomePending == true
                ? const []
                : (status == SessionStatus.booked
                    ? [roomOpen]
                    : [completed, interrupted, roomOpen]),
      );

      await _pumpTeacherTab(
        tester,
        repo: repo,
        onJoinTap: (s) => joined = s,
      );

      await tester.tap(
        find.byKey(const ValueKey('teacher_session_card_ses-room')),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey('teacher_join_room_button')));
      await tester.pumpAndSettle();
      expect(joined?.id, 'ses-room');
      await tester.ensureVisible(find.byTooltip('Đóng'));
      await tester.tap(find.byTooltip('Đóng'));
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const ValueKey('filter_teacher_history')));
      await tester.pumpAndSettle();
      await tester.tap(
        find.byKey(const ValueKey('teacher_session_card_ses-done')),
      );
      await tester.pumpAndSettle();
      expect(find.byKey(const ValueKey('outcome_locked_note')), findsOneWidget);
      expect(
        find.byKey(const ValueKey('confirm_outcome_button')),
        findsNothing,
      );
      await tester.ensureVisible(find.byTooltip('Đóng'));
      await tester.tap(find.byTooltip('Đóng'));
      await tester.pumpAndSettle();

      await tester.tap(
        find.byKey(const ValueKey('teacher_session_card_ses-int')),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('teacher_interrupted_makeup_note')),
        findsOneWidget,
      );
      expect(find.text('Rớt mạng'), findsOneWidget);
    });

    testWidgets('onJoinTap == null khi phòng đang mở hiển thị Chưa thể vào lớp', (
      tester,
    ) async {
      final roomOpen = _session(
        id: 'ses-unwired',
        startsAt: _fixedNow.subtract(const Duration(minutes: 5)),
        endsAt: _fixedNow.add(const Duration(minutes: 55)),
      );
      final repo = _FakeSchedulingRepository(
        sessionsHandler: ({teacherId, status, outcomePending, page, size}) async =>
            outcomePending == true ? const [] : [roomOpen],
      );

      await _pumpTeacherTab(tester, repo: repo);
      await tester.tap(
        find.byKey(const ValueKey('teacher_session_card_ses-unwired')),
      );
      await tester.pumpAndSettle();

      expect(find.text('Chưa thể vào lớp'), findsOneWidget);
      final button = tester.widget<FilledButton>(
        find.byKey(const ValueKey('teacher_join_room_button')),
      );
      expect(button.onPressed, isNull);
    });
  });

  group('Lifecycle, Concurrency & A11y', () {
    testWidgets('đổi tài khoản tch-1 -> null -> tch-2: 0 API khi user null, ẩn modal cũ và chặn stale refresh', (
      tester,
    ) async {
      final staleRefresh = Completer<List<SessionDto>>();
      var tch1ListCalls = 0;

      final repo = _FakeSchedulingRepository(
        sessionsHandler: ({teacherId, status, outcomePending, page, size}) async {
          if (outcomePending == true) return const [];
          if (teacherId == 'tch-1') {
            if (status == SessionStatus.booked) {
              return [
                _session(
                  id: 'ses-tch-a',
                  teacherId: 'tch-1',
                  startsAt: _fixedNow.add(const Duration(days: 1)),
                  endsAt: _fixedNow.add(const Duration(days: 1, hours: 1)),
                ),
              ];
            }
            tch1ListCalls++;
            if (tch1ListCalls >= 2) return staleRefresh.future;
            return [
              _session(
                id: 'ses-tch-a',
                teacherId: 'tch-1',
                startsAt: _fixedNow.add(const Duration(days: 1)),
                endsAt: _fixedNow.add(const Duration(days: 1, hours: 1)),
              ),
            ];
          }
          return [
            _session(
              id: 'ses-tch-b',
              teacherId: 'tch-2',
              startsAt: _fixedNow.add(const Duration(days: 2)),
              endsAt: _fixedNow.add(const Duration(days: 2, hours: 1)),
            ),
          ];
        },
      );

      final ctx = await _pumpTeacherTab(tester, repo: repo);
      await tester.tap(
        find.byKey(const ValueKey('teacher_session_card_ses-tch-a')),
      );
      await tester.pumpAndSettle();

      final pendingRefresh = ctx.container
          .read(teacherScheduleProvider.notifier)
          .refresh();
      await tester.pump();

      final callsBeforeNull = repo.fetchSessionsCalls;
      ctx.authNotifier.setAuthState(const AuthState(isInitialized: true));
      await tester.pumpAndSettle();

      expect(repo.fetchSessionsCalls, callsBeforeNull);
      expect(
        find.byKey(const ValueKey('teacher_session_auth_changed')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('open_teacher_cancel_button')),
        findsNothing,
      );

      await tester.tap(find.byTooltip('Đóng'));
      await tester.pumpAndSettle();

      ctx.authNotifier.setAuthState(
        const AuthState(isInitialized: true, user: _teacherB),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('teacher_session_card_ses-tch-b')),
        findsOneWidget,
      );

      staleRefresh.complete([
        _session(
          id: 'ses-stale-a',
          teacherId: 'tch-1',
          startsAt: _fixedNow.add(const Duration(days: 1)),
          endsAt: _fixedNow.add(const Duration(days: 1, hours: 1)),
        ),
      ]);
      await pendingRefresh;
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('teacher_session_card_ses-tch-b')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('teacher_session_card_ses-stale-a')),
        findsNothing,
      );
    });

    testWidgets('loadMoreSessions cạnh tranh refresh() bỏ trang cũ và stale refresh sau recordOutcome không làm sống lại buổi chờ chốt', (
      tester,
    ) async {
      final page0 = List.generate(
        kTeacherSchedulePageSize,
        (i) => _session(
          id: 'ses-lm-$i',
          startsAt: _fixedNow.subtract(Duration(hours: 2 + i)),
          endsAt: _fixedNow.subtract(Duration(hours: 1 + i)),
          status: SessionStatus.completed,
        ),
      );
      final pendingSession = _session(
        id: 'ses-pend-race',
        startsAt: _fixedNow.subtract(const Duration(hours: 2)),
        endsAt: _fixedNow.subtract(const Duration(hours: 1)),
      );
      final stalePage1 = Completer<List<SessionDto>>();
      final staleRefresh = Completer<List<SessionDto>>();
      var phase = 0;

      final repo = _FakeSchedulingRepository(
        sessionsHandler: ({teacherId, status, outcomePending, page, size}) async {
          if (outcomePending == true) {
            return phase >= 2 ? const [] : [pendingSession];
          }
          if (status == SessionStatus.booked) return const [];
          if (page == 1) return stalePage1.future;
          if (phase == 0) return page0;
          if (phase == 1) return [pendingSession];
          if (phase == 2) return staleRefresh.future;
          return [pendingSession.copyWith(status: SessionStatus.completed)];
        },
      );

      final ctx = await _pumpTeacherTab(tester, repo: repo);
      final notifier = ctx.container.read(teacherScheduleProvider.notifier);

      final pendingLoadMore = notifier.loadMoreSessions();
      await tester.pump();

      phase = 1;
      await notifier.refresh();
      await tester.pumpAndSettle();

      stalePage1.complete([
        _session(
          id: 'ses-stale-p1',
          startsAt: _fixedNow.subtract(const Duration(days: 50)),
          endsAt: _fixedNow.subtract(const Duration(days: 50)).add(
            const Duration(hours: 1),
          ),
          status: SessionStatus.completed,
        ),
      ]);
      await pendingLoadMore;
      await tester.pumpAndSettle();

      var data = ctx.container.read(teacherScheduleProvider).requireValue;
      expect(data.sessionById('ses-stale-p1'), isNull);
      expect(data.loadedPages, 1);

      phase = 2;
      final pendingStaleRefresh = notifier.refresh();
      await tester.pump();

      phase = 3;
      await notifier.recordOutcome(
        sessionId: 'ses-pend-race',
        outcome: SessionStatus.completed,
      );
      staleRefresh.complete([pendingSession]);
      await pendingStaleRefresh;
      await tester.pumpAndSettle();

      data = ctx.container.read(teacherScheduleProvider).requireValue;
      expect(data.pendingOutcomeSessions, isEmpty);
      expect(
        data.sessionById('ses-pend-race')?.status,
        SessionStatus.completed,
      );
    });

    testWidgets('single-flight coalescing cho retry() và bấm đúp recordOutcome / cancelSession + unmount giữa chừng', (
      tester,
    ) async {
      var failInitial = true;
      final retryCompleter = Completer<List<SessionDto>>();
      final outcomeCompleter = Completer<SessionDto>();
      final cancelCompleter = Completer<SessionDto>();
      final pending = _session(
        id: 'ses-coalesce',
        startsAt: _fixedNow.subtract(const Duration(hours: 2)),
        endsAt: _fixedNow.subtract(const Duration(hours: 1)),
      );

      final repo = _FakeSchedulingRepository(
        sessionsHandler: ({teacherId, status, outcomePending, page, size}) async {
          if (failInitial) {
            throw const ApiError(
              status: 503,
              code: 'NETWORK_ERROR',
              message: '',
              isNetworkError: true,
            );
          }
          if (outcomePending == true) return [pending];
          if (status == SessionStatus.booked) return const [];
          return retryCompleter.future;
        },
        outcomeHandler: ({required sessionId, required outcome, note}) =>
            outcomeCompleter.future,
        cancelHandler: ({required sessionId, reason}) => cancelCompleter.future,
      );

      final ctx = await _pumpTeacherTab(
        tester,
        repo: repo,
        initialFilter: TeacherScheduleFilter.pendingOutcome,
      );
      // retry: (_, _) => null -> đúng 3 call cho 1 lần build() (list + outcomePending + upcoming booked)
      expect(repo.fetchSessionsCalls, 3);

      failInitial = false;
      final notifier = ctx.container.read(teacherScheduleProvider.notifier);
      final r1 = notifier.retry();
      final r2 = notifier.refresh();
      await tester.pump();
      expect(find.byType(CircularProgressIndicator), findsOneWidget);
      expect(repo.fetchSessionsCalls, 6);

      retryCompleter.complete([pending]);
      await Future.wait([r1, r2]);
      await tester.pumpAndSettle();

      await tester.tap(
        find.byKey(const ValueKey('teacher_session_card_ses-coalesce')),
      );
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_outcome_button')),
      );
      await tester.tap(find.byKey(const ValueKey('confirm_outcome_button')));
      await tester.pump();
      await tester.tap(
        find.byKey(const ValueKey('confirm_outcome_button')),
        warnIfMissed: false,
      );
      await tester.pump();
      expect(repo.recordOutcomeCalls, 1);

      await tester.pumpWidget(
        UncontrolledProviderScope(
          container: ctx.container,
          child: const MaterialApp(home: SizedBox.shrink()),
        ),
      );
      outcomeCompleter.complete(
        pending.copyWith(status: SessionStatus.completed),
      );
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);

      // Bấm đúp cancelSession + unmount giữa chừng với lỗi
      await tester.pumpWidget(
        UncontrolledProviderScope(
          container: ctx.container,
          child: const MaterialApp(
            home: TeacherScheduleTab(
              initialFilter: TeacherScheduleFilter.pendingOutcome,
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(
        find.byKey(const ValueKey('teacher_session_card_ses-coalesce')),
      );
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('open_teacher_cancel_button')),
      );
      await tester.tap(find.byKey(const ValueKey('open_teacher_cancel_button')));
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_teacher_cancel_button')),
      );
      await tester.tap(
        find.byKey(const ValueKey('confirm_teacher_cancel_button')),
      );
      await tester.pump();
      await tester.tap(
        find.byKey(const ValueKey('confirm_teacher_cancel_button')),
        warnIfMissed: false,
      );
      await tester.pump();
      expect(repo.cancelCalls, 1);

      await tester.pumpWidget(
        UncontrolledProviderScope(
          container: ctx.container,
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

    testWidgets('không overflow ở cỡ chữ 2.0x và đạt guideline vùng chạm + nhãn', (
      tester,
    ) async {
      final pending = _session(
        id: 'ses-a11y',
        startsAt: _fixedNow.subtract(const Duration(hours: 2)),
        endsAt: _fixedNow.subtract(const Duration(hours: 1)),
      );
      final repo = _FakeSchedulingRepository(
        sessionsHandler: ({teacherId, status, outcomePending, page, size}) async =>
            outcomePending == true
                ? [pending]
                : (status == SessionStatus.booked ? const [] : [pending]),
      );

      final container = ProviderContainer(
        overrides: [
          authProvider.overrideWith(
            () => _FakeAuthNotifier(
              const AuthState(isInitialized: true, user: _teacherA),
            ),
          ),
            schedulingRepositoryProvider.overrideWithValue(repo),
            learningRepositoryProvider.overrideWithValue(
              _FakeLearningRepository(
                students: const [
                  StudentSummaryDto(
                    id: 'stu-1',
                    fullName: 'Nguyễn Hoàng Phương Minh Anh',
                    email: 'anh@demo.local',
                    status: 'ACTIVE',
                    teacherIds: ['tch-1'],
                    needsConsulting: false,
                  ),
                ],
              ),
            ),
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
            home: const TeacherScheduleTab(),
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
      await expectLater(tester, meetsGuideline(androidTapTargetGuideline));
      await expectLater(tester, meetsGuideline(labeledTapTargetGuideline));

      await tester.tap(find.byKey(const ValueKey('pending_outcome_banner')));
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);

      await tester.tap(
        find.byKey(const ValueKey('teacher_session_card_ses-a11y')),
      );
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
    });

    testWidgets('unmount sheet nhận 409 INVALID_STATE_TRANSITION không ném UnmountedRefException', (
      tester,
    ) async {
      final outcomeCompleter = Completer<SessionDto>();
      final cancelCompleter = Completer<SessionDto>();
      final pending = _session(
        id: 'ses-409-unmount',
        startsAt: _fixedNow.subtract(const Duration(hours: 2)),
        endsAt: _fixedNow.subtract(const Duration(hours: 1)),
      );
      final repo = _FakeSchedulingRepository(
        sessionsHandler: ({teacherId, status, outcomePending, page, size}) async =>
            outcomePending == true
                ? [pending]
                : (status == SessionStatus.booked ? const [] : [pending]),
        outcomeHandler: ({required sessionId, required outcome, note}) =>
            outcomeCompleter.future,
        cancelHandler: ({required sessionId, reason}) => cancelCompleter.future,
      );

      final ctx = await _pumpTeacherTab(
        tester,
        repo: repo,
        initialFilter: TeacherScheduleFilter.pendingOutcome,
      );
      await tester.tap(
        find.byKey(const ValueKey('teacher_session_card_ses-409-unmount')),
      );
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_outcome_button')),
      );
      await tester.tap(find.byKey(const ValueKey('confirm_outcome_button')));
      await tester.pump();
      await tester.ensureVisible(find.byTooltip('Đóng'));
      await tester.tap(find.byTooltip('Đóng'));
      await tester.pumpAndSettle();

      outcomeCompleter.completeError(
        const ApiError(
          status: 409,
          code: 'INVALID_STATE_TRANSITION',
          message: '',
        ),
      );
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);

      await tester.tap(
        find.byKey(const ValueKey('teacher_session_card_ses-409-unmount')),
      );
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('open_teacher_cancel_button')),
      );
      await tester.tap(find.byKey(const ValueKey('open_teacher_cancel_button')));
      await tester.pumpAndSettle();
      await tester.ensureVisible(
        find.byKey(const ValueKey('confirm_teacher_cancel_button')),
      );
      await tester.tap(
        find.byKey(const ValueKey('confirm_teacher_cancel_button')),
      );
      await tester.pump();
      await tester.pumpWidget(
        UncontrolledProviderScope(
          container: ctx.container,
          child: const MaterialApp(home: SizedBox.shrink()),
        ),
      );
      cancelCompleter.completeError(
        const ApiError(
          status: 409,
          code: 'CONCURRENT_MODIFICATION',
          message: '',
        ),
      );
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
    });

    testWidgets('tch-1 -> null -> tch-1 khi modal mở vẫn khóa sheet và xóa ghi chú cũ', (
      tester,
    ) async {
      final pending = _session(
        id: 'ses-roundtrip',
        startsAt: _fixedNow.subtract(const Duration(hours: 2)),
        endsAt: _fixedNow.subtract(const Duration(hours: 1)),
      );
      final repo = _FakeSchedulingRepository(
        sessionsHandler: ({teacherId, status, outcomePending, page, size}) async =>
            outcomePending == true
                ? [pending]
                : (status == SessionStatus.booked ? const [] : [pending]),
      );

      final ctx = await _pumpTeacherTab(
        tester,
        repo: repo,
        initialFilter: TeacherScheduleFilter.pendingOutcome,
      );
      await tester.tap(
        find.byKey(const ValueKey('teacher_session_card_ses-roundtrip')),
      );
      await tester.pumpAndSettle();
      await tester.enterText(
        find.byKey(const ValueKey('outcome_note_input')),
        'Ghi chú riêng tư',
      );

      ctx.authNotifier.setAuthState(const AuthState(isInitialized: true));
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('teacher_session_auth_changed')),
        findsOneWidget,
      );

      ctx.authNotifier.setAuthState(
        const AuthState(isInitialized: true, user: _teacherA),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('teacher_session_auth_changed')),
        findsOneWidget,
      );
      expect(find.byKey(const ValueKey('confirm_outcome_button')), findsNothing);
    });

    testWidgets('>= 200 lịch sử vẫn hiện buổi sắp tới, refresh lỗi giữ nguyên dữ liệu cũ và loadMore không bị kẹt epoch', (
      tester,
    ) async {
      final page0 = List.generate(
        kTeacherSchedulePageSize,
        (i) => _session(
          id: 'ses-hist-$i',
          startsAt: _fixedNow.subtract(Duration(hours: 10 + i)),
          endsAt: _fixedNow.subtract(Duration(hours: 9 + i)),
          status: SessionStatus.completed,
        ),
      );
      final futureBooked = _session(
        id: 'ses-upcoming-safe',
        startsAt: _fixedNow.add(const Duration(days: 5)),
        endsAt: _fixedNow.add(const Duration(days: 5, hours: 1)),
      );
      var failRefresh = false;
      final stuckPage1 = Completer<List<SessionDto>>();
      var page1Calls = 0;

      final repo = _FakeSchedulingRepository(
        sessionsHandler: ({teacherId, status, outcomePending, page, size}) async {
          if (failRefresh) {
            throw const ApiError(
              status: 503,
              code: 'NETWORK_ERROR',
              message: '',
              isNetworkError: true,
            );
          }
          if (outcomePending == true) return const [];
          if (status == SessionStatus.booked) return [futureBooked];
          if (page == 0) return page0;
          page1Calls++;
          if (page1Calls == 1) return stuckPage1.future;
          return [
            _session(
              id: 'ses-hist-page1',
              startsAt: _fixedNow.subtract(const Duration(days: 90)),
              endsAt: _fixedNow.subtract(const Duration(days: 90)).add(
                const Duration(hours: 1),
              ),
              status: SessionStatus.completed,
            ),
          ];
        },
      );

      final ctx = await _pumpTeacherTab(tester, repo: repo);
      expect(
        find.byKey(const ValueKey('teacher_session_card_ses-upcoming-safe')),
        findsOneWidget,
      );

      // Refresh lỗi khi đã có dữ liệu -> giữ nguyên danh sách cũ
      failRefresh = true;
      await ctx.container.read(teacherScheduleProvider.notifier).refresh();
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('teacher_session_card_ses-upcoming-safe')),
        findsOneWidget,
      );

      // loadMore #1 treo -> refresh() reset _loadMoreInFlight -> loadMore #2 gửi request mới được
      failRefresh = false;
      final notifier = ctx.container.read(teacherScheduleProvider.notifier);
      final lm1 = notifier.loadMoreSessions();
      await tester.pump();
      await notifier.refresh();
      await tester.pumpAndSettle();
      await notifier.loadMoreSessions();
      await tester.pumpAndSettle();
      stuckPage1.complete(const []);
      await lm1;

      expect(page1Calls, 2);
      expect(
        ctx.container
            .read(teacherScheduleProvider)
            .requireValue
            .sessionById('ses-hist-page1'),
        isNotNull,
      );
    });

    testWidgets('isLoadingMore reset khi refresh lỗi hoặc optimistic mutation lỗi reload; superseded catch không rethrow', (
      tester,
    ) async {
      final page0 = List.generate(
        kTeacherSchedulePageSize,
        (i) => _session(
          id: 'ses-lmr-$i',
          startsAt: _fixedNow.subtract(Duration(hours: 10 + i)),
          endsAt: _fixedNow.subtract(Duration(hours: 9 + i)),
          status: SessionStatus.completed,
        ),
      );
      final pending = _session(
        id: 'ses-lmr-pend',
        startsAt: _fixedNow.subtract(const Duration(hours: 2)),
        endsAt: _fixedNow.subtract(const Duration(hours: 1)),
      );
      final loadMoreCompleter = Completer<List<SessionDto>>();
      var failLoad = false;

      final repo = _FakeSchedulingRepository(
        sessionsHandler: ({teacherId, status, outcomePending, page, size}) async {
          if (failLoad) {
            throw const ApiError(
              status: 503,
              code: 'NETWORK_ERROR',
              message: '',
              isNetworkError: true,
            );
          }
          if (outcomePending == true) return [pending];
          if (status == SessionStatus.booked) return const [];
          if (page == 0) return page0;
          return loadMoreCompleter.future;
        },
      );

      final ctx = await _pumpTeacherTab(tester, repo: repo);
      final notifier = ctx.container.read(teacherScheduleProvider.notifier);

      // (a) refresh lỗi trong khi loadMore đang chạy -> reset isLoadingMore và không rethrow lỗi superseded
      final lm1 = notifier.loadMoreSessions();
      await tester.pump();
      expect(
        ctx.container.read(teacherScheduleProvider).requireValue.isLoadingMore,
        isTrue,
      );
      failLoad = true;
      await notifier.refresh();
      await tester.pumpAndSettle();
      expect(
        ctx.container.read(teacherScheduleProvider).requireValue.isLoadingMore,
        isFalse,
      );
      loadMoreCompleter.completeError(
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

      // (b) recordOutcome + _reloadAfterMutation lỗi mạng -> isLoadingMore vẫn reset về false
      final lm2Completer = Completer<List<SessionDto>>();
      repo.sessionsHandler = ({teacherId, status, outcomePending, page, size}) async {
        if (failLoad) {
          throw const ApiError(
            status: 503,
            code: 'NETWORK_ERROR',
            message: '',
            isNetworkError: true,
          );
        }
        if (outcomePending == true) return [pending];
        if (status == SessionStatus.booked) return const [];
        if (page == 0) return page0;
        return lm2Completer.future;
      };
      failLoad = false;
      final lm2 = notifier.loadMoreSessions();
      await tester.pump();
      expect(
        ctx.container.read(teacherScheduleProvider).requireValue.isLoadingMore,
        isTrue,
      );
      failLoad = true;
      await notifier.recordOutcome(
        sessionId: 'ses-lmr-pend',
        outcome: SessionStatus.completed,
      );
      await tester.pumpAndSettle();
      expect(
        ctx.container.read(teacherScheduleProvider).requireValue.isLoadingMore,
        isFalse,
      );
      lm2Completer.complete(const []);
      await lm2;
    });

    testWidgets('loadMoreSessions ngay sau recordOutcome coalesce với _reloadAfterMutation và không bỏ sót trang 1', (
      tester,
    ) async {
      final page0 = List.generate(
        kTeacherSchedulePageSize,
        (i) => _session(
          id: 'ses-coal-$i',
          startsAt: _fixedNow.subtract(Duration(hours: 10 + i)),
          endsAt: _fixedNow.subtract(Duration(hours: 9 + i)),
          status: SessionStatus.completed,
        ),
      );
      final pending = _session(
        id: 'ses-coal-pend',
        startsAt: _fixedNow.subtract(const Duration(hours: 2)),
        endsAt: _fixedNow.subtract(const Duration(hours: 1)),
      );
      final reloadCompleter = Completer<List<SessionDto>>();
      var phase = 0;
      final pagesCalled = <int?>[];

      final repo = _FakeSchedulingRepository(
        sessionsHandler: ({teacherId, status, outcomePending, page, size}) async {
                if (outcomePending == true) {
                  return phase == 0 ? [pending] : const [];
                }
          if (status == SessionStatus.booked) return const [];
          pagesCalled.add(page);
          if (phase == 0 && page == 0) return page0;
          if (phase == 1 && page == 0) return reloadCompleter.future;
          return const [];
        },
      );

      final ctx = await _pumpTeacherTab(tester, repo: repo);
      final notifier = ctx.container.read(teacherScheduleProvider.notifier);

      phase = 1;
      await notifier.recordOutcome(
        sessionId: 'ses-coal-pend',
        outcome: SessionStatus.completed,
      );
      final lm = notifier.loadMoreSessions();
      await tester.pump();

      // Phải coalesce vào _reloadAfterMutation, chưa gọi page 1 song song
      expect(pagesCalled.where((p) => p == 1), isEmpty);

      reloadCompleter.complete(page0);
      await lm;
      await tester.pumpAndSettle();

      expect(
        ctx.container.read(teacherScheduleProvider).requireValue.loadedPages,
        1,
      );
    });

    testWidgets('TEACHER_ABSENT do hủy trước giờ ẩn outcome_locked_note; biên đóng phòng exact < closesAt và nút retry hoạt động', (
      tester,
    ) async {
      final cancelledBeforeStart = _session(
        id: 'ses-teacher-cancel',
        startsAt: _fixedNow.subtract(const Duration(days: 1)),
        endsAt: _fixedNow.subtract(const Duration(days: 1)).add(
          const Duration(hours: 1),
        ),
        status: SessionStatus.teacherAbsent,
        cancelledBy: 'tch-1',
      );
      final roomNotOpen = _session(
        id: 'ses-room-early',
        startsAt: _fixedNow.add(const Duration(minutes: 10, seconds: 1)),
        endsAt: _fixedNow.add(const Duration(minutes: 70, seconds: 1)),
      );
      final roomExactClose = _session(
        id: 'ses-room-close',
        startsAt: _fixedNow.subtract(const Duration(minutes: 75)),
        endsAt: _fixedNow.subtract(const Duration(minutes: 15)),
      );
      var failInitial = true;

      final repo = _FakeSchedulingRepository(
        sessionsHandler: ({teacherId, status, outcomePending, page, size}) async {
          if (failInitial) {
            throw const ApiError(
              status: 503,
              code: 'NETWORK_ERROR',
              message: '',
              isNetworkError: true,
            );
          }
          if (outcomePending == true) return [roomExactClose];
          if (status == SessionStatus.booked) return [roomNotOpen];
          return [cancelledBeforeStart, roomNotOpen, roomExactClose];
        },
      );

      await _pumpTeacherTab(tester, repo: repo, onJoinTap: (_) {});
      expect(
        find.byKey(const ValueKey('teacher_schedule_retry_button')),
        findsOneWidget,
      );
      failInitial = false;
      await tester.tap(
        find.byKey(const ValueKey('teacher_schedule_retry_button')),
      );
      await tester.pumpAndSettle();

      // Buổi chưa tới giờ mở phòng
      await tester.tap(
        find.byKey(const ValueKey('teacher_session_card_ses-room-early')),
      );
      await tester.pumpAndSettle();
      expect(find.text('Phòng học chưa tới giờ mở'), findsOneWidget);
      await tester.tap(find.byTooltip('Đóng'));
      await tester.pumpAndSettle();

      // Đúng mốc endsAt + 15m -> phòng đã đóng (khớp JoinService.java:53)
      await tester.tap(find.byKey(const ValueKey('filter_teacher_pending')));
      await tester.pumpAndSettle();
      await tester.tap(
        find.byKey(const ValueKey('teacher_session_card_ses-room-close')),
      );
      await tester.pumpAndSettle();
      expect(find.text('Phòng học đã đóng'), findsOneWidget);
      final closeBtn = tester.widget<FilledButton>(
        find.byKey(const ValueKey('teacher_join_room_button')),
      );
      expect(closeBtn.onPressed, isNull);
      await tester.tap(find.byTooltip('Đóng'));
      await tester.pumpAndSettle();

      // TEACHER_ABSENT có cancelledBy != null -> ẩn outcome_locked_note
      await tester.tap(find.byKey(const ValueKey('filter_teacher_history')));
      await tester.pumpAndSettle();
      await tester.tap(
        find.byKey(const ValueKey('teacher_session_card_ses-teacher-cancel')),
      );
      await tester.pumpAndSettle();
      expect(find.byKey(const ValueKey('outcome_locked_note')), findsNothing);
    });
  });

  group('BUG-06: hiển thị tên học viên trên Lịch dạy & chi tiết buổi', () {
    StudentSummaryDto student(String id, String name) => StudentSummaryDto(
      id: id,
      fullName: name,
      email: '$id@demo.local',
      status: 'ACTIVE',
      teacherIds: const ['tch-1'],
      needsConsulting: false,
    );

    testWidgets(
      'hiện tên học viên ở cả 3 bộ lọc và trong sheet chi tiết; fallback khi thiếu/rỗng',
      (tester) async {
        final upcoming = _session(
          id: 'ses-up',
          studentId: 'stu-1',
          startsAt: _fixedNow.add(const Duration(hours: 3)),
          endsAt: _fixedNow.add(const Duration(hours: 4)),
        );
        final pending = _session(
          id: 'ses-pend',
          studentId: 'stu-1',
          startsAt: _fixedNow.subtract(const Duration(hours: 3)),
          endsAt: _fixedNow.subtract(const Duration(hours: 2)),
        );
        final historyUnknown = _session(
          id: 'ses-hist-unk',
          studentId: 'stu-unknown',
          startsAt: _fixedNow.subtract(const Duration(days: 2)),
          endsAt: _fixedNow
              .subtract(const Duration(days: 2))
              .add(const Duration(hours: 1)),
          status: SessionStatus.completed,
        );
        final historyBlank = _session(
          id: 'ses-hist-blank',
          studentId: 'stu-blank',
          startsAt: _fixedNow.subtract(const Duration(days: 3)),
          endsAt: _fixedNow
              .subtract(const Duration(days: 3))
              .add(const Duration(hours: 1)),
          status: SessionStatus.completed,
        );

        final repo = _FakeSchedulingRepository(
          sessionsHandler:
              ({teacherId, status, outcomePending, page, size}) async {
                if (outcomePending == true) return [pending];
                if (status == SessionStatus.booked) return [upcoming];
                return [upcoming, pending, historyUnknown, historyBlank];
              },
        );
        final learningRepo = _FakeLearningRepository(
          students: [
            student('stu-1', 'Lê Hoàng An'),
            student('stu-blank', '   '),
          ],
        );

        await _pumpTeacherTab(tester, repo: repo, learningRepo: learningRepo);
        expect(find.text('Học viên: Lê Hoàng An'), findsOneWidget);

        await tester.tap(find.byKey(const ValueKey('filter_teacher_pending')));
        await tester.pumpAndSettle();
        expect(find.text('Học viên: Lê Hoàng An'), findsOneWidget);

        await tester.tap(
          find.byKey(const ValueKey('teacher_session_card_ses-pend')),
        );
        await tester.pumpAndSettle();
        expect(
          find.byKey(const ValueKey('teacher_sheet_student_name')),
          findsOneWidget,
        );
        expect(
          tester
              .widget<Text>(
                find.byKey(const ValueKey('teacher_sheet_student_name')),
              )
              .data,
          'Học viên: Lê Hoàng An',
        );
        await tester.tap(find.byTooltip('Đóng'));
        await tester.pumpAndSettle();

        await tester.tap(find.byKey(const ValueKey('filter_teacher_history')));
        await tester.pumpAndSettle();
        expect(find.text('Chưa rõ tên học viên'), findsNWidgets(2));
      },
    );

    testWidgets(
      'lỗi tải /students fallback "Chưa rõ tên học viên" và tự tải lại khi bấm Tải lại sau khi có mạng',
      (tester) async {
        var offline = true;
        final upcoming = _session(
          id: 'ses-off',
          studentId: 'stu-1',
          startsAt: _fixedNow.add(const Duration(hours: 3)),
          endsAt: _fixedNow.add(const Duration(hours: 4)),
        );
        final repo = _FakeSchedulingRepository(
          sessionsHandler:
              ({teacherId, status, outcomePending, page, size}) async {
                if (outcomePending == true) return const [];
                return [upcoming];
              },
        );
        final learningRepo = _FakeLearningRepository(
          studentsHandler: () async {
            if (offline) {
              throw const ApiError(
                status: 0,
                code: 'NETWORK_ERROR',
                message: 'Không thể kết nối máy chủ.',
                isNetworkError: true,
              );
            }
            return [student('stu-1', 'Phạm Thu Hà')];
          },
        );

        await _pumpTeacherTab(tester, repo: repo, learningRepo: learningRepo);
        expect(find.text('Chưa rõ tên học viên'), findsOneWidget);
        expect(learningRepo.fetchStudentsCalls, 1);

        // Có mạng lại -> bấm Tải lại sẽ gọi lại /students và cập nhật tên
        offline = false;
        await tester.tap(find.byTooltip('Tải lại'));
        await tester.pumpAndSettle();
        expect(learningRepo.fetchStudentsCalls, 2);
        expect(find.text('Học viên: Phạm Thu Hà'), findsOneWidget);

        // Đang có dữ liệu rồi lại mất mạng -> Tải lại không xóa tên đã có
        offline = true;
        await tester.tap(find.byTooltip('Tải lại'));
        await tester.pumpAndSettle();
        expect(learningRepo.fetchStudentsCalls, 2);
        expect(find.text('Học viên: Phạm Thu Hà'), findsOneWidget);
      },
    );

    testWidgets(
      'chưa có buổi dạy nào bấm Tải lại không gọi thừa GET /students',
      (tester) async {
        final repo = _FakeSchedulingRepository();
        final learningRepo = _FakeLearningRepository();
        await _pumpTeacherTab(tester, repo: repo, learningRepo: learningRepo);
        expect(learningRepo.fetchStudentsCalls, 0);

        await tester.tap(find.byTooltip('Tải lại'));
        await tester.pumpAndSettle();
        expect(learningRepo.fetchStudentsCalls, 0);
      },
    );

    testWidgets(
      'sheet cập nhật tên reactively khi /students hoàn tất và unmount giữa chừng không lỗi',
      (tester) async {
        final completer = Completer<List<StudentSummaryDto>>();
        final upcoming = _session(
          id: 'ses-async',
          studentId: 'stu-1',
          startsAt: _fixedNow.add(const Duration(hours: 3)),
          endsAt: _fixedNow.add(const Duration(hours: 4)),
        );
        final repo = _FakeSchedulingRepository(
          sessionsHandler:
              ({teacherId, status, outcomePending, page, size}) async {
                if (outcomePending == true) return const [];
                return [upcoming];
              },
        );
        final learningRepo = _FakeLearningRepository(
          studentsHandler: () => completer.future,
        );

        await _pumpTeacherTab(tester, repo: repo, learningRepo: learningRepo);
        expect(find.text('Chưa rõ tên học viên'), findsOneWidget);

        await tester.tap(
          find.byKey(const ValueKey('teacher_session_card_ses-async')),
        );
        await tester.pumpAndSettle();
        expect(
          tester
              .widget<Text>(
                find.byKey(const ValueKey('teacher_sheet_student_name')),
              )
              .data,
          'Chưa rõ tên học viên',
        );

        completer.complete([student('stu-1', 'Lê Hoàng An')]);
        await tester.pumpAndSettle();
        expect(
          tester
              .widget<Text>(
                find.byKey(const ValueKey('teacher_sheet_student_name')),
              )
              .data,
          'Học viên: Lê Hoàng An',
        );

        // Unmount khi request /students mới vẫn đang treo -> hoàn tất không ném lỗi
        final lateCompleter = Completer<List<StudentSummaryDto>>();
        final lateLearningRepo = _FakeLearningRepository(
          studentsHandler: () => lateCompleter.future,
        );
        await _pumpTeacherTab(
          tester,
          repo: repo,
          learningRepo: lateLearningRepo,
        );
        await tester.pumpWidget(const MaterialApp(home: SizedBox.shrink()));
        lateCompleter.complete([student('stu-1', 'Late Name')]);
        await tester.pumpAndSettle();
        expect(tester.takeException(), isNull);
      },
    );

    testWidgets(
      'đổi giáo viên khi sheet đang mở khóa sheet và không rò tên học viên',
      (tester) async {
        final sessionA = _session(
          id: 'ses-a-open',
          teacherId: 'tch-1',
          studentId: 'stu-a',
          startsAt: _fixedNow.add(const Duration(hours: 3)),
          endsAt: _fixedNow.add(const Duration(hours: 4)),
        );
        final repo = _FakeSchedulingRepository(
          sessionsHandler:
              ({teacherId, status, outcomePending, page, size}) async {
                if (outcomePending == true) return const [];
                return teacherId == 'tch-1' ? [sessionA] : const [];
              },
        );
        final learningRepo = _FakeLearningRepository(
          studentsHandler: () async => [student('stu-a', 'Lê Hoàng An')],
        );
        final mounted = await _pumpTeacherTab(
          tester,
          repo: repo,
          learningRepo: learningRepo,
        );
        await tester.tap(
          find.byKey(const ValueKey('teacher_session_card_ses-a-open')),
        );
        await tester.pumpAndSettle();
        expect(find.text('Học viên: Lê Hoàng An'), findsWidgets);

        mounted.authNotifier.setAuthState(
          const AuthState(isInitialized: true, user: _teacherB),
        );
        await tester.pumpAndSettle();
        expect(
          find.byKey(const ValueKey('teacher_session_auth_changed')),
          findsOneWidget,
        );
        expect(
          find.byKey(const ValueKey('teacher_sheet_student_name')),
          findsNothing,
        );
        expect(find.text('Học viên: Lê Hoàng An'), findsNothing);
      },
    );

    testWidgets('đổi giáo viên A -> null -> B xóa sạch tên học viên cũ', (
      tester,
    ) async {
      var activeTeacher = 'tch-1';
      final sessionA = _session(
        id: 'ses-a',
        teacherId: 'tch-1',
        studentId: 'stu-a',
        startsAt: _fixedNow.add(const Duration(hours: 3)),
        endsAt: _fixedNow.add(const Duration(hours: 4)),
      );
      final sessionB = _session(
        id: 'ses-b',
        teacherId: 'tch-2',
        studentId: 'stu-b',
        startsAt: _fixedNow.add(const Duration(hours: 4)),
        endsAt: _fixedNow.add(const Duration(hours: 5)),
      );
      final repo = _FakeSchedulingRepository(
        sessionsHandler:
            ({teacherId, status, outcomePending, page, size}) async {
              final target = teacherId == 'tch-2' ? sessionB : sessionA;
              if (outcomePending == true) return const [];
              return [target];
            },
      );
      final learningRepo = _FakeLearningRepository(
        studentsHandler: () async => activeTeacher == 'tch-2'
            ? [student('stu-b', 'Võ Quốc Bảo')]
            : [student('stu-a', 'Lê Hoàng An')],
      );

      final mounted = await _pumpTeacherTab(
        tester,
        repo: repo,
        learningRepo: learningRepo,
      );
      expect(find.text('Học viên: Lê Hoàng An'), findsOneWidget);

      mounted.authNotifier.setAuthState(const AuthState(isInitialized: true));
      await tester.pumpAndSettle();
      expect(find.text('Học viên: Lê Hoàng An'), findsNothing);

      activeTeacher = 'tch-2';
      mounted.authNotifier.setAuthState(
        const AuthState(isInitialized: true, user: _teacherB),
      );
      await tester.pumpAndSettle();
      expect(find.text('Học viên: Lê Hoàng An'), findsNothing);
      expect(find.text('Học viên: Võ Quốc Bảo'), findsOneWidget);
    });

    testWidgets(
      'có buổi của học viên mới bấm Tải lại gọi lại GET /students và hiện đúng tên',
      (tester) async {
        final session1 = _session(
          id: 'ses-1',
          studentId: 'stu-1',
          startsAt: _fixedNow.add(const Duration(hours: 2)),
          endsAt: _fixedNow.add(const Duration(hours: 3)),
        );
        final session2 = _session(
          id: 'ses-2',
          studentId: 'stu-new',
          startsAt: _fixedNow.add(const Duration(hours: 4)),
          endsAt: _fixedNow.add(const Duration(hours: 5)),
        );
        var hasNewBooking = false;
        final repo = _FakeSchedulingRepository(
          sessionsHandler:
              ({teacherId, status, outcomePending, page, size}) async {
                if (outcomePending == true) return const [];
                return hasNewBooking ? [session1, session2] : [session1];
              },
        );
        final learningRepo = _FakeLearningRepository(
          studentsHandler: () async => hasNewBooking
              ? [
                  student('stu-1', 'Lê Hoàng An'),
                  student('stu-new', 'Trần Minh Quân'),
                ]
              : [student('stu-1', 'Lê Hoàng An')],
        );

        await _pumpTeacherTab(tester, repo: repo, learningRepo: learningRepo);
        expect(find.text('Học viên: Lê Hoàng An'), findsOneWidget);
        expect(learningRepo.fetchStudentsCalls, 1);

        // Học viên mới đặt buổi -> bấm Tải lại phải tải lại /students để hiện tên mới
        hasNewBooking = true;
        await tester.tap(find.byTooltip('Tải lại'));
        await tester.pumpAndSettle();
        expect(learningRepo.fetchStudentsCalls, 2);
        expect(find.text('Học viên: Lê Hoàng An'), findsOneWidget);
        expect(find.text('Học viên: Trần Minh Quân'), findsOneWidget);
        expect(find.text('Chưa rõ tên học viên'), findsNothing);
      },
    );

    testWidgets(
      'tải lịch lỗi/offline không gọi lại GET /students dù có studentId chưa biết',
      (tester) async {
        final sessionUnknown = _session(
          id: 'ses-unknown',
          studentId: 'stu-missing',
          startsAt: _fixedNow.add(const Duration(hours: 2)),
          endsAt: _fixedNow.add(const Duration(hours: 3)),
        );
        var scheduleOffline = false;
        final repo = _FakeSchedulingRepository(
          sessionsHandler:
              ({teacherId, status, outcomePending, page, size}) async {
                if (scheduleOffline) {
                  throw const ApiError(
                    status: 0,
                    code: 'NETWORK_ERROR',
                    message: 'Mất kết nối',
                  );
                }
                if (outcomePending == true) return const [];
                return [sessionUnknown];
              },
        );
        final learningRepo = _FakeLearningRepository(
          studentsHandler: () async => [student('stu-1', 'Lê Hoàng An')],
        );

        await _pumpTeacherTab(tester, repo: repo, learningRepo: learningRepo);
        expect(learningRepo.fetchStudentsCalls, 1);

        scheduleOffline = true;
        await tester.tap(find.byTooltip('Tải lại'));
        await tester.pumpAndSettle();
        expect(learningRepo.fetchStudentsCalls, 1);
      },
    );
  });
}
