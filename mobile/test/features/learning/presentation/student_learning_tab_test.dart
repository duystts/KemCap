import 'package:dio/dio.dart';
import 'package:flutter/rendering.dart' show RenderParagraph;
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/core/network/api_error.dart';
import 'package:kemcap_mobile/core/storage/token_storage.dart';
import 'package:kemcap_mobile/features/auth/data/auth_repository.dart';
import 'package:kemcap_mobile/features/auth/models/user_summary.dart';
import 'package:kemcap_mobile/features/learning/data/learning_repository.dart';
import 'package:kemcap_mobile/features/learning/models/assignment_dto.dart';
import 'package:kemcap_mobile/features/learning/models/learning_path_dto.dart';
import 'package:kemcap_mobile/features/learning/models/proficiency_dto.dart';
import 'package:kemcap_mobile/features/learning/models/progress_dto.dart';
import 'package:kemcap_mobile/features/learning/models/session_report_dto.dart';
import 'package:kemcap_mobile/features/learning/presentation/student_learning_tab.dart';
import 'package:kemcap_mobile/features/learning/providers/learning_providers.dart';
import 'package:material_ui/material_ui.dart';

class _FakeTokenStorage extends TokenStorage {}

class _FakeAuthRepository extends AuthRepository {
  _FakeAuthRepository({this.user = _defaultStudent})
      : super(dio: Dio(), storage: _FakeTokenStorage());

  static const _defaultStudent = UserSummary(
    id: 's-1',
    email: 'student1@demo.local',
    fullName: 'Nguyễn Minh Anh',
    role: UserRole.student,
    timezone: 'Asia/Ho_Chi_Minh',
  );

  final UserSummary? user;

  @override
  Future<UserSummary?> restoreSession() async => user;

  @override
  Future<UserSummary> fetchMe() async {
    if (user == null) {
      throw const ApiError(
        status: 401,
        code: 'UNAUTHENTICATED',
        message: 'Chưa đăng nhập',
      );
    }
    return user!;
  }

  @override
  Future<StudentStatus> fetchStudentStatus() async =>
      const StudentStatus(prospect: false);
}

class _FakeLearningRepository extends LearningRepository {
  _FakeLearningRepository({
    this.activePath,
    this.archivedPaths = const [],
    this.assignments = const [],
    this.progress = const ProgressDto(
      skillSeries: [],
      pathCompletion: 50,
      recentReports: [],
      testResults: [],
    ),
    this.proficiency = const ProficiencyDto(
      history: [],
      needsConsulting: false,
    ),
    this.sessionReport,
    this.progressError,
    this.proficiencyError,
    this.submitError,
  }) : super(dio: Dio());

  final LearningPathDto? activePath;
  final List<LearningPathDto> archivedPaths;
  final List<AssignmentDto> assignments;
  final ProgressDto progress;
  final ProficiencyDto proficiency;
  final SessionReportDto? sessionReport;
  Object? progressError;
  Object? proficiencyError;
  Object? submitError;

  int fetchAssignmentsCalls = 0;
  int submitCalls = 0;
  String? lastSubmittedText;

  @override
  Future<LearningPathDto?> fetchLearningPath(String studentId) async =>
      activePath;

  @override
  Future<List<LearningPathDto>> fetchArchivedPaths(String studentId) async =>
      archivedPaths;

  @override
  Future<ProgressDto> fetchProgress(String studentId) async {
    if (progressError != null) throw progressError!;
    return progress;
  }

  @override
  Future<ProficiencyDto> fetchProficiency(String studentId) async {
    if (proficiencyError != null) throw proficiencyError!;
    return proficiency;
  }

  @override
  Future<SessionReportDto> fetchSessionReport(String sessionId) async {
    if (sessionReport != null) return sessionReport!;
    throw UnimplementedError();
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
  Future<AssignmentDto> submitAssignment(String id, String textAnswer) async {
    submitCalls++;
    lastSubmittedText = textAnswer;
    if (submitError != null) throw submitError!;
    return AssignmentDto(
      id: id,
      sessionId: 'ses-1',
      studentId: 's-1',
      teacherId: 't-1',
      title: 'Essay 1',
      status: 'SUBMITTED',
      submission: AssignmentSubmission(
        textAnswer: textAnswer,
        submittedAt: DateTime.utc(2026, 12, 20, 10, 0),
        late: false,
      ),
    );
  }
}

void main() {
  Widget buildSubject(
    _FakeLearningRepository learningRepo, {
    _FakeAuthRepository? authRepo,
  }) {
    return ProviderScope(
      overrides: [
        authRepositoryProvider.overrideWithValue(
          authRepo ?? _FakeAuthRepository(),
        ),
        learningRepositoryProvider.overrideWithValue(learningRepo),
      ],
      child: const MaterialApp(home: StudentLearningTab()),
    );
  }

  testWidgets(
      'Hiển thị lộ trình ACTIVE, danh sách lưu trữ và nhãn/ngày tiếng Việt',
      (tester) async {
    final repo = _FakeLearningRepository(
      activePath: const LearningPathDto(
        id: 'p-1',
        studentId: 's-1',
        title: 'Lộ trình IELTS 6.5',
        status: 'ACTIVE',
        completionPercent: 40,
        milestones: [
          MilestoneItem(
            id: 'm-1',
            position: 1,
            title: 'Chặng 1: Nền tảng',
            targetDate: '2026-12-31',
            status: 'IN_PROGRESS',
            topics: [
              TopicItem(
                id: 't-1',
                position: 1,
                title: 'Present Simple',
                status: 'DONE',
              ),
            ],
          ),
        ],
      ),
      archivedPaths: [
        LearningPathDto(
          id: 'p-old',
          studentId: 's-1',
          title: 'Lộ trình cũ A2',
          status: 'ARCHIVED',
          completionPercent: 100,
          archivedAt: DateTime.utc(2026, 11, 1),
          milestones: const [],
        ),
      ],
    );

    await tester.pumpWidget(buildSubject(repo));
    await tester.pumpAndSettle();

    expect(find.text('Lộ trình IELTS 6.5'), findsOneWidget);
    expect(find.text('Chặng 1: Nền tảng'), findsOneWidget);
    expect(find.text('Mục tiêu: 31/12/2026'), findsOneWidget);
    expect(find.text('Đang học'), findsOneWidget);
    expect(find.text('Present Simple'), findsOneWidget);
    expect(find.text('Lộ trình đã lưu trữ (1)'), findsOneWidget);
    expect(find.text('Lộ trình cũ A2'), findsOneWidget);
    expect(find.text('Đã lưu trữ'), findsOneWidget);
  });

  testWidgets('Hiển thị trạng thái trống khi lộ trình ACTIVE trả về null (404)',
      (tester) async {
    final repo = _FakeLearningRepository(activePath: null);

    await tester.pumpWidget(buildSubject(repo));
    await tester.pumpAndSettle();

    expect(find.text('Chưa có lộ trình học đang dùng'), findsOneWidget);
  });

  testWidgets(
      'Tab Tiến độ & Năng lực hiển thị CEFR dd/MM/yyyy và mở chi tiết phiếu đánh giá',
      (tester) async {
    final repo = _FakeLearningRepository(
      proficiency: ProficiencyDto(
        current: AssessmentItem(
          id: 'as-1',
          type: 'PERIODIC',
          assessedBy: 't-1',
          assessedAt: '2026-12-15',
          listening: 'B1',
          speaking: 'B1',
          reading: 'B2',
          writing: 'B1',
          grammarVocab: 'B1',
          notes: 'Phát âm rõ ràng hơn',
          recordedAt: DateTime.utc(2026, 12, 15, 10),
        ),
        history: const [],
        needsConsulting: false,
      ),
      progress: ProgressDto(
        skillSeries: const [],
        pathCompletion: 70,
        recentReports: [
          RecentReport(
            sessionId: 'ses-1',
            sessionEndsAt: DateTime.utc(2026, 12, 18, 10),
            submittedAt: DateTime.utc(2026, 12, 18, 11),
            comment: 'Tập trung tốt trong buổi học',
          ),
        ],
        testResults: [
          ProgressTestResultDto(
            assignmentId: 'a-1',
            title: 'Mini Test 1',
            submittedAt: DateTime.utc(2026, 12, 19, 9),
            score10: 9.0,
            late: false,
          ),
        ],
      ),
      sessionReport: SessionReportDto(
        id: 'rep-1',
        sessionId: 'ses-1',
        teacherId: 't-1',
        studentId: 's-1',
        status: 'CLOSED',
        sessionEndsAt: DateTime.utc(2026, 12, 18, 10),
        dueAt: DateTime.utc(2026, 12, 19, 10),
        overdue: false,
        taughtTopicIds: const ['t-1'],
        scores: const ReportScores(
          listening: 4,
          speaking: 5,
          reading: 4,
          writing: 4,
          grammarVocab: 4,
        ),
        comment: 'Nhận xét chi tiết buổi học',
        teacherAssigned: true,
        closeReason: 'Đã xác nhận',
      ),
    );

    await tester.pumpWidget(buildSubject(repo));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Tiến độ & Năng lực'));
    await tester.pumpAndSettle();

    expect(find.text('Đánh giá ngày 15/12/2026 (Định kỳ)'), findsOneWidget);
    expect(find.text('Đọc: B2'), findsOneWidget);
    expect(find.text('70%'), findsOneWidget);
    expect(find.text('Mini Test 1'), findsOneWidget);
    // BUG-05: đây là giờ kết thúc buổi (10:00 UTC = 17:00 VN), phải ghi rõ.
    expect(find.text('Kết thúc buổi: 18/12/2026 17:00'), findsOneWidget);
    expect(find.textContaining('Buổi học 18/12/2026'), findsNothing);

    await tester.tap(find.text('Tập trung tốt trong buổi học'));
    await tester.pumpAndSettle();

    expect(find.text('Phiếu đánh giá buổi học'), findsOneWidget);
    expect(find.text('Đã đóng'), findsOneWidget);
    expect(find.text('Nói: 5/5'), findsOneWidget);
    expect(find.text('Nhận xét: Nhận xét chi tiết buổi học'), findsOneWidget);
    expect(find.text('Lý do đóng: Đã xác nhận'), findsOneWidget);
  });

  testWidgets('BUG-08: tên 3 tab không bị cắt chữ trên điện thoại 360dp',
      (tester) async {
    tester.view.physicalSize = const Size(720, 1600);
    tester.view.devicePixelRatio = 2.0;
    addTearDown(tester.view.reset);

    await tester.pumpWidget(buildSubject(_FakeLearningRepository()));
    await tester.pumpAndSettle();

    for (final label in ['Lộ trình', 'Tiến độ & Năng lực', 'Bài tập']) {
      final paragraph = tester.renderObject<RenderParagraph>(
        find.descendant(of: find.byType(TabBar), matching: find.text(label)),
      );
      expect(
        paragraph.size.width,
        greaterThanOrEqualTo(paragraph.getMaxIntrinsicWidth(double.infinity)),
        reason: 'Tab "$label" bị cắt chữ',
      );
    }
    expect(tester.takeException(), isNull);
  });

  testWidgets('Tab Tiến độ & Năng lực có nút Thử lại khi gặp lỗi',
      (tester) async {
    final repo = _FakeLearningRepository(
      proficiencyError: const ApiError(
        status: 500,
        code: 'INTERNAL_ERROR',
        message: 'Lỗi tải năng lực',
      ),
      progressError: const ApiError(
        status: 500,
        code: 'INTERNAL_ERROR',
        message: 'Lỗi tải tiến độ',
      ),
    );

    await tester.pumpWidget(buildSubject(repo));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Tiến độ & Năng lực'));
    await tester.pumpAndSettle();

    expect(find.text('Lỗi tải năng lực'), findsOneWidget);
    expect(find.text('Lỗi tải tiến độ'), findsOneWidget);
    expect(find.text('Thử lại'), findsNWidgets(2));

    repo.proficiencyError = null;
    repo.progressError = null;

    await tester.tap(find.text('Thử lại').first);
    await tester.tap(find.text('Thử lại').last);
    await tester.pumpAndSettle();

    expect(find.text('Chưa có đánh giá năng lực.'), findsOneWidget);
    expect(find.text('50%'), findsOneWidget);
  });

  testWidgets('Chặn nộp textAnswer rỗng và cho phép nộp khi hợp lệ',
      (tester) async {
    final repo = _FakeLearningRepository(
      assignments: [
        AssignmentDto(
          id: 'a-1',
          sessionId: 'ses-1',
          studentId: 's-1',
          teacherId: 't-1',
          title: 'Essay 1',
          dueAt: DateTime.utc(2020, 1, 1),
          status: 'PENDING',
        ),
      ],
    );

    await tester.pumpWidget(buildSubject(repo));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Bài tập'));
    await tester.pumpAndSettle();

    expect(find.text('Essay 1'), findsOneWidget);
    expect(find.text('Quá hạn'), findsOneWidget);
    await tester.tap(find.text('Nộp bài'));
    await tester.pumpAndSettle();

    // Bấm Gửi bài khi ô nhập rỗng -> bị validator chặn, không gọi repo.
    await tester.tap(find.text('Gửi bài'));
    await tester.pumpAndSettle();

    expect(find.text('Vui lòng nhập nội dung bài làm'), findsOneWidget);
    expect(repo.submitCalls, 0);

    // Nhập nội dung hợp lệ -> gọi submitAssignment thành công và hiện SnackBar.
    await tester.enterText(find.byType(TextFormField), 'My essay answer');
    await tester.tap(find.text('Gửi bài'));
    await tester.pumpAndSettle();

    expect(repo.submitCalls, 1);
    expect(repo.lastSubmittedText, 'My essay answer');
    expect(find.text('Đã nộp bài thành công.'), findsOneWidget);
  });

  testWidgets(
      'Cho phép sửa & nộp lại bài SUBMITTED, hiện badge Nộp muộn và invalidate khi 409',
      (tester) async {
    final repo = _FakeLearningRepository(
      assignments: [
        AssignmentDto(
          id: 'a-2',
          sessionId: 'ses-1',
          studentId: 's-1',
          teacherId: 't-1',
          title: 'Essay 2',
          status: 'SUBMITTED',
          submission: AssignmentSubmission(
            textAnswer: 'Old answer',
            submittedAt: DateTime.utc(2026, 12, 20, 10),
            late: true,
          ),
        ),
      ],
      submitError: const ApiError(
        status: 409,
        code: 'INVALID_STATE_TRANSITION',
        message: 'Bài đã được chấm',
      ),
    );

    await tester.pumpWidget(buildSubject(repo));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Bài tập'));
    await tester.pumpAndSettle();

    expect(find.text('Nộp muộn'), findsOneWidget);
    expect(find.text('Sửa bài đã nộp'), findsOneWidget);
    final initialFetchCount = repo.fetchAssignmentsCalls;

    await tester.tap(find.text('Sửa bài đã nộp'));
    await tester.pumpAndSettle();

    // Đã nạp sẵn textAnswer cũ
    expect(find.text('Old answer'), findsOneWidget);

    await tester.enterText(find.byType(TextFormField), 'Updated answer');
    await tester.tap(find.text('Gửi bài'));
    await tester.pumpAndSettle();

    expect(repo.submitCalls, 1);
    expect(repo.lastSubmittedText, 'Updated answer');
    expect(find.text('Bài đã được chấm'), findsOneWidget);
    expect(repo.fetchAssignmentsCalls, greaterThan(initialFetchCount));
  });

  test('Providers trả dữ liệu rỗng an toàn khi userId == null (đăng xuất)',
      () async {
    final container = ProviderContainer(
      overrides: [
        authRepositoryProvider.overrideWithValue(
          _FakeAuthRepository(user: null),
        ),
        learningRepositoryProvider.overrideWithValue(_FakeLearningRepository()),
      ],
    );
    addTearDown(container.dispose);

    expect(await container.read(activeLearningPathProvider.future), isNull);
    expect(await container.read(archivedLearningPathsProvider.future), isEmpty);
    final progress = await container.read(studentProgressProvider.future);
    expect(progress.recentReports, isEmpty);
    final proficiency = await container.read(studentProficiencyProvider.future);
    expect(proficiency.current, isNull);
    expect(await container.read(studentAssignmentsProvider.future), isEmpty);
  });
}
