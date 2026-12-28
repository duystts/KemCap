import 'package:material_ui/material_ui.dart';
import '../../../../core/widgets/status_badge.dart';

/// Bổ sung nhãn tiếng Việt cho các trạng thái đặc thù của domain `learning`
/// chưa có trong [kStatusLabels] dùng chung.
const Map<String, StatusMeta> kLearningStatusLabels = {
  'ARCHIVED': StatusMeta('Đã lưu trữ', StatusTone.neutral),
  'PLANNED': StatusMeta('Chưa bắt đầu', StatusTone.neutral),
  'IN_PROGRESS': StatusMeta('Đang học', StatusTone.info),
  'CLOSED': StatusMeta('Đã đóng', StatusTone.neutral),
};

/// Định dạng chuỗi `LocalDate` (`YYYY-MM-DD`) sang `dd/MM/yyyy` (không lệch múi giờ).
String formatLocalDate(String value) {
  final trimmed = value.trim();
  final parts = trimmed.split('-');
  if (parts.length == 3 &&
      parts[0].length == 4 &&
      parts[1].length == 2 &&
      parts[2].length == 2) {
    return '${parts[2]}/${parts[1]}/${parts[0]}';
  }
  return value;
}

/// Nhãn tiếng Việt cho loại đánh giá CEFR (`PLACEMENT` / `PERIODIC`).
String assessmentTypeLabel(String type) {
  return switch (type) {
    'PLACEMENT' => 'Đầu vào',
    'PERIODIC' => 'Định kỳ',
    _ => type,
  };
}

/// Badge trạng thái dùng trong domain `learning`, map bổ sung `ARCHIVED`,
/// `PLANNED`, `IN_PROGRESS`, `CLOSED` và fallback về [StatusBadge].
class LearningStatusBadge extends StatelessWidget {
  const LearningStatusBadge({required this.status, super.key});

  final String status;

  @override
  Widget build(BuildContext context) {
    final meta = kLearningStatusLabels[status];
    if (meta == null) {
      return StatusBadge(status: status);
    }
    return LearningPillBadge(label: meta.label, tone: meta.tone);
  }
}

/// Pill badge đồng bộ bảng màu với [StatusBadge] cho nhãn phụ (`Nộp muộn`, `Quá hạn`, ...).
class LearningPillBadge extends StatelessWidget {
  const LearningPillBadge({
    required this.label,
    required this.tone,
    super.key,
  });

  final String label;
  final StatusTone tone;

  static (Color background, Color foreground) _palette(StatusTone tone) {
    return switch (tone) {
      StatusTone.neutral => (const Color(0xFFF1F5F9), const Color(0xFF334155)),
      StatusTone.success => (const Color(0xFFD1FAE5), const Color(0xFF065F46)),
      StatusTone.warning => (const Color(0xFFFEF3C7), const Color(0xFF92400E)),
      StatusTone.danger => (const Color(0xFFFEE2E2), const Color(0xFF991B1B)),
      StatusTone.info => (const Color(0xFFDBEAFE), const Color(0xFF1E40AF)),
    };
  }

  @override
  Widget build(BuildContext context) {
    final (bg, fg) = _palette(tone);
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 3),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        label,
        maxLines: 1,
        softWrap: false,
        overflow: TextOverflow.ellipsis,
        style: TextStyle(
          color: fg,
          fontSize: 12,
          fontWeight: FontWeight.w500,
          height: 1.3,
        ),
      ),
    );
  }
}
