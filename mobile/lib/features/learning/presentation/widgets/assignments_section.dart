import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import '../../../../core/network/api_error.dart';
import '../../../../core/utils/date_time_utils.dart';
import '../../../../core/widgets/status_badge.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../data/learning_repository.dart';
import '../../models/assignment_dto.dart';
import '../../providers/learning_providers.dart';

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
        await ref.read(studentAssignmentsProvider.future);
      },
      child: assignmentsAsync.when(
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (err, _) => ListView(
          padding: const EdgeInsets.all(16),
          children: [
            Card(
              child: ListTile(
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
            padding: const EdgeInsets.all(16),
            itemCount: items.length,
            separatorBuilder: (_, _) => const SizedBox(height: 8),
            itemBuilder: (context, index) => _AssignmentCard(
              assignment: items[index],
              timeZone: tz,
              onSubmitTap: () => _openSubmitSheet(context, items[index]),
            ),
          );
        },
      ),
    );
  }

  void _openSubmitSheet(BuildContext context, AssignmentDto assignment) {
    showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      builder: (_) => _SubmitAssignmentSheet(assignment: assignment),
    );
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
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Expanded(
                  child: Text(
                    assignment.title,
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                ),
                const SizedBox(width: 8),
                StatusBadge(status: assignment.status),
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
            ] else ...[
              const SizedBox(height: 10),
              FilledButton(
                onPressed: onSubmitTap,
                child: const Text('Nộp bài'),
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
  final _controller = TextEditingController();
  bool _submitting = false;
  String? _error;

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
      ref.invalidate(studentAssignmentsProvider);
      if (mounted) {
        Navigator.of(context).pop();
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Đã nộp bài thành công.')),
        );
      }
    } catch (e) {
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
    return Padding(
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
              'Nộp bài: ${widget.assignment.title}',
              style: Theme.of(context).textTheme.titleMedium,
            ),
            const SizedBox(height: 12),
            TextFormField(
              controller: _controller,
              maxLines: 5,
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
    );
  }
}
