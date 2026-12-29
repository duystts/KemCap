import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/core/network/api_error.dart';
import 'package:kemcap_mobile/core/storage/token_storage.dart';
import 'package:kemcap_mobile/features/auth/data/auth_repository.dart';
import 'package:kemcap_mobile/features/auth/models/user_summary.dart';
import 'package:kemcap_mobile/features/learning/data/learning_repository.dart';
import 'package:kemcap_mobile/features/learning/models/assignment_dto.dart';
import 'package:kemcap_mobile/features/learning/models/learning_path_dto.dart';
import 'package:kemcap_mobile/features/learning/models/session_report_dto.dart';
import 'package:kemcap_mobile/features/learning/models/student_summary_dto.dart';
import 'package:kemcap_mobile/features/learning/presentation/teacher_students_tab.dart';
import 'package:material_ui/material_ui.dart';

class _FakeTokenStorage extends TokenStorage {}

class _FakeAuthRepository extends AuthRepository {
  _FakeAuthRepository() : super(dio: Dio(), storage: _FakeTokenStorage());

  static const _teacher = UserSummary(
    id: 't-1',
    email: 'teacher1@demo.local',
    fullName: 'Nguyễn Thị Lan',
    role: UserRole.teacher,
    timezone: 'Asia/Ho_Chi_Minh',
  );

  @override
  Future<UserSummary?> restoreSession() async => _teacher;

  @override
  Future<UserSummary> fetchMe() async => _teacher;
}

class _FakeTeacherLearningRepository extends LearningRepository {
  _FakeTeacherLearningRepository({
    this.pendingReports = const [],
    this.students = const [],
    this.assignments = const [],
    this.reportsBySession = const {},
    this.pathsByStudent = const {},
    this.gradeError,
  }) : super(dio: Dio());

  List<ReportListItem> pendingReports;
  final List<StudentSummaryDto> students;
  List<AssignmentDto> assignments;
  final Map<String, SessionReportDto> reportsBySession;
  final Map<String, LearningPathDto?> pathsByStudent;
  Object? gradeError;

  int fetchPathCalls = 0;
  int submitReportCalls = 0;
  SubmitReportRequest? lastSubmittedReport;
  int gradeCalls = 0;
  double? lastGradedScore;
  String? lastGradedFeedback;
  int fetchAssignmentsCalls = 0;

  @override
  Future<List<ReportListItem>> fetchSessionReports({String? status}) async =>
      pendingReports;

  @override
  Future<List<StudentSummaryDto>> fetchStudents({
    String? q,
    String? teacherId,
    String? status,
    bool? needsConsulting,
  }) async =>
      students;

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

void main() {
  Widget buildSubject(_FakeTeacherLearningRepository repo) {
    return ProviderScope(
      overrides: [
        authRepositoryProvider.overrideWithValue(_FakeAuthRepository()),
        learningRepositoryProvider.overrideWithValue(repo),
      ],
      child: const MaterialApp(home: TeacherStudentsTab()),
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
    // ses-sooner có dueAt sớm hơn nên hiển thị ở trên ses-later
    final soonerY =
        tester.getTopLeft(find.byKey(const ValueKey('open_report_ses-sooner'))).dy;
    final laterY =
        tester.getTopLeft(find.byKey(const ValueKey('open_report_ses-later'))).dy;
    expect(soonerY, lessThan(laterY));

    // Lọc học viên "Chỉ hiện Cần tư vấn"
    expect(find.text('CEFR B1'), findsOneWidget);
    expect(find.text('Cần tư vấn mục tiêu'), findsOneWidget);
    expect(find.text('Đã có mục tiêu'), findsOneWidget);

    await tester.tap(find.byKey(const ValueKey('filter_needs_consulting')));
    await tester.pumpAndSettle();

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

    // Không tải lộ trình và không hiển thị bất kỳ chip chủ đề nào
    expect(repo.fetchPathCalls, 0);
    expect(find.byKey(const ValueKey('unassigned_topic_notice')), findsOneWidget);
    expect(find.text('Speaking Part 1'), findsNothing);
    expect(find.byKey(const ValueKey('taught_topic_top-1')), findsNothing);
    expect(find.byKey(const ValueKey('completed_topic_top-1')), findsNothing);

    // Chọn điểm kỹ năng Nói = 4 và nhập nhận xét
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
      'Rule teacherAssigned == true: hiển thị chủ đề lộ trình và gửi taughtTopicIds/completedTopicIds',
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
    await tester.pump();

    await tester.tap(find.byKey(const ValueKey('score_listening_5')));
    await tester.enterText(
      find.byKey(const ValueKey('report_comment_field')),
      'Nghe hiểu và phát âm rõ ràng.',
    );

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
  });

  testWidgets(
      'Chấm bài tập: chặn điểm sai bước 0.5 / ngoài 0..10 và chấm thành công với bước 0.5',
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

    // 1. Để trống -> chặn
    await tester.tap(saveButton);
    await tester.pumpAndSettle();
    expect(find.text('Vui lòng nhập điểm từ 0 đến 10 (bước 0.5)'), findsOneWidget);
    expect(repo.gradeCalls, 0);

    // 2. Điểm lệch bước 0.5 (8.3) -> chặn
    await tester.enterText(scoreField, '8.3');
    await tester.tap(saveButton);
    await tester.pumpAndSettle();
    expect(find.text('Điểm phải là bội của 0.5 (ví dụ: 8.0, 8.5)'), findsOneWidget);
    expect(repo.gradeCalls, 0);

    // 3. Điểm vượt quá 10 (10.5) -> chặn
    await tester.enterText(scoreField, '10.5');
    await tester.tap(saveButton);
    await tester.pumpAndSettle();
    expect(find.text('Điểm phải trong khoảng 0.0 - 10.0'), findsOneWidget);
    expect(repo.gradeCalls, 0);

    // 4. Điểm hợp lệ bước 0.5 (nhập kiểu Việt Nam "8,5") -> gửi POST /assignments/a-1/grade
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

  testWidgets('Chấm bài nhận 409 INVALID_STATE_TRANSITION tự làm mới danh sách',
      (tester) async {
    final repo = _FakeTeacherLearningRepository(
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

    await tester.tap(find.text('Chấm bài'));
    await tester.pumpAndSettle();
    final beforeCalls = repo.fetchAssignmentsCalls;

    await tester.tap(find.byKey(const ValueKey('grade_assignment_a-2')));
    await tester.pumpAndSettle();

    await tester.enterText(
      find.byKey(const ValueKey('grade_score_field')),
      '9.0',
    );
    await tester.tap(find.byKey(const ValueKey('submit_grade_button')));
    await tester.pumpAndSettle();

    expect(find.text('Bài tập đã được chấm trước đó'), findsOneWidget);
    expect(repo.fetchAssignmentsCalls, greaterThan(beforeCalls));
  });
}
