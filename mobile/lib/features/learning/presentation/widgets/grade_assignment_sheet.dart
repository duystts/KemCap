import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import '../../../../core/network/api_error.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../data/learning_repository.dart';
import '../../models/assignment_dto.dart';
import '../../models/assignment_validator.dart';
import '../../providers/learning_providers.dart';

const int _maxFeedbackLength = 5000;

/// Bottom sheet chấm điểm bài tập (`POST /assignments/{id}/grade`, bước 0.5 trong 0..10).
class GradeAssignmentSheet extends ConsumerStatefulWidget {
  const GradeAssignmentSheet({
    required this.assignment,
    this.studentName,
    super.key,
  });

  final AssignmentDto assignment;
  final String? studentName;

  @override
  ConsumerState<GradeAssignmentSheet> createState() =>
      _GradeAssignmentSheetState();
}

class _GradeAssignmentSheetState extends ConsumerState<GradeAssignmentSheet> {
  final _formKey = GlobalKey<FormState>();
  final TextEditingController _scoreController = TextEditingController();
  final TextEditingController _feedbackController = TextEditingController();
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
    _scoreController.dispose();
    _feedbackController.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (_submitting || _authChanged || _initialUserId == null) return;
    if (!_formKey.currentState!.validate()) return;

    final parsedScore = AssignmentValidator.tryParseScore(
      _scoreController.text,
    );
    if (parsedScore == null) return;

    setState(() {
      _submitting = true;
      _error = null;
    });

    try {
      await ref.read(learningRepositoryProvider).gradeAssignment(
            widget.assignment.id,
            score: parsedScore,
            feedback: _feedbackController.text,
          );
      if (!mounted ||
          _authChanged ||
          ref.read(authProvider).user?.id != _initialUserId) {
        return;
      }
      ref.invalidate(teacherAssignmentsProvider);
      Navigator.of(context).pop(true);
    } catch (e) {
      if (!mounted ||
          _authChanged ||
          ref.read(authProvider).user?.id != _initialUserId) {
        return;
      }
      if (e is ApiError &&
          (e.status == 409 || e.code == 'INVALID_STATE_TRANSITION')) {
        ref.invalidate(teacherAssignmentsProvider);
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
        _scoreController.clear();
        _feedbackController.clear();
        if (mounted) {
          setState(() {
            _authChanged = true;
            _error = null;
          });
        }
      }
    });

    final userId = ref.watch(authProvider.select((s) => s.user?.id));
    final viewInsetsBottom = MediaQuery.viewInsetsOf(context).bottom;
    final theme = Theme.of(context);

    if (_authChanged || _initialUserId == null || userId != _initialUserId) {
      return SafeArea(
        child: SingleChildScrollView(
          padding: EdgeInsets.fromLTRB(20, 20, 20, 20 + viewInsetsBottom),
          child: Column(
            key: const ValueKey('grade_assignment_auth_changed'),
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  Expanded(
                    child: Text('Chấm bài', style: theme.textTheme.titleMedium),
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

    final submission = widget.assignment.submission;

    return PopScope(
      canPop: !_submitting,
      child: SafeArea(
        child: SingleChildScrollView(
          padding: EdgeInsets.fromLTRB(20, 20, 20, 20 + viewInsetsBottom),
          child: Form(
            key: _formKey,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Text(
                  'Chấm bài: ${widget.assignment.title}',
                  style: theme.textTheme.titleMedium,
                ),
                if (widget.studentName != null &&
                    widget.studentName!.isNotEmpty) ...[
                  const SizedBox(height: 4),
                  Text(
                    'Học viên: ${widget.studentName}',
                    style: theme.textTheme.bodySmall,
                  ),
                ],
                if (submission != null) ...[
                  const SizedBox(height: 12),
                  Card(
                    child: Padding(
                      padding: const EdgeInsets.all(12),
                      child: Text(submission.textAnswer),
                    ),
                  ),
                ],
                const SizedBox(height: 16),
                TextFormField(
                  key: const ValueKey('grade_score_field'),
                  controller: _scoreController,
                  enabled: !_submitting,
                  keyboardType: const TextInputType.numberWithOptions(
                    decimal: true,
                  ),
                  decoration: const InputDecoration(
                    labelText: 'Điểm (0–10, bước 0.5)',
                    hintText: 'Ví dụ: 8.5 hoặc 8,5',
                    border: OutlineInputBorder(),
                  ),
                  validator: AssignmentValidator.validateScoreInput,
                ),
                const SizedBox(height: 12),
                TextFormField(
                  key: const ValueKey('grade_feedback_field'),
                  controller: _feedbackController,
                  enabled: !_submitting,
                  maxLines: 3,
                  maxLength: _maxFeedbackLength,
                  decoration: const InputDecoration(
                    labelText: 'Phản hồi (không bắt buộc)',
                    border: OutlineInputBorder(),
                  ),
                ),
                if (_error != null) ...[
                  const SizedBox(height: 8),
                  Text(
                    _error!,
                    style: TextStyle(color: theme.colorScheme.error),
                  ),
                ],
                const SizedBox(height: 8),
                Text(
                  'Lưu ý: Bài đã chấm không chấm lại được và học viên sẽ nhận thông báo.',
                  style: theme.textTheme.bodySmall?.copyWith(
                    color: theme.colorScheme.onSurfaceVariant,
                  ),
                ),
                const SizedBox(height: 12),
                FilledButton(
                  key: const ValueKey('submit_grade_button'),
                  onPressed: _submitting ? null : _submit,
                  child: _submitting
                      ? const SizedBox(
                          height: 18,
                          width: 18,
                          child: CircularProgressIndicator(strokeWidth: 2),
                        )
                      : const Text('Lưu điểm'),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
