import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import '../../../../core/network/api_error.dart';
import '../../../../core/utils/date_time_utils.dart';
import '../../../../core/widgets/status_badge.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../data/learning_repository.dart';
import '../../models/assignment_dto.dart';
import '../../providers/learning_providers.dart';
import 'learning_formatters.dart';

const int _maxAnswerLength = 20000;

class AssignmentsSection extends ConsumerWidget {
  const AssignmentsSection({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final assignmentsAsync = ref.watch(studentAssignmentsProvider);
    final tz = ref.watch(
      authProvider.select((s) => s.user?.timezone ?? DateTimeUtils.defaultTimeZone),
    );

    return RefreshIndicator(
      onRefresh: () async {
        ref.invalidate(studentAssignmentsProvider);
        try {
          await ref.read(studentAssignmentsProvider.future);
        } catch (_) {}
      },
      child: assignmentsAsync.when(
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (err, _) => ListView(
          physics: const AlwaysScrollableScrollPhysics(),
          padding: const EdgeInsets.all(16),
          children: [
            Card(
              child: ListTile(
                leading: const Icon(Icons.error_outline),
                title: Text(apiErrorMessage(err)),
                trailing: TextButton(
                  onPressed: () => ref.invalidate(studentAssignmentsProvider),
                  child: const Text('Thử lại'),
                ),
              ),
            ),
          ],
        ),
        data: (items) {
          if (items.isEmpty) {
            return ListView(
              physics: const AlwaysScrollableScrollPhysics(),
              padding: const EdgeInsets.all(16),
              children: const [
                Card(
                  child: Padding(
                    padding: EdgeInsets.all(20),
                    child: Center(child: Text('Chưa có bài tập nào.')),
                  ),
                ),
              ],
            );
          }
          return ListView.separated(
            physics: const AlwaysScrollableScrollPhysics(),
            padding: const EdgeInsets.all(16),
            itemCount: items.length,
            separatorBuilder: (_, _) => const SizedBox(height: 8),
            itemBuilder: (context, index) => _AssignmentCard(
              assignment: items[index],
              timeZone: tz,
              onSubmitTap: () => _openSubmitSheet(context, ref, items[index]),
            ),
          );
        },
      ),
    );
  }

  Future<void> _openSubmitSheet(
    BuildContext context,
    WidgetRef ref,
    AssignmentDto assignment,
  ) async {
    final messenger = ScaffoldMessenger.maybeOf(context);
    final scaffold = Scaffold.maybeOf(context);
    final submitted = await showModalBottomSheet<bool>(
      context: context,
      isScrollControlled: true,
      builder: (_) => _SubmitAssignmentSheet(assignment: assignment),
    );
    if (submitted == true) {
      if (context.mounted) {
        ref.invalidate(studentAssignmentsProvider);
      }
      if (messenger != null &&
          messenger.mounted &&
          scaffold != null &&
          scaffold.mounted) {
        messenger.showSnackBar(
          const SnackBar(content: Text('Đã nộp bài thành công.')),
        );
      }
    }
  }
}

class _AssignmentCard extends StatelessWidget {
  const _AssignmentCard({
    required this.assignment,
    required this.timeZone,
    required this.onSubmitTap,
  });

  final AssignmentDto assignment;
  final String timeZone;
  final VoidCallback onSubmitTap;

  @override
  Widget build(BuildContext context) {
    final submission = assignment.submission;
    final overdue = assignment.dueAt != null &&
        assignment.dueAt!.isBefore(DateTime.now().toUtc());
    final canSubmitOrEdit = assignment.status != 'GRADED';

    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Expanded(
                  child: Text(
                    assignment.title,
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                ),
                const SizedBox(width: 8),
                Wrap(
                  spacing: 6,
                  runSpacing: 4,
                  alignment: WrapAlignment.end,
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
              ],
            ),
            if (assignment.dueAt != null) ...[
              const SizedBox(height: 4),
              Text(
                'Hạn nộp: ${DateTimeUtils.formatDateTime(assignment.dueAt!, timeZone: timeZone)}',
              ),
            ],
            if (assignment.instructions != null &&
                assignment.instructions!.isNotEmpty) ...[
              const SizedBox(height: 6),
              Text(assignment.instructions!),
            ],
            if (submission != null) ...[
              const Divider(height: 20),
              Text('Bài làm: ${submission.textAnswer}'),
              if (submission.score != null)
                Text('Điểm: ${submission.score}/10'),
              if (submission.feedback != null &&
                  submission.feedback!.isNotEmpty)
                Text('Nhận xét: ${submission.feedback}'),
            ],
            if (canSubmitOrEdit) ...[
              const SizedBox(height: 10),
              if (submission == null)
                FilledButton(
                  onPressed: onSubmitTap,
                  child: const Text('Nộp bài'),
                )
              else
                OutlinedButton(
                  onPressed: onSubmitTap,
                  child: const Text('Sửa bài đã nộp'),
                ),
            ],
          ],
        ),
      ),
    );
  }
}

class _SubmitAssignmentSheet extends ConsumerStatefulWidget {
  const _SubmitAssignmentSheet({required this.assignment});

  final AssignmentDto assignment;

  @override
  ConsumerState<_SubmitAssignmentSheet> createState() =>
      _SubmitAssignmentSheetState();
}

class _SubmitAssignmentSheetState
    extends ConsumerState<_SubmitAssignmentSheet> {
  final _formKey = GlobalKey<FormState>();
  late final TextEditingController _controller;
  bool _submitting = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _controller = TextEditingController(
      text: widget.assignment.submission?.textAnswer ?? '',
    );
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (!_formKey.currentState!.validate()) return;
    setState(() {
      _submitting = true;
      _error = null;
    });
    try {
      await ref
          .read(learningRepositoryProvider)
          .submitAssignment(widget.assignment.id, _controller.text.trim());
      if (mounted) {
        Navigator.of(context).pop(true);
      }
    } catch (e) {
      if (mounted &&
          e is ApiError &&
          (e.status == 409 || e.code == 'INVALID_STATE_TRANSITION')) {
        ref.invalidate(studentAssignmentsProvider);
      }
      if (mounted) {
        setState(() => _error = apiErrorMessage(e));
      }
    } finally {
      if (mounted) {
        setState(() => _submitting = false);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final isEditing = widget.assignment.submission != null;
    final overdue = widget.assignment.dueAt != null &&
        widget.assignment.dueAt!.isBefore(DateTime.now().toUtc());

    return SafeArea(
      child: SingleChildScrollView(
        padding: EdgeInsets.fromLTRB(
          20,
          20,
          20,
          20 + MediaQuery.of(context).viewInsets.bottom,
        ),
        child: Form(
          key: _formKey,
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(
                '${isEditing ? 'Sửa bài' : 'Nộp bài'}: ${widget.assignment.title}',
                style: Theme.of(context).textTheme.titleMedium,
              ),
              const SizedBox(height: 12),
              TextFormField(
                controller: _controller,
                maxLines: 5,
                maxLength: _maxAnswerLength,
                decoration: const InputDecoration(
                  labelText: 'Nội dung bài làm',
                  border: OutlineInputBorder(),
                ),
                validator: (value) {
                  if (value == null || value.trim().isEmpty) {
                    return 'Vui lòng nhập nội dung bài làm';
                  }
                  return null;
                },
              ),
              if (overdue) ...[
                const SizedBox(height: 8),
                Text(
                  'Đã quá hạn: bài nộp bây giờ sẽ ghi là nộp muộn.',
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                        color: const Color(0xFF92400E),
                      ),
                ),
              ],
              if (_error != null) ...[
                const SizedBox(height: 8),
                Text(
                  _error!,
                  style: TextStyle(color: Theme.of(context).colorScheme.error),
                ),
              ],
              const SizedBox(height: 12),
              FilledButton(
                onPressed: _submitting ? null : _submit,
                child: _submitting
                    ? const SizedBox(
                        height: 18,
                        width: 18,
                        child: CircularProgressIndicator(strokeWidth: 2),
                      )
                    : const Text('Gửi bài'),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
