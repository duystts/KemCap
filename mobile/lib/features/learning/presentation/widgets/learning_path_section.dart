import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import '../../../../core/network/api_error.dart';
import '../../../../core/utils/date_time_utils.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../models/learning_path_dto.dart';
import '../../providers/learning_providers.dart';
import 'learning_formatters.dart';

class LearningPathSection extends ConsumerWidget {
  const LearningPathSection({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final activeAsync = ref.watch(activeLearningPathProvider);
    final archivedAsync = ref.watch(archivedLearningPathsProvider);
    final tz = ref.watch(
      authProvider.select((s) => s.user?.timezone ?? DateTimeUtils.defaultTimeZone),
    );

    return RefreshIndicator(
      onRefresh: () async {
        ref.invalidate(activeLearningPathProvider);
        ref.invalidate(archivedLearningPathsProvider);
        try {
          await Future.wait([
            ref.read(activeLearningPathProvider.future),
            ref.read(archivedLearningPathsProvider.future),
          ]);
        } catch (_) {}
      },
      child: ListView(
        physics: const AlwaysScrollableScrollPhysics(),
        padding: const EdgeInsets.all(16),
        children: [
          activeAsync.when(
            loading: () => const Center(
              child: Padding(
                padding: EdgeInsets.all(24),
                child: CircularProgressIndicator(),
              ),
            ),
            error: (err, _) => Card(
              child: ListTile(
                leading: const Icon(Icons.error_outline),
                title: Text(apiErrorMessage(err)),
                trailing: TextButton(
                  onPressed: () => ref.invalidate(activeLearningPathProvider),
                  child: const Text('Thử lại'),
                ),
              ),
            ),
            data: (path) => path == null
                ? const Card(
                    child: Padding(
                      padding: EdgeInsets.all(20),
                      child: Column(
                        children: [
                          Icon(Icons.route_outlined, size: 40),
                          SizedBox(height: 8),
                          Text('Chưa có lộ trình học đang dùng'),
                        ],
                      ),
                    ),
                  )
                : _PathCard(path: path, timeZone: tz, initiallyExpanded: true),
          ),
          const SizedBox(height: 16),
          archivedAsync.when(
            loading: () => const SizedBox.shrink(),
            error: (err, _) => Card(
              child: ListTile(
                leading: const Icon(Icons.error_outline),
                title: Text(apiErrorMessage(err)),
                trailing: TextButton(
                  onPressed: () =>
                      ref.invalidate(archivedLearningPathsProvider),
                  child: const Text('Thử lại'),
                ),
              ),
            ),
            data: (archived) {
              if (archived.isEmpty) return const SizedBox.shrink();
              return Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'Lộ trình đã lưu trữ (${archived.length})',
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                  const SizedBox(height: 8),
                  for (final item in archived) ...[
                    _PathCard(
                      path: item,
                      timeZone: tz,
                      initiallyExpanded: false,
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
}

class _PathCard extends StatelessWidget {
  const _PathCard({
    required this.path,
    required this.timeZone,
    required this.initiallyExpanded,
  });

  final LearningPathDto path;
  final String timeZone;
  final bool initiallyExpanded;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final progress = (path.completionPercent.clamp(0, 100)) / 100;

    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Expanded(
                  child: Text(path.title, style: theme.textTheme.titleMedium),
                ),
                const SizedBox(width: 8),
                LearningStatusBadge(status: path.status),
              ],
            ),
            if (path.source == 'PLACEMENT' && path.sourceSubmittedAt != null)
              Padding(
                padding: const EdgeInsets.only(top: 4),
                child: Text(
                  'Lập từ kết quả test đầu vào ngày '
                  '${DateTimeUtils.formatDate(path.sourceSubmittedAt!, timeZone: timeZone)}',
                  style: theme.textTheme.bodySmall,
                ),
              ),
            if (path.archivedAt != null)
              Padding(
                padding: const EdgeInsets.only(top: 4),
                child: Text(
                  'Lưu trữ ngày '
                  '${DateTimeUtils.formatDate(path.archivedAt!, timeZone: timeZone)}',
                  style: theme.textTheme.bodySmall,
                ),
              ),
            const SizedBox(height: 10),
            LinearProgressIndicator(value: progress),
            const SizedBox(height: 4),
            Text(
              'Hoàn thành: ${path.completionPercent}%',
              style: theme.textTheme.bodySmall,
            ),
            if (path.milestones.isNotEmpty) ...[
              const SizedBox(height: 8),
              for (final milestone in path.milestones)
                ExpansionTile(
                  tilePadding: EdgeInsets.zero,
                  initiallyExpanded: initiallyExpanded,
                  title: Text(milestone.title),
                  subtitle: milestone.targetDate != null
                      ? Text(
                          'Mục tiêu: ${formatLocalDate(milestone.targetDate!)}',
                        )
                      : null,
                  trailing: LearningStatusBadge(status: milestone.status),
                  children: [
                    for (final topic in milestone.topics)
                      ListTile(
                        dense: true,
                        contentPadding: const EdgeInsets.only(left: 8),
                        leading: Icon(
                          topic.status == 'DONE'
                              ? Icons.check_circle
                              : Icons.radio_button_unchecked,
                          size: 18,
                          color: topic.status == 'DONE'
                              ? theme.colorScheme.primary
                              : null,
                        ),
                        title: Text(topic.title),
                        subtitle: topic.objective != null
                            ? Text(topic.objective!)
                            : null,
                      ),
                  ],
                ),
            ],
          ],
        ),
      ),
    );
  }
}
