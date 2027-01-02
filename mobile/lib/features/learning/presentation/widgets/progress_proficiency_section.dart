import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import '../../../../core/network/api_error.dart';
import '../../../../core/utils/date_time_utils.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../models/proficiency_dto.dart';
import '../../models/progress_dto.dart';
import '../../models/session_report_dto.dart';
import '../../providers/learning_providers.dart';
import 'learning_formatters.dart';

class ProgressProficiencySection extends ConsumerWidget {
  const ProgressProficiencySection({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final proficiencyAsync = ref.watch(studentProficiencyProvider);
    final progressAsync = ref.watch(studentProgressProvider);
    final tz = ref.watch(
      authProvider.select((s) => s.user?.timezone ?? DateTimeUtils.defaultTimeZone),
    );

    return RefreshIndicator(
      onRefresh: () async {
        ref.invalidate(studentProficiencyProvider);
        ref.invalidate(studentProgressProvider);
        try {
          await Future.wait([
            ref.read(studentProficiencyProvider.future),
            ref.read(studentProgressProvider.future),
          ]);
        } catch (_) {}
      },
      child: ListView(
        physics: const AlwaysScrollableScrollPhysics(),
        padding: const EdgeInsets.all(16),
        children: [
          Text(
            'Năng lực CEFR',
            style: Theme.of(context).textTheme.titleMedium,
          ),
          const SizedBox(height: 8),
          proficiencyAsync.when(
            loading: () => const Center(child: CircularProgressIndicator()),
            error: (err, _) => Card(
              child: ListTile(
                leading: const Icon(Icons.error_outline),
                title: Text(apiErrorMessage(err)),
                trailing: TextButton(
                  onPressed: () => ref.invalidate(studentProficiencyProvider),
                  child: const Text('Thử lại'),
                ),
              ),
            ),
            data: (prof) => _ProficiencyCard(proficiency: prof),
          ),
          const SizedBox(height: 16),
          Text(
            'Tiến độ & Phiếu đánh giá',
            style: Theme.of(context).textTheme.titleMedium,
          ),
          const SizedBox(height: 8),
          progressAsync.when(
            loading: () => const Center(child: CircularProgressIndicator()),
            error: (err, _) => Card(
              child: ListTile(
                leading: const Icon(Icons.error_outline),
                title: Text(apiErrorMessage(err)),
                trailing: TextButton(
                  onPressed: () => ref.invalidate(studentProgressProvider),
                  child: const Text('Thử lại'),
                ),
              ),
            ),
            data: (progress) => _ProgressCard(
              progress: progress,
              timeZone: tz,
              onTapReport: (sessionId) =>
                  _showReportSheet(context, sessionId, tz),
            ),
          ),
        ],
      ),
    );
  }

  void _showReportSheet(
    BuildContext context,
    String sessionId,
    String timeZone,
  ) {
    showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      builder: (context) => _SessionReportSheet(
        sessionId: sessionId,
        timeZone: timeZone,
      ),
    );
  }
}

class _ProficiencyCard extends StatelessWidget {
  const _ProficiencyCard({required this.proficiency});

  final ProficiencyDto proficiency;

  @override
  Widget build(BuildContext context) {
    final current = proficiency.current;
    final preliminary = proficiency.preliminary;

    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            if (current != null) ...[
              Text(
                'Đánh giá ngày ${formatLocalDate(current.assessedAt)} '
                '(${assessmentTypeLabel(current.type)})',
              ),
              const SizedBox(height: 8),
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  Chip(label: Text('Nghe: ${current.listening}')),
                  Chip(label: Text('Nói: ${current.speaking}')),
                  Chip(label: Text('Đọc: ${current.reading}')),
                  Chip(label: Text('Viết: ${current.writing}')),
                  Chip(label: Text('NP & TV: ${current.grammarVocab}')),
                ],
              ),
              if (current.notes != null && current.notes!.isNotEmpty) ...[
                const SizedBox(height: 8),
                Text(current.notes!),
              ],
            ] else if (preliminary != null) ...[
              Text(
                'Trình độ sơ bộ (test đầu vào): ${preliminary.overallCefr ?? 'Chờ chấm'}',
              ),
            ] else
              const Text('Chưa có đánh giá năng lực.'),
            if (proficiency.needsConsulting) ...[
              const SizedBox(height: 8),
              const Text('Học viên cần tư vấn mục tiêu/lộ trình học.'),
            ],
          ],
        ),
      ),
    );
  }
}

class _ProgressCard extends StatelessWidget {
  const _ProgressCard({
    required this.progress,
    required this.timeZone,
    required this.onTapReport,
  });

  final ProgressDto progress;
  final String timeZone;
  final ValueChanged<String> onTapReport;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (progress.pathCompletion != null)
          Card(
            child: ListTile(
              leading: const Icon(Icons.trending_up),
              title: const Text('Hoàn thành lộ trình'),
              trailing: Text('${progress.pathCompletion}%'),
            ),
          ),
        if (progress.recentReports.isEmpty)
          const Card(
            child: Padding(
              padding: EdgeInsets.all(16),
              child: Text('Chưa có phiếu đánh giá buổi học nào.'),
            ),
          )
        else
          for (final report in progress.recentReports)
            Card(
              child: ListTile(
                title: Text(
                  'Kết thúc buổi: ${DateTimeUtils.formatDateTime(report.sessionEndsAt, timeZone: timeZone)}',
                ),
                subtitle: Text(
                  report.comment ?? 'Chạm để xem chi tiết phiếu đánh giá',
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                ),
                trailing: const Icon(Icons.chevron_right),
                onTap: () => onTapReport(report.sessionId),
              ),
            ),
        if (progress.testResults.isNotEmpty) ...[
          const SizedBox(height: 8),
          for (final test in progress.testResults)
            Card(
              child: ListTile(
                leading: const Icon(Icons.quiz_outlined),
                title: Text(test.title),
                subtitle: Text(
                  'Nộp lúc ${DateTimeUtils.formatDateTime(test.submittedAt, timeZone: timeZone)}'
                  '${test.late ? ' (Trễ hạn)' : ''}',
                ),
                trailing: test.score10 != null
                    ? Text('${test.score10}/10')
                    : null,
              ),
            ),
        ],
      ],
    );
  }
}

class _SessionReportSheet extends ConsumerWidget {
  const _SessionReportSheet({
    required this.sessionId,
    required this.timeZone,
  });

  final String sessionId;
  final String timeZone;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final reportAsync = ref.watch(sessionReportProvider(sessionId));

    return SafeArea(
      child: SingleChildScrollView(
        padding: const EdgeInsets.all(20),
        child: reportAsync.when(
          skipLoadingOnRefresh: false,
          loading: () => const SizedBox(
            height: 160,
            child: Center(child: CircularProgressIndicator()),
          ),
          error: (err, _) => Padding(
            padding: const EdgeInsets.symmetric(vertical: 16),
            child: Row(
              children: [
                Expanded(child: Text(apiErrorMessage(err))),
                TextButton(
                  onPressed: reportAsync.isLoading
                      ? null
                      : () => ref.invalidate(sessionReportProvider(sessionId)),
                  child: const Text('Thử lại'),
                ),
              ],
            ),
          ),
          data: (report) => report == null
              ? const Padding(
                  padding: EdgeInsets.symmetric(vertical: 16),
                  child: Text(
                    'Phiên đăng nhập đã thay đổi. Vui lòng đóng màn hình này.',
                  ),
                )
              : _ReportDetailBody(
                  report: report,
                  timeZone: timeZone,
                ),
        ),
      ),
    );
  }
}

class _ReportDetailBody extends StatelessWidget {
  const _ReportDetailBody({required this.report, required this.timeZone});

  final SessionReportDto report;
  final String timeZone;

  @override
  Widget build(BuildContext context) {
    final scores = report.scores;
    return Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            Expanded(
              child: Text(
                'Phiếu đánh giá buổi học',
                style: Theme.of(context).textTheme.titleLarge,
              ),
            ),
            LearningStatusBadge(status: report.status),
          ],
        ),
        const SizedBox(height: 8),
        Text(
          'Kết thúc buổi: '
          '${DateTimeUtils.formatDateTime(report.sessionEndsAt, timeZone: timeZone)}',
        ),
        if (scores != null) ...[
          const SizedBox(height: 12),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              if (scores.listening != null)
                Chip(label: Text('Nghe: ${scores.listening}/5')),
              if (scores.speaking != null)
                Chip(label: Text('Nói: ${scores.speaking}/5')),
              if (scores.reading != null)
                Chip(label: Text('Đọc: ${scores.reading}/5')),
              if (scores.writing != null)
                Chip(label: Text('Viết: ${scores.writing}/5')),
              if (scores.grammarVocab != null)
                Chip(label: Text('NP & TV: ${scores.grammarVocab}/5')),
            ],
          ),
        ],
        if (report.comment != null && report.comment!.isNotEmpty) ...[
          const SizedBox(height: 12),
          Text('Nhận xét: ${report.comment}'),
        ],
        if (report.closeReason != null && report.closeReason!.isNotEmpty) ...[
          const SizedBox(height: 8),
          Text('Lý do đóng: ${report.closeReason}'),
        ],
      ],
    );
  }
}
