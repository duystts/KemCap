import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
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
import 'package:material_ui/material_ui.dart';

class _FakeTokenStorage extends TokenStorage {}

class _FakeAuthRepository extends AuthRepository {
  _FakeAuthRepository() : super(dio: Dio(), storage: _FakeTokenStorage());

  static const _student = UserSummary(
    id: 's-1',
    email: 'student1@demo.local',
    fullName: 'Nguyễn Minh Anh',
    role: UserRole.student,
    timezone: 'Asia/Ho_Chi_Minh',
  );

  @override
  Future<UserSummary?> restoreSession() async => _student;

  @override
  Future<UserSummary> fetchMe() async => _student;

  @override
  Future<StudentStatus> fetchStudentStatus() async =>
      const StudentStatus(prospect: false);
}

class _FakeLearningRepository extends LearningRepository {
  _FakeLearningRepository({
    this.activePath,
    this.archivedPaths = const [],
    this.assignments = const [],
  }) : super(dio: Dio());

  final LearningPathDto? activePath;
  final List<LearningPathDto> archivedPaths;
  final List<AssignmentDto> assignments;
  int submitCalls = 0;
  String? lastSubmittedText;

  @override
  Future<LearningPathDto?> fetchLearningPath(String studentId) async =>
      activePath;

  @override
  Future<List<LearningPathDto>> fetchArchivedPaths(String studentId) async =>
      archivedPaths;

  @override
  Future<ProgressDto> fetchProgress(String studentId) async =>
      const ProgressDto(
        skillSeries: [],
        pathCompletion: 50,
        recentReports: [],
        testResults: [],
      );

  @override
  Future<ProficiencyDto> fetchProficiency(String studentId) async =>
      const ProficiencyDto(history: [], needsConsulting: false);

  @override
  Future<SessionReportDto> fetchSessionReport(String sessionId) async =>
      throw UnimplementedError();

  @override
  Future<List<AssignmentDto>> fetchAssignments({
    String? studentId,
    String? status,
  }) async =>
      assignments;

  @override
  Future<AssignmentDto> submitAssignment(String id, String textAnswer) async {
    submitCalls++;
    lastSubmittedText = textAnswer;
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
  Widget buildSubject(_FakeLearningRepository learningRepo) {
    return ProviderScope(
      overrides: [
        authRepositoryProvider.overrideWithValue(_FakeAuthRepository()),
        learningRepositoryProvider.overrideWithValue(learningRepo),
      ],
      child: const MaterialApp(home: StudentLearningTab()),
    );
  }

  testWidgets('Hiển thị lộ trình ACTIVE và danh sách lộ trình đã lưu trữ',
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
    expect(find.text('Present Simple'), findsOneWidget);
    expect(find.text('Lộ trình đã lưu trữ (1)'), findsOneWidget);
    expect(find.text('Lộ trình cũ A2'), findsOneWidget);
  });

  testWidgets('Hiển thị trạng thái trống khi lộ trình ACTIVE trả về null (404)',
      (tester) async {
    final repo = _FakeLearningRepository(activePath: null);

    await tester.pumpWidget(buildSubject(repo));
    await tester.pumpAndSettle();

    expect(find.text('Chưa có lộ trình học đang dùng'), findsOneWidget);
  });

  testWidgets('Chặn nộp textAnswer rỗng và cho phép nộp khi hợp lệ',
      (tester) async {
    final repo = _FakeLearningRepository(
      assignments: const [
        AssignmentDto(
          id: 'a-1',
          sessionId: 'ses-1',
          studentId: 's-1',
          teacherId: 't-1',
          title: 'Essay 1',
          status: 'PENDING',
        ),
      ],
    );

    await tester.pumpWidget(buildSubject(repo));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Bài tập'));
    await tester.pumpAndSettle();

    expect(find.text('Essay 1'), findsOneWidget);
    await tester.tap(find.text('Nộp bài'));
    await tester.pumpAndSettle();

    // Bấm Gửi bài khi ô nhập rỗng -> bị validator chặn, không gọi repo.
    await tester.tap(find.text('Gửi bài'));
    await tester.pumpAndSettle();

    expect(find.text('Vui lòng nhập nội dung bài làm'), findsOneWidget);
    expect(repo.submitCalls, 0);

    // Nhập nội dung hợp lệ -> gọi submitAssignment thành công.
    await tester.enterText(find.byType(TextFormField), 'My essay answer');
    await tester.tap(find.text('Gửi bài'));
    await tester.pumpAndSettle();

    expect(repo.submitCalls, 1);
    expect(repo.lastSubmittedText, 'My essay answer');
  });
}
