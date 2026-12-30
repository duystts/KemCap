import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import '../../../../core/network/api_error.dart';
import '../../../../core/utils/date_time_utils.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../data/learning_repository.dart';
import '../../models/learning_path_dto.dart';
import '../../models/session_report_dto.dart';
import '../../providers/learning_providers.dart';
import 'learning_formatters.dart';

const int _maxCommentLength = 5000;
const int _maxTitleLength = 200;
const int _maxAssignments = 20;

const List<({String key, String label})> _skills = [
  (key: 'listening', label: 'Nghe'),
  (key: 'speaking', label: 'Nói'),
  (key: 'reading', label: 'Đọc'),
  (key: 'writing', label: 'Viết'),
  (key: 'grammarVocab', label: 'Ngữ pháp & Từ vựng'),
];

class _DraftAssignmentControllers {
  _DraftAssignmentControllers()
      : title = TextEditingController(),
        instructions = TextEditingController();

  final TextEditingController title;
  final TextEditingController instructions;
  DateTime? dueAt;

  void clear() {
    title.clear();
    instructions.clear();
    dueAt = null;
  }

  void dispose() {
    title.dispose();
    instructions.dispose();
  }
}

/// Bottom sheet xem / điền phiếu đánh giá buổi học (`GET`/`PUT /sessions/{id}/report`).
class SessionReportSheet extends ConsumerStatefulWidget {
  const SessionReportSheet({
    required this.sessionId,
    this.studentName,
    super.key,
  });

  final String sessionId;
  final String? studentName;

  @override
  ConsumerState<SessionReportSheet> createState() => _SessionReportSheetState();
}

class _SessionReportSheetState extends ConsumerState<SessionReportSheet> {
  final TextEditingController _commentController = TextEditingController();
  final Set<String> _taughtIds = <String>{};
  final Set<String> _completedIds = <String>{};
  final Map<String, int?> _scores = <String, int?>{};
  final List<_DraftAssignmentControllers> _assignments = [];
  final List<_DraftAssignmentControllers> _pendingDispose = [];

  late final String? _initialUserId;
  bool _authChanged = false;
  bool _submitting = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _initialUserId = ref.read(authProvider).user?.id;
  }

  @override
  void dispose() {
    _commentController.dispose();
    for (final item in _assignments) {
      item.dispose();
    }
    for (final item in _pendingDispose) {
      item.dispose();
    }
    _pendingDispose.clear();
    super.dispose();
  }

  void _removeAssignmentAt(int index) {
    setState(() {
      final removed = _assignments.removeAt(index);
      _pendingDispose.add(removed);
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (_pendingDispose.remove(removed)) {
          removed.dispose();
        }
      });
    });
  }

  Future<void> _pickAssignmentDueAt(
    _DraftAssignmentControllers target,
    String timeZone,
  ) async {
    if (_submitting || _authChanged) return;
    final nowUtc = DateTime.now().toUtc();
    final todayZoned = DateTimeUtils.toZonedWallClock(
      nowUtc,
      timeZone: timeZone,
    );
    final initialZoned = DateTimeUtils.toZonedWallClock(
      target.dueAt ?? nowUtc.add(const Duration(days: 3)),
      timeZone: timeZone,
    );
    final firstDate = DateTime(
      todayZoned.year,
      todayZoned.month,
      todayZoned.day,
    );
    final initialDate = DateTime(
      initialZoned.year,
      initialZoned.month,
      initialZoned.day,
    );
    final pickedDate = await showDatePicker(
      context: context,
      initialDate: initialDate,
      firstDate: initialDate.isBefore(firstDate) ? initialDate : firstDate,
      lastDate: DateTime(todayZoned.year + 2, 12, 31),
    );
    if (pickedDate == null ||
        !mounted ||
        _authChanged ||
        !_assignments.contains(target)) {
      return;
    }
    final pickedTime = await showTimePicker(
      context: context,
      initialTime: target.dueAt != null
          ? TimeOfDay(hour: initialZoned.hour, minute: initialZoned.minute)
          : const TimeOfDay(hour: 23, minute: 59),
    );
    if (pickedTime == null ||
        !mounted ||
        _authChanged ||
        !_assignments.contains(target)) {
      return;
    }
    final utcDueAt = DateTime.utc(
      pickedDate.year,
      pickedDate.month,
      pickedDate.day,
      pickedTime.hour,
      pickedTime.minute,
    ).subtract(DateTimeUtils.offsetForTimeZone(timeZone));
    setState(() => target.dueAt = utcDueAt);
  }

  ReportScores _buildScores() => ReportScores(
        listening: _scores['listening'],
        speaking: _scores['speaking'],
        reading: _scores['reading'],
        writing: _scores['writing'],
        grammarVocab: _scores['grammarVocab'],
      );

  List<String> _validate() {
    final errors = <String>[];
    if (_buildScores().isEmpty) {
      errors.add('Cần chấm ít nhất một kỹ năng.');
    }
    if (_commentController.text.trim().isEmpty) {
      errors.add('Cần nhận xét buổi học.');
    }
    if (_assignments.any((a) => a.title.text.trim().isEmpty)) {
      errors.add('Bài tập cần có tiêu đề.');
    }
    return errors;
  }

  Future<void> _submit(
    SessionReportDto report,
    LearningPathDto? activePath,
  ) async {
    if (_submitting || _authChanged || _initialUserId == null) return;
    final validationErrors = _validate();
    if (validationErrors.isNotEmpty) {
      setState(() => _error = validationErrors.join('\n'));
      return;
    }

    final validTopicIds = report.teacherAssigned && activePath != null
        ? activePath.milestones
            .expand((m) => m.topics)
            .map((t) => t.id)
            .toSet()
        : const <String>{};

    // Khi teacherAssigned == false, tuyệt đối không gửi taughtTopicIds / completedTopicIds.
    final completed = report.teacherAssigned
        ? _completedIds.where(validTopicIds.contains).toList()
        : const <String>[];
    final taught = report.teacherAssigned
        ? <String>{..._taughtIds, ..._completedIds}
            .where(validTopicIds.contains)
            .toList()
        : const <String>[];

    final request = SubmitReportRequest(
      taughtTopicIds: taught,
      completedTopicIds: completed,
      scores: _buildScores(),
      comment: _commentController.text.trim(),
      assignments: _assignments
          .map(
            (a) => NewAssignmentInput(
              title: a.title.text.trim(),
              instructions: a.instructions.text.trim(),
              dueAt: a.dueAt,
            ),
          )
          .toList(),
    );

    setState(() {
      _submitting = true;
      _error = null;
    });

    try {
      await ref
          .read(learningRepositoryProvider)
          .submitSessionReport(widget.sessionId, request);
      if (!mounted ||
          _authChanged ||
          ref.read(authProvider).user?.id != _initialUserId) {
        return;
      }
      ref.invalidate(pendingSessionReportsProvider);
      ref.invalidate(teacherAssignmentsProvider);
      ref.invalidate(sessionReportProvider(widget.sessionId));
      ref.invalidate(studentLearningPathByIdProvider(report.studentId));
      Navigator.of(context).pop(true);
    } catch (e) {
      if (!mounted ||
          _authChanged ||
          ref.read(authProvider).user?.id != _initialUserId) {
        return;
      }
      if (e is ApiError &&
          (e.status == 409 || e.code == 'INVALID_STATE_TRANSITION')) {
        ref.invalidate(pendingSessionReportsProvider);
        ref.invalidate(sessionReportProvider(widget.sessionId));
      }
      setState(() => _error = apiErrorMessage(e));
    } finally {
      if (mounted) {
        setState(() => _submitting = false);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    // Khóa vĩnh viễn sheet khi tài khoản từng rời khỏi giáo viên ban đầu (kể cả quay lại cùng ID).
    ref.listen<String?>(authProvider.select((s) => s.user?.id), (prev, next) {
      if (!_authChanged && (_initialUserId == null || next != _initialUserId)) {
        _commentController.clear();
        for (final item in _assignments) {
          item.clear();
        }
        if (mounted) {
          setState(() {
            _authChanged = true;
            _taughtIds.clear();
            _completedIds.clear();
            _scores.clear();
            _error = null;
          });
        }
      }
    });

    final userId = ref.watch(authProvider.select((s) => s.user?.id));
    final viewInsetsBottom = MediaQuery.viewInsetsOf(context).bottom;

    if (_authChanged || _initialUserId == null || userId != _initialUserId) {
      return _buildAuthChangedView(context, viewInsetsBottom);
    }

    final reportAsync = ref.watch(sessionReportProvider(widget.sessionId));
    final tz = ref.watch(
      authProvider.select(
        (s) => s.user?.timezone ?? DateTimeUtils.defaultTimeZone,
      ),
    );

    return PopScope(
      canPop: !_submitting,
      child: SafeArea(
        child: SingleChildScrollView(
          padding: EdgeInsets.fromLTRB(20, 20, 20, 20 + viewInsetsBottom),
          child: reportAsync.when(
            skipLoadingOnRefresh: false,
            loading: () => const Padding(
              padding: EdgeInsets.all(24),
              child: Center(child: CircularProgressIndicator()),
            ),
            error: (err, _) => Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Text(apiErrorMessage(err), textAlign: TextAlign.center),
                const SizedBox(height: 12),
                FilledButton(
                  onPressed: reportAsync.isLoading
                      ? null
                      : () => ref.invalidate(
                            sessionReportProvider(widget.sessionId),
                          ),
                  child: const Text('Thử lại'),
                ),
              ],
            ),
            data: (report) {
              if (report == null) {
                return _buildAuthChangedBody(context);
              }
              if (report.status != 'PENDING') {
                return _buildReadOnlyReport(context, report, tz);
              }
              // Chỉ tải lộ trình khi giáo viên vẫn còn phụ trách học viên (T148).
              final pathAsync = report.teacherAssigned
                  ? ref.watch(studentLearningPathByIdProvider(report.studentId))
                  : null;
              return _buildPendingForm(context, report, pathAsync, tz);
            },
          ),
        ),
      ),
    );
  }

  Widget _buildAuthChangedView(BuildContext context, double viewInsetsBottom) {
    return SafeArea(
      child: SingleChildScrollView(
        padding: EdgeInsets.fromLTRB(20, 20, 20, 20 + viewInsetsBottom),
        child: _buildAuthChangedBody(context),
      ),
    );
  }

  Widget _buildAuthChangedBody(BuildContext context) {
    final theme = Theme.of(context);
    return Column(
      key: const ValueKey('session_report_auth_changed'),
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            Expanded(
              child: Text(
                'Phiếu đánh giá buổi học',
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
        const Text('Phiên đăng nhập đã thay đổi. Vui lòng đóng màn hình này.'),
      ],
    );
  }

  Widget _buildReadOnlyReport(
    BuildContext context,
    SessionReportDto report,
    String tz,
  ) {
    return Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          alignment: WrapAlignment.spaceBetween,
          crossAxisAlignment: WrapCrossAlignment.center,
          spacing: 8,
          runSpacing: 6,
          children: [
            Text(
              'Phiếu đánh giá buổi học',
              style: Theme.of(context).textTheme.titleMedium,
            ),
            LearningStatusBadge(status: report.status),
          ],
        ),
        const SizedBox(height: 8),
        if (report.submittedAt != null)
          Text(
            'Đã nộp: ${DateTimeUtils.formatDateTime(report.submittedAt!, timeZone: tz)}',
          ),
        if (report.comment != null && report.comment!.isNotEmpty) ...[
          const SizedBox(height: 8),
          Text(report.comment!),
        ],
        if (report.closeReason != null && report.closeReason!.isNotEmpty) ...[
          const SizedBox(height: 8),
          Text('Lý do đóng: ${report.closeReason}'),
        ],
      ],
    );
  }

  Widget _buildPendingForm(
    BuildContext context,
    SessionReportDto report,
    AsyncValue<LearningPathDto?>? pathAsync,
    String tz,
  ) {
    final theme = Theme.of(context);
    final activePath = pathAsync?.asData?.value;
    final loadingTopics =
        report.teacherAssigned && (pathAsync?.isLoading ?? false);

    return Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(
          widget.studentName != null && widget.studentName!.isNotEmpty
              ? 'Phiếu đánh giá · ${widget.studentName}'
              : 'Phiếu đánh giá buổi học',
          style: theme.textTheme.titleMedium,
        ),
        const SizedBox(height: 4),
        Text(
          '${report.overdue ? 'Đã quá hạn nộp' : 'Hạn nộp'}: '
          '${DateTimeUtils.formatDateTime(report.dueAt, timeZone: tz)}',
          style: theme.textTheme.bodySmall?.copyWith(
            color: report.overdue
                ? theme.colorScheme.error
                : theme.colorScheme.onSurfaceVariant,
          ),
        ),
        const Divider(height: 24),

        // 1. Chủ đề lộ trình (ẩn hoàn toàn checkbox khi teacherAssigned == false)
        Text('Chủ đề trong lộ trình', style: theme.textTheme.titleSmall),
        const SizedBox(height: 8),
        if (!report.teacherAssigned)
          Card(
            key: const ValueKey('unassigned_topic_notice'),
            child: Padding(
              padding: const EdgeInsets.all(12),
              child: Text(
                'Bạn không còn phụ trách học viên này nên phiếu không chọn chủ đề lộ trình. '
                'Bạn vẫn nộp được điểm, nhận xét và bài tập của buổi mình đã dạy.',
                style: theme.textTheme.bodySmall,
              ),
            ),
          )
        else
          _buildTopicsSection(context, report.studentId, pathAsync!),

        const SizedBox(height: 16),

        // 2. Điểm 5 kỹ năng (1..5, bấm lại để bỏ chọn)
        Text(
          'Điểm kỹ năng (1–5, bấm lại để bỏ trống)',
          style: theme.textTheme.titleSmall,
        ),
        const SizedBox(height: 8),
        for (final skill in _skills) ...[
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 4),
            child: Wrap(
              alignment: WrapAlignment.spaceBetween,
              crossAxisAlignment: WrapCrossAlignment.center,
              spacing: 8,
              runSpacing: 4,
              children: [
                Text(skill.label, style: theme.textTheme.bodyMedium),
                Wrap(
                  spacing: 4,
                  children: [
                    for (var n = 1; n <= 5; n++)
                      ChoiceChip(
                        key: ValueKey('score_${skill.key}_$n'),
                        label: Text('$n'),
                        selected: _scores[skill.key] == n,
                        onSelected: _submitting
                            ? null
                            : (_) => setState(() {
                                  _scores[skill.key] =
                                      _scores[skill.key] == n ? null : n;
                                }),
                      ),
                  ],
                ),
              ],
            ),
          ),
        ],

        const SizedBox(height: 16),

        // 3. Nhận xét
        TextField(
          key: const ValueKey('report_comment_field'),
          controller: _commentController,
          enabled: !_submitting,
          maxLines: 3,
          maxLength: _maxCommentLength,
          decoration: const InputDecoration(
            labelText: 'Nhận xét buổi học',
            hintText: 'Học viên làm tốt điều gì, cần luyện thêm gì…',
            border: OutlineInputBorder(),
          ),
        ),

        const SizedBox(height: 8),

        // 4. Bài tập về nhà
        Wrap(
          alignment: WrapAlignment.spaceBetween,
          crossAxisAlignment: WrapCrossAlignment.center,
          spacing: 8,
          runSpacing: 4,
          children: [
            Text('Bài tập về nhà', style: theme.textTheme.titleSmall),
            TextButton.icon(
              key: const ValueKey('add_report_assignment_button'),
              onPressed: _submitting || _assignments.length >= _maxAssignments
                  ? null
                  : () => setState(
                        () => _assignments.add(_DraftAssignmentControllers()),
                      ),
              icon: const Icon(Icons.add, size: 18),
              label: const Text('Thêm bài tập'),
            ),
          ],
        ),
        for (var i = 0; i < _assignments.length; i++) ...[
          Card(
            key: ObjectKey(_assignments[i]),
            child: Padding(
              padding: const EdgeInsets.all(12),
              child: Column(
                children: [
                  Row(
                    children: [
                      Expanded(
                        child: TextField(
                          key: ValueKey('report_assignment_title_$i'),
                          controller: _assignments[i].title,
                          enabled: !_submitting,
                          maxLength: _maxTitleLength,
                          decoration: InputDecoration(
                            labelText: 'Tiêu đề bài tập ${i + 1}',
                            border: const OutlineInputBorder(),
                          ),
                        ),
                      ),
                      IconButton(
                        key: ValueKey('delete_report_assignment_$i'),
                        tooltip: 'Xóa bài tập',
                        onPressed:
                            _submitting ? null : () => _removeAssignmentAt(i),
                        icon: const Icon(Icons.delete_outline),
                      ),
                    ],
                  ),
                  const SizedBox(height: 8),
                  TextField(
                    key: ValueKey('report_assignment_instructions_$i'),
                    controller: _assignments[i].instructions,
                    enabled: !_submitting,
                    maxLines: 2,
                    maxLength: _maxCommentLength,
                    decoration: const InputDecoration(
                      labelText: 'Hướng dẫn (không bắt buộc)',
                      border: OutlineInputBorder(),
                    ),
                  ),
                  const SizedBox(height: 8),
                  Align(
                    alignment: Alignment.centerLeft,
                    child: Wrap(
                      spacing: 8,
                      runSpacing: 4,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      children: [
                        OutlinedButton.icon(
                          key: ValueKey('pick_report_assignment_due_$i'),
                          onPressed: _submitting
                              ? null
                              : () => _pickAssignmentDueAt(_assignments[i], tz),
                          icon: const Icon(Icons.schedule, size: 18),
                          label: Text(
                            _assignments[i].dueAt == null
                                ? 'Chọn hạn nộp (tùy chọn)'
                                : 'Hạn nộp: ${DateTimeUtils.formatDateTime(_assignments[i].dueAt!, timeZone: tz)}',
                          ),
                        ),
                        if (_assignments[i].dueAt != null)
                          TextButton(
                            key: ValueKey('clear_report_assignment_due_$i'),
                            onPressed: _submitting
                                ? null
                                : () => setState(
                                      () => _assignments[i].dueAt = null,
                                    ),
                            child: const Text('Xóa hạn'),
                          ),
                      ],
                    ),
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 8),
        ],

        if (_error != null) ...[
          const SizedBox(height: 8),
          Text(
            _error!,
            style: TextStyle(color: theme.colorScheme.error),
          ),
        ],

        const SizedBox(height: 12),
        Text(
          'Lưu ý: Phiếu chỉ nộp được một lần, không sửa được sau khi nộp.',
          style: theme.textTheme.bodySmall?.copyWith(
            color: theme.colorScheme.onSurfaceVariant,
          ),
        ),
        const SizedBox(height: 12),
        FilledButton(
          key: const ValueKey('submit_session_report_button'),
          onPressed: _submitting || loadingTopics
              ? null
              : () => _submit(report, activePath),
          child: _submitting
              ? const SizedBox(
                  height: 18,
                  width: 18,
                  child: CircularProgressIndicator(strokeWidth: 2),
                )
              : const Text('Nộp phiếu'),
        ),
      ],
    );
  }

  Widget _buildTopicsSection(
    BuildContext context,
    String studentId,
    AsyncValue<LearningPathDto?> pathAsync,
  ) {
    final theme = Theme.of(context);
    return pathAsync.when(
      skipLoadingOnRefresh: false,
      loading: () => const Padding(
        padding: EdgeInsets.symmetric(vertical: 8),
        child: Text('Đang tải lộ trình…'),
      ),
      error: (err, _) => Wrap(
        spacing: 8,
        runSpacing: 4,
        crossAxisAlignment: WrapCrossAlignment.center,
        children: [
          Text(
            apiErrorMessage(err),
            style: TextStyle(color: theme.colorScheme.error),
          ),
          TextButton(
            onPressed: pathAsync.isLoading
                ? null
                : () => ref.invalidate(
                      studentLearningPathByIdProvider(studentId),
                    ),
            child: const Text('Thử lại'),
          ),
        ],
      ),
      data: (path) {
        final milestones = path?.milestones ?? const <MilestoneItem>[];
        final hasTopics = milestones.any((m) => m.topics.isNotEmpty);
        if (!hasTopics) {
          return Text(
            'Không có chủ đề để chọn. Bạn vẫn nộp được phiếu.',
            style: theme.textTheme.bodySmall,
          );
        }
        return Column(
          children: [
            for (final milestone in milestones)
              if (milestone.topics.isNotEmpty)
                Card(
                  margin: const EdgeInsets.only(bottom: 8),
                  child: Padding(
                    padding: const EdgeInsets.all(12),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          milestone.title,
                          style: theme.textTheme.labelLarge,
                        ),
                        const SizedBox(height: 6),
                        for (final topic in milestone.topics)
                          Padding(
                            padding: const EdgeInsets.symmetric(vertical: 4),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(topic.title),
                                Wrap(
                                  spacing: 8,
                                  runSpacing: 4,
                                  crossAxisAlignment: WrapCrossAlignment.center,
                                  children: [
                                    FilterChip(
                                      key: ValueKey('taught_topic_${topic.id}'),
                                      label: const Text('Đã dạy'),
                                      selected: _taughtIds.contains(topic.id) ||
                                          _completedIds.contains(topic.id),
                                      onSelected: _submitting ||
                                              _completedIds.contains(topic.id)
                                          ? null
                                          : (selected) => setState(() {
                                                if (selected) {
                                                  _taughtIds.add(topic.id);
                                                } else {
                                                  _taughtIds.remove(topic.id);
                                                }
                                              }),
                                    ),
                                    if (topic.status == 'DONE')
                                      Text(
                                        'Đã hoàn thành trước đó',
                                        style: theme.textTheme.bodySmall,
                                      )
                                    else
                                      FilterChip(
                                        key: ValueKey(
                                          'completed_topic_${topic.id}',
                                        ),
                                        label: const Text('Hoàn thành'),
                                        selected:
                                            _completedIds.contains(topic.id),
                                        onSelected: _submitting
                                            ? null
                                            : (selected) => setState(() {
                                                  if (selected) {
                                                    _completedIds.add(topic.id);
                                                  } else {
                                                    _completedIds
                                                        .remove(topic.id);
                                                  }
                                                }),
                                      ),
                                  ],
                                ),
                              ],
                            ),
                          ),
                      ],
                    ),
                  ),
                ),
          ],
        );
      },
    );
  }
}
