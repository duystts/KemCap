import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import '../../../core/network/api_error.dart';
import '../../../core/utils/date_time_utils.dart';
import '../../../core/widgets/status_badge.dart';
import '../../auth/providers/auth_provider.dart';
import '../models/assignment_dto.dart';
import '../models/assignment_validator.dart';
import '../models/session_report_dto.dart';
import '../models/student_summary_dto.dart';
import '../providers/learning_providers.dart';
import 'widgets/grade_assignment_sheet.dart';
import 'widgets/learning_formatters.dart';
import 'widgets/session_report_sheet.dart';

/// Tab Học viên của giáo viên (MOB-14):
/// - Khu vực Phiếu đánh giá chờ nộp (`GET /session-reports?status=PENDING` -> `PUT /sessions/{id}/report`)
/// - Danh sách học viên được phân công (`GET /students`)
/// - Chấm bài tập (`GET /assignments` -> `POST /assignments/{id}/grade`, validate bước 0.5).
class TeacherStudentsTab extends ConsumerStatefulWidget {
  const TeacherStudentsTab({super.key});

  @override
  ConsumerState<TeacherStudentsTab> createState() => _TeacherStudentsTabState();
}

class _TeacherStudentsTabState extends ConsumerState<TeacherStudentsTab> {
  final GlobalKey<ScaffoldState> _scaffoldKey = GlobalKey<ScaffoldState>();
  final TextEditingController _searchController = TextEditingController();
  String _searchQuery = '';
  bool _needsConsultingOnly = false;
  String _assignmentFilter = 'ALL';
  int _authEpoch = 0;
  bool _isSheetOpen = false;

  @override
  void dispose() {
    _searchController.dispose();
    super.dispose();
  }

  void _showSnackBar(
    ScaffoldMessengerState? messenger,
    ScaffoldState? scaffold,
    String message,
  ) {
    if (messenger != null &&
        messenger.mounted &&
        scaffold != null &&
        scaffold.mounted) {
      messenger.showSnackBar(SnackBar(content: Text(message)));
    }
  }

  Future<void> _openReportSheet(ReportListItem item) async {
    if (_isSheetOpen) return;
    _isSheetOpen = true;
    final messenger = ScaffoldMessenger.maybeOf(context);
    final scaffold = _scaffoldKey.currentState;
    final epoch = _authEpoch;
    try {
      final submitted = await showModalBottomSheet<bool>(
        context: context,
        isScrollControlled: true,
        useSafeArea: true,
        builder: (_) => SessionReportSheet(
          sessionId: item.sessionId,
          studentName: item.studentName,
        ),
      );
      if (submitted == true && epoch == _authEpoch) {
        if (mounted) {
          ref.invalidate(pendingSessionReportsProvider);
          ref.invalidate(teacherAssignmentsProvider);
          ref.invalidate(sessionReportProvider(item.sessionId));
          ref.invalidate(studentLearningPathByIdProvider(item.studentId));
        }
        _showSnackBar(messenger, scaffold, 'Đã nộp phiếu đánh giá!');
      }
    } finally {
      _isSheetOpen = false;
    }
  }

  Future<void> _openGradeSheet(
    AssignmentDto assignment,
    String? studentName,
  ) async {
    if (_isSheetOpen) return;
    _isSheetOpen = true;
    final messenger = ScaffoldMessenger.maybeOf(context);
    final scaffold = _scaffoldKey.currentState;
    final epoch = _authEpoch;
    try {
      final graded = await showModalBottomSheet<bool>(
        context: context,
        isScrollControlled: true,
        useSafeArea: true,
        builder: (_) => GradeAssignmentSheet(
          assignment: assignment,
          studentName: studentName,
        ),
      );
      if (graded == true && epoch == _authEpoch) {
        if (mounted) {
          ref.invalidate(teacherAssignmentsProvider);
        }
        _showSnackBar(messenger, scaffold, 'Đã chấm bài thành công.');
      }
    } finally {
      _isSheetOpen = false;
    }
  }

  Future<void> _openStudentSheet(StudentSummaryDto student) async {
    if (_isSheetOpen) return;
    _isSheetOpen = true;
    try {
      await showModalBottomSheet<void>(
        context: context,
        isScrollControlled: true,
        useSafeArea: true,
        builder: (_) => _StudentOverviewSheet(student: student),
      );
    } finally {
      _isSheetOpen = false;
    }
  }

  @override
  Widget build(BuildContext context) {
    ref.listen<String?>(authProvider.select((s) => s.user?.id), (prev, next) {
      if (prev != next) {
        _authEpoch++;
        _searchController.clear();
        if (mounted) {
          setState(() {
            _searchQuery = '';
            _needsConsultingOnly = false;
            _assignmentFilter = 'ALL';
          });
        }
      }
    });

    final tz = ref.watch(
      authProvider.select(
        (s) => s.user?.timezone ?? DateTimeUtils.defaultTimeZone,
      ),
    );
    final pendingReportsAsync = ref.watch(pendingSessionReportsProvider);
    final studentsAsync = ref.watch(teacherStudentsProvider);
    final assignmentsAsync = ref.watch(teacherAssignmentsProvider);

    final studentNames = <String, String>{
      for (final s in studentsAsync.asData?.value ?? const <StudentSummaryDto>[])
        s.id: s.fullName,
    };

    return DefaultTabController(
      length: 2,
      child: Scaffold(
        key: _scaffoldKey,
        appBar: AppBar(
          title: const Text('Học viên'),
          bottom: const TabBar(
            tabs: [
              Tab(text: 'Học viên & Phiếu'),
              Tab(text: 'Chấm bài'),
            ],
          ),
        ),
        body: TabBarView(
          children: [
            _buildOverviewTab(
              context,
              pendingReportsAsync,
              studentsAsync,
              tz,
            ),
            _buildGradingTab(
              context,
              assignmentsAsync,
              studentNames,
              tz,
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildOverviewTab(
    BuildContext context,
    AsyncValue<List<ReportListItem>> pendingReportsAsync,
    AsyncValue<List<StudentSummaryDto>> studentsAsync,
    String tz,
  ) {
    final theme = Theme.of(context);
    return RefreshIndicator(
      onRefresh: () => Future.wait([
        ref.read(pendingSessionReportsProvider.notifier).refresh(),
        ref.read(teacherStudentsProvider.notifier).refresh(),
      ]),
      child: ListView(
        physics: const AlwaysScrollableScrollPhysics(),
        padding: const EdgeInsets.all(16),
        children: [
          // 1. Khu vực Phiếu đánh giá chờ nộp
          Text('Phiếu đánh giá cần nộp', style: theme.textTheme.titleMedium),
          const SizedBox(height: 4),
          Text(
            'Mỗi buổi đã hoàn thành có một phiếu, hạn nộp 24 giờ sau khi buổi kết thúc.',
            style: theme.textTheme.bodySmall?.copyWith(
              color: theme.colorScheme.onSurfaceVariant,
            ),
          ),
          const SizedBox(height: 8),
          pendingReportsAsync.when(
            skipLoadingOnRefresh: false,
            loading: () => const Card(
              child: Padding(
                padding: EdgeInsets.all(20),
                child: Center(child: CircularProgressIndicator()),
              ),
            ),
            error: (err, _) => Card(
              child: Padding(
                padding: const EdgeInsets.all(12),
                child: Wrap(
                  alignment: WrapAlignment.spaceBetween,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  spacing: 8,
                  runSpacing: 6,
                  children: [
                    Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        const Icon(Icons.error_outline),
                        const SizedBox(width: 8),
                        Flexible(child: Text(apiErrorMessage(err))),
                      ],
                    ),
                    TextButton(
                      key: const ValueKey('retry_pending_reports_button'),
                      onPressed: pendingReportsAsync.isLoading
                          ? null
                          : () => ref
                              .read(pendingSessionReportsProvider.notifier)
                              .retry(),
                      child: const Text('Thử lại'),
                    ),
                  ],
                ),
              ),
            ),
            data: (reports) {
              if (reports.isEmpty) {
                return const Card(
                  child: Padding(
                    padding: EdgeInsets.all(16),
                    child: Text('Bạn đã nộp đủ phiếu đánh giá.'),
                  ),
                );
              }
              return Column(
                children: [
                  for (final r in reports) ...[
                    Card(
                      child: InkWell(
                        borderRadius: BorderRadius.circular(12),
                        onTap: () => _openReportSheet(r),
                        child: Padding(
                          padding: const EdgeInsets.all(14),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            children: [
                              Wrap(
                                spacing: 8,
                                runSpacing: 4,
                                crossAxisAlignment: WrapCrossAlignment.center,
                                children: [
                                  Text(
                                    r.studentName.isEmpty
                                        ? 'Không rõ tên'
                                        : r.studentName,
                                    style: theme.textTheme.titleSmall,
                                  ),
                                  if (r.overdue)
                                    const LearningPillBadge(
                                      label: 'Quá hạn',
                                      tone: StatusTone.danger,
                                    ),
                                ],
                              ),
                              const SizedBox(height: 6),
                              Text(
                                'Kết thúc: ${DateTimeUtils.formatDateTime(r.sessionEndsAt, timeZone: tz)}\n'
                                'Hạn nộp: ${DateTimeUtils.formatDateTime(r.dueAt, timeZone: tz)}',
                                style: theme.textTheme.bodySmall?.copyWith(
                                  color: theme.colorScheme.onSurfaceVariant,
                                ),
                              ),
                              const SizedBox(height: 10),
                              Align(
                                alignment: Alignment.centerRight,
                                child: FilledButton.tonal(
                                  key: ValueKey('open_report_${r.sessionId}'),
                                  onPressed: () => _openReportSheet(r),
                                  child: const Text('Điền phiếu'),
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(height: 8),
                  ],
                ],
              );
            },
          ),

          const SizedBox(height: 20),

          // 2. Danh sách học viên
          Text('Học viên của tôi', style: theme.textTheme.titleMedium),
          const SizedBox(height: 8),
          TextField(
            key: const ValueKey('teacher_student_search'),
            controller: _searchController,
            onChanged: (value) => setState(() => _searchQuery = value),
            decoration: const InputDecoration(
              hintText: 'Tìm theo tên hoặc email học viên…',
              prefixIcon: Icon(Icons.search),
              border: OutlineInputBorder(),
              isDense: true,
            ),
          ),
          const SizedBox(height: 8),
          Align(
            alignment: Alignment.centerLeft,
            child: FilterChip(
              key: const ValueKey('filter_needs_consulting'),
              label: const Text('Chỉ hiện Cần tư vấn'),
              selected: _needsConsultingOnly,
              onSelected: (v) => setState(() => _needsConsultingOnly = v),
            ),
          ),
          const SizedBox(height: 8),
          studentsAsync.when(
            skipLoadingOnRefresh: false,
            loading: () => const Card(
              child: Padding(
                padding: EdgeInsets.all(20),
                child: Center(child: CircularProgressIndicator()),
              ),
            ),
            error: (err, _) => Card(
              child: Padding(
                padding: const EdgeInsets.all(12),
                child: Wrap(
                  alignment: WrapAlignment.spaceBetween,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  spacing: 8,
                  runSpacing: 6,
                  children: [
                    Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        const Icon(Icons.error_outline),
                        const SizedBox(width: 8),
                        Flexible(child: Text(apiErrorMessage(err))),
                      ],
                    ),
                    TextButton(
                      key: const ValueKey('retry_students_button'),
                      onPressed: studentsAsync.isLoading
                          ? null
                          : () => ref
                              .read(teacherStudentsProvider.notifier)
                              .retry(),
                      child: const Text('Thử lại'),
                    ),
                  ],
                ),
              ),
            ),
            data: (students) {
              final q = _searchQuery.trim().toLowerCase();
              final filtered = students.where((s) {
                if (_needsConsultingOnly && !s.needsConsulting) return false;
                if (q.isEmpty) return true;
                return s.fullName.toLowerCase().contains(q) ||
                    s.email.toLowerCase().contains(q);
              }).toList();

              if (filtered.isEmpty) {
                return Card(
                  child: Padding(
                    padding: const EdgeInsets.all(16),
                    child: Text(
                      students.isEmpty
                          ? 'Chưa có học viên nào được phân công.'
                          : 'Không tìm thấy học viên nào phù hợp điều kiện lọc.',
                    ),
                  ),
                );
              }

              return Column(
                children: [
                  for (final s in filtered) ...[
                    Card(
                      child: InkWell(
                        key: ValueKey('student_card_${s.id}'),
                        borderRadius: BorderRadius.circular(12),
                        onTap: () => _openStudentSheet(s),
                        child: Padding(
                          padding: const EdgeInsets.all(14),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            children: [
                              Wrap(
                                alignment: WrapAlignment.spaceBetween,
                                crossAxisAlignment: WrapCrossAlignment.center,
                                spacing: 8,
                                runSpacing: 6,
                                children: [
                                  Text(
                                    s.fullName,
                                    style: theme.textTheme.titleSmall,
                                  ),
                                  StatusBadge(status: s.status),
                                ],
                              ),
                              const SizedBox(height: 2),
                              Text(
                                s.email,
                                style: theme.textTheme.bodySmall?.copyWith(
                                  color: theme.colorScheme.onSurfaceVariant,
                                ),
                              ),
                              const SizedBox(height: 8),
                              Wrap(
                                spacing: 6,
                                runSpacing: 4,
                                children: [
                                  LearningPillBadge(
                                    label: s.selfReportedLevel != null
                                        ? 'CEFR ${s.selfReportedLevel}'
                                        : 'Chưa khai báo',
                                    tone: s.selfReportedLevel != null
                                        ? StatusTone.info
                                        : StatusTone.neutral,
                                  ),
                                  LearningPillBadge(
                                    label: s.needsConsulting
                                        ? 'Cần tư vấn mục tiêu'
                                        : 'Đã có mục tiêu',
                                    tone: s.needsConsulting
                                        ? StatusTone.warning
                                        : StatusTone.success,
                                  ),
                                ],
                              ),
                            ],
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(height: 8),
                  ],
                ],
              );
            },
          ),
        ],
      ),
    );
  }

  Widget _buildGradingTab(
    BuildContext context,
    AsyncValue<List<AssignmentDto>> assignmentsAsync,
    Map<String, String> studentNames,
    String tz,
  ) {
    const filters = [
      (value: 'ALL', label: 'Tất cả'),
      (value: 'SUBMITTED', label: 'Đã nộp'),
      (value: 'PENDING', label: 'Chưa nộp'),
      (value: 'GRADED', label: 'Đã chấm'),
    ];

    return RefreshIndicator(
      onRefresh: () => Future.wait([
        ref.read(teacherAssignmentsProvider.notifier).refresh(),
        ref.read(teacherStudentsProvider.notifier).refresh(),
      ]),
      child: assignmentsAsync.when(
        skipLoadingOnRefresh: false,
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (err, _) => ListView(
          physics: const AlwaysScrollableScrollPhysics(),
          padding: const EdgeInsets.all(16),
          children: [
            Card(
              child: Padding(
                padding: const EdgeInsets.all(12),
                child: Wrap(
                  alignment: WrapAlignment.spaceBetween,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  spacing: 8,
                  runSpacing: 6,
                  children: [
                    Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        const Icon(Icons.error_outline),
                        const SizedBox(width: 8),
                        Flexible(child: Text(apiErrorMessage(err))),
                      ],
                    ),
                    TextButton(
                      key: const ValueKey('retry_assignments_button'),
                      onPressed: assignmentsAsync.isLoading
                          ? null
                          : () => ref
                              .read(teacherAssignmentsProvider.notifier)
                              .retry(),
                      child: const Text('Thử lại'),
                    ),
                  ],
                ),
              ),
            ),
          ],
        ),
        data: (all) {
          final visible = _assignmentFilter == 'ALL'
              ? all
              : all.where((a) => a.status == _assignmentFilter).toList();
          final nowUtc = DateTime.now().toUtc();

          return ListView(
            physics: const AlwaysScrollableScrollPhysics(),
            padding: const EdgeInsets.all(16),
            children: [
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  for (final f in filters)
                    ChoiceChip(
                      key: ValueKey('assignment_filter_${f.value}'),
                      label: Text(
                        '${f.label} (${f.value == 'ALL' ? all.length : all.where((a) => a.status == f.value).length})',
                      ),
                      selected: _assignmentFilter == f.value,
                      onSelected: (_) =>
                          setState(() => _assignmentFilter = f.value),
                    ),
                ],
              ),
              const SizedBox(height: 12),
              if (visible.isEmpty)
                Card(
                  child: Padding(
                    padding: const EdgeInsets.all(20),
                    child: Center(
                      child: Text(
                        all.isEmpty
                            ? 'Chưa có bài tập nào.'
                            : 'Không có bài tập ở mục này.',
                      ),
                    ),
                  ),
                )
              else
                for (final a in visible) ...[
                  _TeacherAssignmentCard(
                    assignment: a,
                    studentName: studentNames[a.studentId] ?? 'Không rõ tên',
                    timeZone: tz,
                    nowUtc: nowUtc,
                    onGradeTap: () => _openGradeSheet(
                      a,
                      studentNames[a.studentId],
                    ),
                  ),
                  const SizedBox(height: 8),
                ],
            ],
          );
        },
      ),
    );
  }
}

class _TeacherAssignmentCard extends StatelessWidget {
  const _TeacherAssignmentCard({
    required this.assignment,
    required this.studentName,
    required this.timeZone,
    required this.nowUtc,
    required this.onGradeTap,
  });

  final AssignmentDto assignment;
  final String studentName;
  final String timeZone;
  final DateTime nowUtc;
  final VoidCallback onGradeTap;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final submission = assignment.submission;
    final overdue =
        assignment.dueAt != null && assignment.dueAt!.isBefore(nowUtc);

    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(assignment.title, style: theme.textTheme.titleSmall),
            const SizedBox(height: 2),
            Text(
              '$studentName · ${assignment.dueAt != null ? 'Hạn nộp: ${DateTimeUtils.formatDateTime(assignment.dueAt!, timeZone: timeZone)}' : 'Không có hạn nộp'}',
              style: theme.textTheme.bodySmall?.copyWith(
                color: theme.colorScheme.onSurfaceVariant,
              ),
            ),
            const SizedBox(height: 8),
            Wrap(
              spacing: 6,
              runSpacing: 4,
              children: [
                if (submission?.late == true)
                  const LearningPillBadge(
                    label: 'Nộp muộn',
                    tone: StatusTone.danger,
                  ),
                if (submission == null && overdue)
                  const LearningPillBadge(
                    label: 'Quá hạn',
                    tone: StatusTone.danger,
                  ),
                LearningStatusBadge(status: assignment.status),
              ],
            ),
            if (assignment.instructions != null &&
                assignment.instructions!.isNotEmpty) ...[
              const SizedBox(height: 8),
              Text(assignment.instructions!),
            ],
            if (submission != null) ...[
              const Divider(height: 20),
              Text(
                'Bài nộp lúc ${DateTimeUtils.formatDateTime(submission.submittedAt, timeZone: timeZone)}:',
                style: theme.textTheme.bodySmall,
              ),
              const SizedBox(height: 4),
              Text(submission.textAnswer),
              if (assignment.status == 'GRADED' &&
                  submission.score != null) ...[
                const SizedBox(height: 8),
                Text(
                  'Điểm: ${AssignmentValidator.formatScore(submission.score!)}/10',
                  style: theme.textTheme.titleSmall,
                ),
                if (submission.feedback != null &&
                    submission.feedback!.isNotEmpty)
                  Text('Phản hồi: ${submission.feedback}'),
              ],
            ],
            if (assignment.status == 'SUBMITTED') ...[
              const SizedBox(height: 12),
              Align(
                alignment: Alignment.centerRight,
                child: FilledButton(
                  key: ValueKey('grade_assignment_${assignment.id}'),
                  onPressed: onGradeTap,
                  child: const Text('Chấm bài'),
                ),
              ),
            ],
          ],
        ),
      ),
    );
  }
}

class _StudentOverviewSheet extends ConsumerStatefulWidget {
  const _StudentOverviewSheet({required this.student});

  final StudentSummaryDto student;

  @override
  ConsumerState<_StudentOverviewSheet> createState() =>
      _StudentOverviewSheetState();
}

class _StudentOverviewSheetState extends ConsumerState<_StudentOverviewSheet> {
  late final String? _initialUserId;
  bool _authChanged = false;

  @override
  void initState() {
    super.initState();
    _initialUserId = ref.read(authProvider).user?.id;
  }

  @override
  Widget build(BuildContext context) {
    ref.listen<String?>(authProvider.select((s) => s.user?.id), (prev, next) {
      if (!_authChanged && (_initialUserId == null || next != _initialUserId)) {
        if (mounted) {
          setState(() => _authChanged = true);
        }
      }
    });

    final userId = ref.watch(authProvider.select((s) => s.user?.id));
    final theme = Theme.of(context);

    if (_authChanged || _initialUserId == null || userId != _initialUserId) {
      return SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(20),
          child: Column(
            key: const ValueKey('student_overview_auth_changed'),
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  Expanded(
                    child: Text(
                      'Hồ sơ học viên',
                      style: theme.textTheme.titleMedium,
                    ),
                  ),
                  IconButton(
                    tooltip: 'Đóng',
                    onPressed: () => Navigator.of(context).maybePop(),
                    icon: const Icon(Icons.close),
                  ),
                ],
              ),
              const SizedBox(height: 8),
              const Text(
                'Phiên đăng nhập đã thay đổi. Vui lòng đóng màn hình này.',
              ),
            ],
          ),
        ),
      );
    }

    final student = widget.student;
    final pathAsync = ref.watch(studentLearningPathByIdProvider(student.id));

    return SafeArea(
      child: SingleChildScrollView(
        padding: const EdgeInsets.all(20),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Wrap(
              alignment: WrapAlignment.spaceBetween,
              crossAxisAlignment: WrapCrossAlignment.center,
              spacing: 8,
              runSpacing: 6,
              children: [
                Text(student.fullName, style: theme.textTheme.titleMedium),
                StatusBadge(status: student.status),
              ],
            ),
            const SizedBox(height: 4),
            Text(student.email, style: theme.textTheme.bodySmall),
            const SizedBox(height: 8),
            Wrap(
              spacing: 6,
              runSpacing: 4,
              children: [
                LearningPillBadge(
                  label: student.selfReportedLevel != null
                      ? 'CEFR ${student.selfReportedLevel}'
                      : 'Chưa khai báo',
                  tone: student.selfReportedLevel != null
                      ? StatusTone.info
                      : StatusTone.neutral,
                ),
                LearningPillBadge(
                  label: student.needsConsulting
                      ? 'Cần tư vấn mục tiêu'
                      : 'Đã có mục tiêu',
                  tone: student.needsConsulting
                      ? StatusTone.warning
                      : StatusTone.success,
                ),
              ],
            ),
            const Divider(height: 24),
            Text('Lộ trình hiện tại', style: theme.textTheme.titleSmall),
            const SizedBox(height: 8),
            pathAsync.when(
              skipLoadingOnRefresh: false,
              loading: () => const Center(child: CircularProgressIndicator()),
              error: (err, _) => Wrap(
                spacing: 8,
                runSpacing: 4,
                crossAxisAlignment: WrapCrossAlignment.center,
                children: [
                  Text(apiErrorMessage(err)),
                  TextButton(
                    onPressed: pathAsync.isLoading
                        ? null
                        : () => ref.invalidate(
                              studentLearningPathByIdProvider(student.id),
                            ),
                    child: const Text('Thử lại'),
                  ),
                ],
              ),
              data: (path) => path == null
                  ? const Text('Học viên chưa có lộ trình học đang dùng.')
                  : Text(
                      '${path.title} · Hoàn thành ${path.completionPercent}% (${path.milestones.length} chặng)',
                    ),
            ),
          ],
        ),
      ),
    );
  }
}
