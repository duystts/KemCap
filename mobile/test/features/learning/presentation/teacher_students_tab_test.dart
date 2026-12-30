import 'dart:async';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/core/network/api_error.dart';
import 'package:kemcap_mobile/features/auth/models/user_summary.dart';
import 'package:kemcap_mobile/features/auth/providers/auth_provider.dart';
import 'package:kemcap_mobile/features/learning/data/learning_repository.dart';
import 'package:kemcap_mobile/features/learning/models/assignment_dto.dart';
import 'package:kemcap_mobile/features/learning/models/learning_path_dto.dart';
import 'package:kemcap_mobile/features/learning/models/session_report_dto.dart';
import 'package:kemcap_mobile/features/learning/models/student_summary_dto.dart';
import 'package:kemcap_mobile/features/learning/presentation/teacher_students_tab.dart';
import 'package:kemcap_mobile/features/scheduling/data/scheduling_repository.dart';
import 'package:kemcap_mobile/features/scheduling/models/scheduling_models.dart';
import 'package:kemcap_mobile/features/scheduling/providers/teacher_schedule_provider.dart';
import 'package:material_ui/material_ui.dart';

const _teacherA = UserSummary(
  id: 't-1',
  email: 'teacher1@demo.local',
  fullName: 'Nguyễn Thị Lan',
  role: UserRole.teacher,
  timezone: 'Asia/Ho_Chi_Minh',
);

const _teacherB = UserSummary(
  id: 't-2',
  email: 'teacher2@demo.local',
  fullName: 'Trần Minh Quang',
  role: UserRole.teacher,
  timezone: 'Asia/Ho_Chi_Minh',
);

class _ControllableAuthNotifier extends AuthNotifier {
  _ControllableAuthNotifier(this._initial);

  final UserSummary? _initial;

  @override
  AuthState build() => AuthState(user: _initial, isInitialized: true);

  void setUser(UserSummary? user) {
    state = AuthState(user: user, isInitialized: true);
  }
}

class _FakeTeacherLearningRepository extends LearningRepository {
  _FakeTeacherLearningRepository({
    this.pendingReports = const [],
    this.students = const [],
    this.assignments = const [],
    this.reportsBySession = const {},
    this.pathsByStudent = const {},
    this.pendingReportsError,
    this.submitReportError,
    this.gradeError,
  }) : super(dio: Dio());

  List<ReportListItem> pendingReports;
  final List<StudentSummaryDto> students;
  List<AssignmentDto> assignments;
  final Map<String, SessionReportDto> reportsBySession;
  final Map<String, LearningPathDto?> pathsByStudent;
  Object? pendingReportsError;
  Object? submitReportError;
  Object? gradeError;
  Completer<void>? pendingReportsGate;
  Completer<void>? submitReportGate;
  Completer<void>? gradeGate;

  int fetchPendingCalls = 0;
  int fetchStudentsCalls = 0;
  int fetchReportCalls = 0;
  int fetchPathCalls = 0;
  int submitReportCalls = 0;
  SubmitReportRequest? lastSubmittedReport;
  int gradeCalls = 0;
  double? lastGradedScore;
  String? lastGradedFeedback;
  int fetchAssignmentsCalls = 0;

  @override
  Future<List<ReportListItem>> fetchSessionReports({String? status}) async {
    fetchPendingCalls++;
    if (pendingReportsGate != null) {
      await pendingReportsGate!.future;
    }
    if (pendingReportsError != null) throw pendingReportsError!;
    return pendingReports;
  }

  @override
  Future<List<StudentSummaryDto>> fetchStudents({
    String? q,
    String? teacherId,
    String? status,
    bool? needsConsulting,
  }) async {
    fetchStudentsCalls++;
    return students;
  }

  @override
  Future<List<AssignmentDto>> fetchAssignments({
    String? studentId,
    String? status,
  }) async {
    fetchAssignmentsCalls++;
    return assignments;
  }

  @override
  Future<SessionReportDto> fetchSessionReport(String sessionId) async {
    fetchReportCalls++;
    final report = reportsBySession[sessionId];
    if (report != null) return report;
    throw const ApiError(status: 404, code: 'NOT_FOUND', message: 'Not found');
  }

  @override
  Future<LearningPathDto?> fetchLearningPath(String studentId) async {
    fetchPathCalls++;
    return pathsByStudent[studentId];
  }

  @override
  Future<SessionReportDto> submitSessionReport(
    String sessionId,
    SubmitReportRequest request,
  ) async {
    submitReportCalls++;
    lastSubmittedReport = request;
    if (submitReportGate != null) {
      await submitReportGate!.future;
    }
    if (submitReportError != null) throw submitReportError!;
    final current = reportsBySession[sessionId]!;
    pendingReports = pendingReports
        .where((item) => item.sessionId != sessionId)
        .toList();
    return SessionReportDto(
      id: current.id,
      sessionId: current.sessionId,
      teacherId: current.teacherId,
      studentId: current.studentId,
      status: 'SUBMITTED',
      sessionEndsAt: current.sessionEndsAt,
      dueAt: current.dueAt,
      overdue: current.overdue,
      onTime: !current.overdue,
      taughtTopicIds: request.taughtTopicIds,
      scores: request.scores,
      comment: request.comment,
      submittedAt: DateTime.utc(2026, 12, 22, 12),
      teacherAssigned: current.teacherAssigned,
    );
  }

  @override
  Future<AssignmentDto> gradeAssignment(
    String id, {
    required double score,
    String? feedback,
  }) async {
    gradeCalls++;
    lastGradedScore = score;
    lastGradedFeedback = feedback;
    if (gradeGate != null) {
      await gradeGate!.future;
    }
    if (gradeError != null) throw gradeError!;
    final old = assignments.firstWhere((a) => a.id == id);
    final updated = AssignmentDto(
      id: old.id,
      sessionId: old.sessionId,
      studentId: old.studentId,
      teacherId: old.teacherId,
      title: old.title,
      instructions: old.instructions,
      dueAt: old.dueAt,
      status: 'GRADED',
      submission: AssignmentSubmission(
        textAnswer: old.submission?.textAnswer ?? '',
        submittedAt: old.submission?.submittedAt ?? DateTime.utc(2026, 12, 20),
        late: old.submission?.late ?? false,
        score: score,
        feedback: feedback,
      ),
    );
    assignments = [
      for (final item in assignments)
        if (item.id == id) updated else item,
    ];
    return updated;
  }
}

class _StubSchedulingRepo extends SchedulingRepository {
  _StubSchedulingRepo({required this.onCompleted}) : super(Dio());

  final VoidCallback onCompleted;

  @override
  Future<List<SessionDto>> fetchSessions({
    SessionStatus? status,
    DateTime? from,
    DateTime? to,
    String? teacherId,
    String? studentId,
    bool? outcomePending,
    int? page,
    int? size,
  }) async =>
      const [];

  @override
  Future<SessionDto> recordOutcome({
    required String sessionId,
    required SessionStatus outcome,
    String? note,
  }) async {
    if (outcome == SessionStatus.completed) {
      onCompleted();
    }
    return SessionDto(
      id: sessionId,
      enrollmentId: 'en-1',
      teacherId: 't-1',
      studentId: 's-1',
      startsAt: DateTime.utc(2026, 12, 29, 9),
      endsAt: DateTime.utc(2026, 12, 29, 10),
      status: outcome,
      version: 2,
    );
  }
}

void main() {
  Widget buildSubject(
    _FakeTeacherLearningRepository repo, {
    _ControllableAuthNotifier? authNotifier,
    double textScaleFactor = 1.0,
  }) {
    final notifier = authNotifier ?? _ControllableAuthNotifier(_teacherA);
    return ProviderScope(
      overrides: [
        authProvider.overrideWith(() => notifier),
        learningRepositoryProvider.overrideWithValue(repo),
      ],
      child: MaterialApp(
        builder: (context, child) {
          final mq = MediaQuery.of(context);
          return MediaQuery(
            data: mq.copyWith(textScaler: TextScaler.linear(textScaleFactor)),
            child: child!,
          );
        },
        home: const TeacherStudentsTab(),
      ),
    );
  }

  testWidgets(
      'Hiển thị phiếu chờ nộp (sắp xếp dueAt, Quá hạn) và lọc danh sách học viên',
      (tester) async {
    final repo = _FakeTeacherLearningRepository(
      pendingReports: [
        ReportListItem(
          sessionId: 'ses-later',
          teacherId: 't-1',
          studentId: 's-2',
          studentName: 'Trần Gia Bảo',
          status: 'PENDING',
          sessionEndsAt: DateTime.utc(2026, 12, 22, 9),
          dueAt: DateTime.utc(2026, 12, 23, 9),
          overdue: false,
        ),
        ReportListItem(
          sessionId: 'ses-sooner',
          teacherId: 't-1',
          studentId: 's-1',
          studentName: 'Nguyễn Minh Anh',
          status: 'PENDING',
          sessionEndsAt: DateTime.utc(2026, 12, 20, 9),
          dueAt: DateTime.utc(2026, 12, 21, 9),
          overdue: true,
        ),
      ],
      students: const [
        StudentSummaryDto(
          id: 's-1',
          fullName: 'Nguyễn Minh Anh',
          email: 'student1@demo.local',
          status: 'ACTIVE',
          selfReportedLevel: 'B1',
          teacherIds: ['t-1'],
          needsConsulting: true,
        ),
        StudentSummaryDto(
          id: 's-2',
          fullName: 'Trần Gia Bảo',
          email: 'student2@demo.local',
          status: 'ACTIVE',
          teacherIds: ['t-1'],
          needsConsulting: false,
        ),
      ],
    );

    await tester.pumpWidget(buildSubject(repo));
    await tester.pumpAndSettle();

    expect(find.text('Phiếu đánh giá cần nộp'), findsOneWidget);
    expect(find.text('Quá hạn'), findsOneWidget);
    final soonerY = tester
        .getTopLeft(find.byKey(const ValueKey('open_report_ses-sooner')))
        .dy;
    final laterY = tester
        .getTopLeft(find.byKey(const ValueKey('open_report_ses-later')))
        .dy;
    expect(soonerY, lessThan(laterY));

    final listScrollable = find
        .descendant(
          of: find.byType(ListView),
          matching: find.byType(Scrollable),
        )
        .first;

    await tester.scrollUntilVisible(
      find.text('CEFR B1'),
      200,
      scrollable: listScrollable,
    );
    await tester.pumpAndSettle();

    expect(find.text('CEFR B1'), findsOneWidget);
    expect(find.text('Cần tư vấn mục tiêu'), findsOneWidget);
    expect(find.text('Đã có mục tiêu'), findsOneWidget);

    await tester.scrollUntilVisible(
      find.byKey(const ValueKey('filter_needs_consulting')),
      -200,
      scrollable: listScrollable,
    );
    await tester.tap(find.byKey(const ValueKey('filter_needs_consulting')));
    await tester.pumpAndSettle();

    await tester.scrollUntilVisible(
      find.byKey(const ValueKey('student_card_s-1')),
      200,
      scrollable: listScrollable,
    );
    expect(find.byKey(const ValueKey('student_card_s-1')), findsOneWidget);
    expect(find.byKey(const ValueKey('student_card_s-2')), findsNothing);
  });

  testWidgets(
      'Rule teacherAssigned == false: ẩn chọn chủ đề, không gọi lộ trình và gửi mảng rỗng',
      (tester) async {
    final repo = _FakeTeacherLearningRepository(
      pendingReports: [
        ReportListItem(
          sessionId: 'ses-unassigned',
          teacherId: 't-1',
          studentId: 's-old',
          studentName: 'Lê Hoàng Nam',
          status: 'PENDING',
          sessionEndsAt: DateTime.utc(2026, 12, 20, 9),
          dueAt: DateTime.utc(2026, 12, 21, 9),
          overdue: false,
        ),
      ],
      reportsBySession: {
        'ses-unassigned': SessionReportDto(
          id: 'rep-unassigned',
          sessionId: 'ses-unassigned',
          teacherId: 't-1',
          studentId: 's-old',
          status: 'PENDING',
          sessionEndsAt: DateTime.utc(2026, 12, 20, 9),
          dueAt: DateTime.utc(2026, 12, 21, 9),
          overdue: false,
          taughtTopicIds: const [],
          teacherAssigned: false,
        ),
      },
      pathsByStudent: const {
        's-old': LearningPathDto(
          id: 'p-1',
          studentId: 's-old',
          title: 'Lộ trình IELTS',
          status: 'ACTIVE',
          completionPercent: 20,
          milestones: [
            MilestoneItem(
              id: 'm-1',
              position: 1,
              title: 'Chặng 1',
              status: 'IN_PROGRESS',
              topics: [
                TopicItem(
                  id: 'top-1',
                  position: 1,
                  title: 'Speaking Part 1',
                  status: 'PLANNED',
                ),
              ],
            ),
          ],
        ),
      },
    );

    await tester.pumpWidget(buildSubject(repo));
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey('open_report_ses-unassigned')));
    await tester.pumpAndSettle();

    expect(repo.fetchPathCalls, 0);
    expect(find.byKey(const ValueKey('unassigned_topic_notice')), findsOneWidget);
    expect(find.text('Speaking Part 1'), findsNothing);
    expect(find.byKey(const ValueKey('taught_topic_top-1')), findsNothing);
    expect(find.byKey(const ValueKey('completed_topic_top-1')), findsNothing);

    await tester.tap(find.byKey(const ValueKey('score_speaking_4')));
    await tester.pump();
    await tester.enterText(
      find.byKey(const ValueKey('report_comment_field')),
      'Học viên hoàn thành tốt buổi cuối với giáo viên cũ.',
    );

    final submitBtn = find.byKey(const ValueKey('submit_session_report_button'));
    await tester.ensureVisible(submitBtn);
    await tester.tap(submitBtn);
    await tester.pumpAndSettle();

    expect(repo.submitReportCalls, 1);
    expect(repo.lastSubmittedReport?.taughtTopicIds, isEmpty);
    expect(repo.lastSubmittedReport?.completedTopicIds, isEmpty);
    expect(repo.lastSubmittedReport?.scores.speaking, 4);
    expect(find.text('Đã nộp phiếu đánh giá!'), findsOneWidget);
  });

  testWidgets(
      'Rule teacherAssigned == true: chọn chủ đề, thêm & xóa bài tập không crash dispose và gửi đúng payload',
      (tester) async {
    final repo = _FakeTeacherLearningRepository(
      pendingReports: [
        ReportListItem(
          sessionId: 'ses-assigned',
          teacherId: 't-1',
          studentId: 's-1',
          studentName: 'Nguyễn Minh Anh',
          status: 'PENDING',
          sessionEndsAt: DateTime.utc(2026, 12, 22, 9),
          dueAt: DateTime.utc(2026, 12, 23, 9),
          overdue: false,
        ),
      ],
      reportsBySession: {
        'ses-assigned': SessionReportDto(
          id: 'rep-assigned',
          sessionId: 'ses-assigned',
          teacherId: 't-1',
          studentId: 's-1',
          status: 'PENDING',
          sessionEndsAt: DateTime.utc(2026, 12, 22, 9),
          dueAt: DateTime.utc(2026, 12, 23, 9),
          overdue: false,
          taughtTopicIds: const [],
          teacherAssigned: true,
        ),
      },
      pathsByStudent: const {
        's-1': LearningPathDto(
          id: 'p-1',
          studentId: 's-1',
          title: 'Lộ trình B1',
          status: 'ACTIVE',
          completionPercent: 30,
          milestones: [
            MilestoneItem(
              id: 'm-1',
              position: 1,
              title: 'Chặng 1',
              status: 'IN_PROGRESS',
              topics: [
                TopicItem(
                  id: 'top-1',
                  position: 1,
                  title: 'Listening Basics',
                  status: 'PLANNED',
                ),
                TopicItem(
                  id: 'top-2',
                  position: 2,
                  title: 'Pronunciation Drills',
                  status: 'PLANNED',
                ),
              ],
            ),
          ],
        ),
      },
    );

    await tester.pumpWidget(buildSubject(repo));
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey('open_report_ses-assigned')));
    await tester.pumpAndSettle();

    expect(repo.fetchPathCalls, 1);
    expect(find.byKey(const ValueKey('unassigned_topic_notice')), findsNothing);

    await tester.tap(find.byKey(const ValueKey('taught_topic_top-1')));
    await tester.tap(find.byKey(const ValueKey('completed_topic_top-2')));
    await tester.tap(find.byKey(const ValueKey('score_listening_5')));
    await tester.enterText(
      find.byKey(const ValueKey('report_comment_field')),
      'Nghe hiểu và phát âm rõ ràng.',
    );

    // Thêm 2 bài tập, nhập tiêu đề rồi xóa bài 0 (không được crash dispose)
    final addBtn = find.byKey(const ValueKey('add_report_assignment_button'));
    await tester.ensureVisible(addBtn);
    await tester.tap(addBtn);
    await tester.pumpAndSettle();
    await tester.tap(addBtn);
    await tester.pumpAndSettle();

    await tester.enterText(
      find.byKey(const ValueKey('report_assignment_title_0')),
      'Bài cần xóa',
    );
    await tester.enterText(
      find.byKey(const ValueKey('report_assignment_title_1')),
      'Bài giữ lại',
    );

    final deleteFirst = find.byKey(const ValueKey('delete_report_assignment_0'));
    await tester.ensureVisible(deleteFirst);
    await tester.tap(deleteFirst);
    await tester.pumpAndSettle();

    expect(find.text('Bài cần xóa'), findsNothing);
    expect(find.text('Bài giữ lại'), findsOneWidget);

    final submitBtn = find.byKey(const ValueKey('submit_session_report_button'));
    await tester.ensureVisible(submitBtn);
    await tester.tap(submitBtn);
    await tester.pumpAndSettle();

    expect(repo.submitReportCalls, 1);
    expect(
      repo.lastSubmittedReport?.taughtTopicIds,
      containsAll(['top-1', 'top-2']),
    );
    expect(repo.lastSubmittedReport?.completedTopicIds, ['top-2']);
    expect(repo.lastSubmittedReport?.assignments.single.title, 'Bài giữ lại');
  });

  testWidgets(
      'Chấm bài tập: chặn điểm sai bước 0.5 / -0 / ngoài 0..10 và chấm thành công với bước 0.5',
      (tester) async {
    final repo = _FakeTeacherLearningRepository(
      students: const [
        StudentSummaryDto(
          id: 's-1',
          fullName: 'Nguyễn Minh Anh',
          email: 'student1@demo.local',
          status: 'ACTIVE',
          teacherIds: ['t-1'],
          needsConsulting: false,
        ),
      ],
      assignments: [
        AssignmentDto(
          id: 'a-1',
          sessionId: 'ses-1',
          studentId: 's-1',
          teacherId: 't-1',
          title: 'Writing Task 2',
          status: 'SUBMITTED',
          submission: AssignmentSubmission(
            textAnswer: 'Technology plays an important role...',
            submittedAt: DateTime.utc(2026, 12, 22, 8),
            late: false,
          ),
        ),
      ],
    );

    await tester.pumpWidget(buildSubject(repo));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Chấm bài'));
    await tester.pumpAndSettle();

    expect(find.text('Writing Task 2'), findsOneWidget);
    await tester.tap(find.byKey(const ValueKey('grade_assignment_a-1')));
    await tester.pumpAndSettle();

    final scoreField = find.byKey(const ValueKey('grade_score_field'));
    final saveButton = find.byKey(const ValueKey('submit_grade_button'));

    await tester.tap(saveButton);
    await tester.pumpAndSettle();
    expect(find.text('Vui lòng nhập điểm từ 0 đến 10 (bước 0.5)'), findsOneWidget);
    expect(repo.gradeCalls, 0);

    await tester.enterText(scoreField, '-0');
    await tester.tap(saveButton);
    await tester.pumpAndSettle();
    expect(find.text('Điểm phải trong khoảng 0.0 - 10.0'), findsOneWidget);
    expect(repo.gradeCalls, 0);

    await tester.enterText(scoreField, '8.3');
    await tester.tap(saveButton);
    await tester.pumpAndSettle();
    expect(find.text('Điểm phải là bội của 0.5 (ví dụ: 8.0, 8.5)'), findsOneWidget);
    expect(repo.gradeCalls, 0);

    await tester.enterText(scoreField, '10.5');
    await tester.tap(saveButton);
    await tester.pumpAndSettle();
    expect(find.text('Điểm phải trong khoảng 0.0 - 10.0'), findsOneWidget);
    expect(repo.gradeCalls, 0);

    await tester.enterText(scoreField, '8,5');
    await tester.enterText(
      find.byKey(const ValueKey('grade_feedback_field')),
      'Bố cục mạch lạc, từ vựng tốt.',
    );
    await tester.tap(saveButton);
    await tester.pumpAndSettle();

    expect(repo.gradeCalls, 1);
    expect(repo.lastGradedScore, 8.5);
    expect(repo.lastGradedFeedback, 'Bố cục mạch lạc, từ vựng tốt.');
    expect(find.text('Đã chấm bài thành công.'), findsOneWidget);
    expect(find.text('Điểm: 8.5/10'), findsOneWidget);
  });

  testWidgets(
      '409 INVALID_STATE_TRANSITION khi chấm bài và khi nộp phiếu tự làm mới danh sách',
      (tester) async {
    final repo = _FakeTeacherLearningRepository(
      pendingReports: [
        ReportListItem(
          sessionId: 'ses-409',
          teacherId: 't-1',
          studentId: 's-1',
          studentName: 'Nguyễn Minh Anh',
          status: 'PENDING',
          sessionEndsAt: DateTime.utc(2026, 12, 22, 9),
          dueAt: DateTime.utc(2026, 12, 23, 9),
          overdue: false,
        ),
      ],
      reportsBySession: {
        'ses-409': SessionReportDto(
          id: 'rep-409',
          sessionId: 'ses-409',
          teacherId: 't-1',
          studentId: 's-1',
          status: 'PENDING',
          sessionEndsAt: DateTime.utc(2026, 12, 22, 9),
          dueAt: DateTime.utc(2026, 12, 23, 9),
          overdue: false,
          taughtTopicIds: const [],
          teacherAssigned: false,
        ),
      },
      submitReportError: const ApiError(
        status: 409,
        code: 'INVALID_STATE_TRANSITION',
        message: 'Phiếu đã nộp trước đó',
      ),
      assignments: [
        AssignmentDto(
          id: 'a-2',
          sessionId: 'ses-1',
          studentId: 's-1',
          teacherId: 't-1',
          title: 'Speaking Reflection',
          status: 'SUBMITTED',
          submission: AssignmentSubmission(
            textAnswer: 'My reflection',
            submittedAt: DateTime.utc(2026, 12, 22, 8),
            late: false,
          ),
        ),
      ],
      gradeError: const ApiError(
        status: 409,
        code: 'INVALID_STATE_TRANSITION',
        message: 'Bài tập đã được chấm trước đó',
      ),
    );

    await tester.pumpWidget(buildSubject(repo));
    await tester.pumpAndSettle();

    // 409 khi nộp phiếu
    final pendingBefore = repo.fetchPendingCalls;
    await tester.tap(find.byKey(const ValueKey('open_report_ses-409')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('score_speaking_4')));
    await tester.enterText(
      find.byKey(const ValueKey('report_comment_field')),
      'Nhận xét test 409',
    );
    final submitBtn = find.byKey(const ValueKey('submit_session_report_button'));
    await tester.ensureVisible(submitBtn);
    await tester.tap(submitBtn);
    await tester.pumpAndSettle();

    expect(find.text('Phiếu đã nộp trước đó'), findsOneWidget);
    expect(repo.fetchPendingCalls, greaterThan(pendingBefore));

    // Đóng sheet báo cáo rồi kiểm tra 409 khi chấm bài
    Navigator.of(tester.element(submitBtn)).pop();
    await tester.pumpAndSettle();

    await tester.tap(find.text('Chấm bài'));
    await tester.pumpAndSettle();
    final assignmentsBefore = repo.fetchAssignmentsCalls;

    await tester.tap(find.byKey(const ValueKey('grade_assignment_a-2')));
    await tester.pumpAndSettle();
    await tester.enterText(
      find.byKey(const ValueKey('grade_score_field')),
      '9.0',
    );
    await tester.tap(find.byKey(const ValueKey('submit_grade_button')));
    await tester.pumpAndSettle();

    expect(find.text('Bài tập đã được chấm trước đó'), findsOneWidget);
    expect(repo.fetchAssignmentsCalls, greaterThan(assignmentsBefore));
  });

  testWidgets(
      'Đăng xuất (A -> null) không gọi API thêm và đổi tài khoản (A -> B, A -> null -> A) khóa vĩnh viễn 3 sheet',
      (tester) async {
    final auth = _ControllableAuthNotifier(_teacherA);
    final repo = _FakeTeacherLearningRepository(
      pendingReports: [
        ReportListItem(
          sessionId: 'ses-pii',
          teacherId: 't-1',
          studentId: 's-1',
          studentName: 'Học viên PII',
          status: 'PENDING',
          sessionEndsAt: DateTime.utc(2026, 12, 22, 9),
          dueAt: DateTime.utc(2026, 12, 23, 9),
          overdue: false,
        ),
      ],
      reportsBySession: {
        'ses-pii': SessionReportDto(
          id: 'rep-pii',
          sessionId: 'ses-pii',
          teacherId: 't-1',
          studentId: 's-1',
          status: 'PENDING',
          sessionEndsAt: DateTime.utc(2026, 12, 22, 9),
          dueAt: DateTime.utc(2026, 12, 23, 9),
          overdue: false,
          taughtTopicIds: const [],
          teacherAssigned: false,
        ),
      },
      students: const [
        StudentSummaryDto(
          id: 's-1',
          fullName: 'Học viên PII',
          email: 'pii@demo.local',
          status: 'ACTIVE',
          selfReportedLevel: 'B2',
          teacherIds: ['t-1'],
          needsConsulting: false,
        ),
      ],
      assignments: [
        AssignmentDto(
          id: 'a-pii',
          sessionId: 'ses-pii',
          studentId: 's-1',
          teacherId: 't-1',
          title: 'Bài tập bí mật',
          status: 'SUBMITTED',
          submission: AssignmentSubmission(
            textAnswer: 'Nội dung bài nộp nhạy cảm',
            submittedAt: DateTime.utc(2026, 12, 22, 8),
            late: false,
          ),
        ),
      ],
    );

    await tester.pumpWidget(buildSubject(repo, authNotifier: auth));
    await tester.pumpAndSettle();

    // 1. SessionReportSheet: A -> null (0 API gọi thêm) rồi A -> null -> A (vẫn bị khóa vĩnh viễn)
    await tester.tap(find.byKey(const ValueKey('open_report_ses-pii')));
    await tester.pumpAndSettle();
    final reportCallsBeforeLogout = repo.fetchReportCalls;
    final pendingBeforeLogout = repo.fetchPendingCalls;
    final studentsBeforeLogout = repo.fetchStudentsCalls;

    auth.setUser(null);
    await tester.pumpAndSettle();

    expect(
      find.byKey(const ValueKey('session_report_auth_changed')),
      findsOneWidget,
    );
    expect(repo.fetchReportCalls, reportCallsBeforeLogout);
    expect(repo.fetchPendingCalls, pendingBeforeLogout);
    expect(repo.fetchStudentsCalls, studentsBeforeLogout);

    // Đăng nhập lại Teacher A -> sheet vẫn khóa vĩnh viễn
    auth.setUser(_teacherA);
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('session_report_auth_changed')),
      findsOneWidget,
    );
    await tester.tap(find.byTooltip('Đóng'));
    await tester.pumpAndSettle();

    // 2. _StudentOverviewSheet: A -> B ẩn PII học viên
    await tester.tap(find.byKey(const ValueKey('student_card_s-1')));
    await tester.pumpAndSettle();
    expect(find.text('pii@demo.local'), findsWidgets);

    auth.setUser(_teacherB);
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('student_overview_auth_changed')),
      findsOneWidget,
    );
    await tester.tap(find.byTooltip('Đóng'));
    await tester.pumpAndSettle();

    // 3. GradeAssignmentSheet: B -> A ẩn bài nộp và khóa vĩnh viễn
    await tester.tap(find.text('Chấm bài'));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('grade_assignment_a-pii')));
    await tester.pumpAndSettle();
    expect(find.text('Nội dung bài nộp nhạy cảm'), findsWidgets);

    auth.setUser(_teacherA);
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('grade_assignment_auth_changed')),
      findsOneWidget,
    );
  });

  testWidgets(
      'Single-flight bấm đúp Thử lại / Nộp phiếu / Lưu điểm và unmount giữa chừng an toàn',
      (tester) async {
    final retryGate = Completer<void>();
    final submitGate = Completer<void>();
    final gradeGate = Completer<void>();
    final repo = _FakeTeacherLearningRepository(
      pendingReportsError: const ApiError(
        status: 500,
        code: 'INTERNAL_ERROR',
        message: 'Lỗi tải phiếu',
      ),
      pendingReports: [
        ReportListItem(
          sessionId: 'ses-sf',
          teacherId: 't-1',
          studentId: 's-1',
          studentName: 'Nguyễn Minh Anh',
          status: 'PENDING',
          sessionEndsAt: DateTime.utc(2026, 12, 22, 9),
          dueAt: DateTime.utc(2026, 12, 23, 9),
          overdue: false,
        ),
      ],
      reportsBySession: {
        'ses-sf': SessionReportDto(
          id: 'rep-sf',
          sessionId: 'ses-sf',
          teacherId: 't-1',
          studentId: 's-1',
          status: 'PENDING',
          sessionEndsAt: DateTime.utc(2026, 12, 22, 9),
          dueAt: DateTime.utc(2026, 12, 23, 9),
          overdue: false,
          taughtTopicIds: const [],
          teacherAssigned: false,
        ),
      },
      assignments: [
        AssignmentDto(
          id: 'a-sf',
          sessionId: 'ses-sf',
          studentId: 's-1',
          teacherId: 't-1',
          title: 'Bài tập SF',
          status: 'SUBMITTED',
          submission: AssignmentSubmission(
            textAnswer: 'Answer',
            submittedAt: DateTime.utc(2026, 12, 22, 8),
            late: false,
          ),
        ),
      ],
    );

    await tester.pumpWidget(buildSubject(repo));
    await tester.pumpAndSettle();

    // Bấm đúp "Thử lại": hiện spinner ngay và chỉ gọi thêm 1 request
    expect(find.text('Lỗi tải phiếu'), findsOneWidget);
    final callsBeforeRetry = repo.fetchPendingCalls;
    repo.pendingReportsError = null;
    repo.pendingReportsGate = retryGate;

    final retryBtn = find.byKey(const ValueKey('retry_pending_reports_button'));
    await tester.tap(retryBtn);
    await tester.pump();
    expect(find.byType(CircularProgressIndicator), findsOneWidget);
    expect(repo.fetchPendingCalls, callsBeforeRetry + 1);

    retryGate.complete();
    await tester.pumpAndSettle();
    repo.pendingReportsGate = null;

    // Bấm đúp "Nộp phiếu" khi đang in-flight -> chỉ gọi 1 lần
    repo.submitReportGate = submitGate;
    await tester.tap(find.byKey(const ValueKey('open_report_ses-sf')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('score_speaking_5')));
    await tester.enterText(
      find.byKey(const ValueKey('report_comment_field')),
      'Tốt',
    );
    final submitBtn = find.byKey(const ValueKey('submit_session_report_button'));
    await tester.ensureVisible(submitBtn);
    await tester.tap(submitBtn);
    await tester.pump();
    await tester.tap(submitBtn, warnIfMissed: false);
    await tester.pump();
    expect(repo.submitReportCalls, 1);

    submitGate.complete();
    await tester.pumpAndSettle();
    repo.submitReportGate = null;

    // Bấm đúp "Lưu điểm" + unmount giữa chừng không ném lỗi
    repo.gradeGate = gradeGate;
    await tester.tap(find.text('Chấm bài'));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('grade_assignment_a-sf')));
    await tester.pumpAndSettle();
    await tester.enterText(
      find.byKey(const ValueKey('grade_score_field')),
      '8.5',
    );
    final saveBtn = find.byKey(const ValueKey('submit_grade_button'));
    await tester.tap(saveBtn);
    await tester.pump();
    await tester.tap(saveBtn, warnIfMissed: false);
    await tester.pump();
    expect(repo.gradeCalls, 1);

    // Unmount widget tree giữa chừng rồi hoàn tất request
    await tester.pumpWidget(const SizedBox.shrink());
    gradeGate.complete();
    await tester.pumpAndSettle();
  });

  testWidgets(
      'Hiển thị phiếu read-only (CLOSED) và _StudentOverviewSheet có lộ trình',
      (tester) async {
    final repo = _FakeTeacherLearningRepository(
      pendingReports: [
        ReportListItem(
          sessionId: 'ses-closed',
          teacherId: 't-1',
          studentId: 's-1',
          studentName: 'Nguyễn Minh Anh',
          status: 'PENDING',
          sessionEndsAt: DateTime.utc(2026, 12, 20, 9),
          dueAt: DateTime.utc(2026, 12, 21, 9),
          overdue: false,
        ),
      ],
      reportsBySession: {
        'ses-closed': SessionReportDto(
          id: 'rep-closed',
          sessionId: 'ses-closed',
          teacherId: 't-1',
          studentId: 's-1',
          status: 'CLOSED',
          sessionEndsAt: DateTime.utc(2026, 12, 20, 9),
          dueAt: DateTime.utc(2026, 12, 21, 9),
          overdue: false,
          taughtTopicIds: const [],
          teacherAssigned: false,
          closeReason: 'Giáo vụ đã đóng phiếu',
        ),
      },
      students: const [
        StudentSummaryDto(
          id: 's-1',
          fullName: 'Nguyễn Minh Anh',
          email: 'student1@demo.local',
          status: 'ACTIVE',
          selfReportedLevel: 'B1',
          teacherIds: ['t-1'],
          needsConsulting: false,
        ),
      ],
      pathsByStudent: const {
        's-1': LearningPathDto(
          id: 'p-1',
          studentId: 's-1',
          title: 'Lộ trình IELTS 6.5',
          status: 'ACTIVE',
          completionPercent: 60,
          milestones: [],
        ),
      },
    );

    await tester.pumpWidget(buildSubject(repo));
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey('open_report_ses-closed')));
    await tester.pumpAndSettle();
    expect(find.text('Đã đóng'), findsOneWidget);
    expect(find.text('Lý do đóng: Giáo vụ đã đóng phiếu'), findsOneWidget);
    Navigator.of(tester.element(find.text('Đã đóng'))).pop();
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey('student_card_s-1')));
    await tester.pumpAndSettle();
    expect(find.textContaining('Lộ trình IELTS 6.5 · Hoàn thành 60%'), findsOneWidget);
  });

  testWidgets(
      'Không tràn layout (RenderFlex overflow) ở 360px @ 2.0x trên cả 2 tab và 3 bottom sheet',
      (tester) async {
    tester.view.physicalSize = const Size(360, 800);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    final repo = _FakeTeacherLearningRepository(
      pendingReports: [
        ReportListItem(
          sessionId: 'ses-360',
          teacherId: 't-1',
          studentId: 's-360',
          studentName: 'Nguyễn Thị Phương Thảo Anh',
          status: 'PENDING',
          sessionEndsAt: DateTime.utc(2026, 12, 20, 9),
          dueAt: DateTime.utc(2026, 12, 21, 9),
          overdue: true,
        ),
      ],
      reportsBySession: {
        'ses-360': SessionReportDto(
          id: 'rep-360',
          sessionId: 'ses-360',
          teacherId: 't-1',
          studentId: 's-360',
          status: 'PENDING',
          sessionEndsAt: DateTime.utc(2026, 12, 20, 9),
          dueAt: DateTime.utc(2026, 12, 21, 9),
          overdue: true,
          taughtTopicIds: const [],
          teacherAssigned: false,
        ),
      },
      students: const [
        StudentSummaryDto(
          id: 's-360',
          fullName: 'Nguyễn Thị Phương Thảo Anh',
          email: 'student.verylong@demo.local',
          status: 'AWAITING_GUARDIAN_CONSENT',
          selfReportedLevel: 'B1',
          teacherIds: ['t-1'],
          needsConsulting: true,
        ),
      ],
      assignments: [
        AssignmentDto(
          id: 'a-360',
          sessionId: 'ses-360',
          studentId: 's-360',
          teacherId: 't-1',
          title: 'IELTS Writing Task 2 — Environmental Protection Essay',
          dueAt: DateTime.utc(2026, 12, 25, 10),
          status: 'SUBMITTED',
          submission: AssignmentSubmission(
            textAnswer: 'Sample answer text for 360px layout check',
            submittedAt: DateTime.utc(2026, 12, 26, 8),
            late: true,
          ),
        ),
      ],
    );

    await tester.pumpWidget(buildSubject(repo, textScaleFactor: 2.0));
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);

    // 1. SessionReportSheet ở 360px @ 2.0x
    final openReport = find.byKey(const ValueKey('open_report_ses-360'));
    await tester.scrollUntilVisible(
      openReport,
      150,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.pumpAndSettle();
    await tester.tap(openReport);
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
    Navigator.of(
      tester.element(find.byKey(const ValueKey('submit_session_report_button'))),
    ).pop();
    await tester.pumpAndSettle();

    // 2. _StudentOverviewSheet ở 360px @ 2.0x
    final studentCard = find.byKey(const ValueKey('student_card_s-360'));
    await tester.scrollUntilVisible(
      studentCard,
      150,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.pumpAndSettle();
    await tester.tap(studentCard);
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
    Navigator.of(tester.element(find.text('Lộ trình hiện tại'))).pop();
    await tester.pumpAndSettle();

    // 3. Tab Chấm bài & GradeAssignmentSheet ở 360px @ 2.0x
    await tester.tap(find.text('Chấm bài'));
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);

    final gradeBtn = find.byKey(const ValueKey('grade_assignment_a-360'));
    await tester.scrollUntilVisible(
      gradeBtn,
      150,
      scrollable: find.byType(Scrollable).last,
    );
    await tester.pumpAndSettle();
    await tester.tap(gradeBtn);
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
  });

  testWidgets(
      'Chốt kết quả COMPLETED tự động invalidate pendingSessionReportsProvider trên tab Học viên',
      (tester) async {
    final repo = _FakeTeacherLearningRepository(pendingReports: const []);
    final schedulingRepo = _StubSchedulingRepo(
      onCompleted: () {
        repo.pendingReports = [
          ReportListItem(
            sessionId: 'ses-new',
            teacherId: 't-1',
            studentId: 's-1',
            studentName: 'Học viên vừa chốt buổi',
            status: 'PENDING',
            sessionEndsAt: DateTime.utc(2026, 12, 29, 10),
            dueAt: DateTime.utc(2026, 12, 30, 10),
            overdue: false,
          ),
        ];
      },
    );

    final container = ProviderContainer(
      overrides: [
        authProvider.overrideWith(() => _ControllableAuthNotifier(_teacherA)),
        learningRepositoryProvider.overrideWithValue(repo),
        schedulingRepositoryProvider.overrideWithValue(schedulingRepo),
      ],
    );
    addTearDown(container.dispose);
    final scheduleSub = container.listen(teacherScheduleProvider, (_, _) {});
    addTearDown(scheduleSub.close);

    await tester.pumpWidget(
      UncontrolledProviderScope(
        container: container,
        child: const MaterialApp(home: TeacherStudentsTab()),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Bạn đã nộp đủ phiếu đánh giá.'), findsOneWidget);
    final callsBefore = repo.fetchPendingCalls;

    // Chốt TEACHER_ABSENT không sinh phiếu -> không invalidate lại
    await container.read(teacherScheduleProvider.notifier).recordOutcome(
          sessionId: 'ses-absent',
          outcome: SessionStatus.teacherAbsent,
        );
    await tester.pumpAndSettle();
    expect(repo.fetchPendingCalls, callsBefore);

    // Chốt COMPLETED -> tự động invalidate và hiện phiếu mới không cần kéo làm mới
    await container.read(teacherScheduleProvider.notifier).recordOutcome(
          sessionId: 'ses-new',
          outcome: SessionStatus.completed,
        );
    await tester.pumpAndSettle();

    expect(repo.fetchPendingCalls, greaterThan(callsBefore));
    expect(find.text('Học viên vừa chốt buổi'), findsOneWidget);
    expect(find.byKey(const ValueKey('open_report_ses-new')), findsOneWidget);
  });

  testWidgets(
      'Giao bài tập trong SessionReportSheet chọn được hạn nộp dueAt (UTC) và xóa hạn được',
      (tester) async {
    final repo = _FakeTeacherLearningRepository(
      pendingReports: [
        ReportListItem(
          sessionId: 'ses-due',
          teacherId: 't-1',
          studentId: 's-1',
          studentName: 'Nguyễn Minh Anh',
          status: 'PENDING',
          sessionEndsAt: DateTime.utc(2026, 12, 22, 9),
          dueAt: DateTime.utc(2026, 12, 23, 9),
          overdue: false,
        ),
      ],
      reportsBySession: {
        'ses-due': SessionReportDto(
          id: 'rep-due',
          sessionId: 'ses-due',
          teacherId: 't-1',
          studentId: 's-1',
          status: 'PENDING',
          sessionEndsAt: DateTime.utc(2026, 12, 22, 9),
          dueAt: DateTime.utc(2026, 12, 23, 9),
          overdue: false,
          taughtTopicIds: const [],
          teacherAssigned: false,
        ),
      },
    );

    await tester.pumpWidget(buildSubject(repo));
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey('open_report_ses-due')));
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey('score_speaking_4')));
    await tester.enterText(
      find.byKey(const ValueKey('report_comment_field')),
      'Giao bài có hạn nộp',
    );

    final addBtn = find.byKey(const ValueKey('add_report_assignment_button'));
    await tester.ensureVisible(addBtn);
    await tester.tap(addBtn);
    await tester.pumpAndSettle();

    await tester.enterText(
      find.byKey(const ValueKey('report_assignment_title_0')),
      'Bài viết có hạn nộp',
    );

    // Chọn hạn nộp -> bấm OK trên DatePicker và TimePicker
    final pickDueBtn = find.byKey(const ValueKey('pick_report_assignment_due_0'));
    await tester.ensureVisible(pickDueBtn);
    await tester.tap(pickDueBtn);
    await tester.pumpAndSettle();
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();

    expect(find.textContaining('Hạn nộp: '), findsWidgets);
    expect(
      find.byKey(const ValueKey('clear_report_assignment_due_0')),
      findsOneWidget,
    );

    // Thử xóa hạn rồi chọn lại để xác nhận nút Xóa hạn hoạt động
    await tester.tap(
      find.byKey(const ValueKey('clear_report_assignment_due_0')),
    );
    await tester.pumpAndSettle();
    expect(find.text('Chọn hạn nộp (tùy chọn)'), findsOneWidget);

    await tester.tap(pickDueBtn);
    await tester.pumpAndSettle();
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();

    final submitBtn = find.byKey(const ValueKey('submit_session_report_button'));
    await tester.ensureVisible(submitBtn);
    await tester.tap(submitBtn);
    await tester.pumpAndSettle();

    expect(repo.submitReportCalls, 1);
    final submittedAssignment = repo.lastSubmittedReport!.assignments.single;
    expect(submittedAssignment.title, 'Bài viết có hạn nộp');
    expect(submittedAssignment.dueAt, isNotNull);
    expect(submittedAssignment.dueAt!.isUtc, isTrue);
  });
}
