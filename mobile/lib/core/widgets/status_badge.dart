import 'package:material_ui/material_ui.dart';

enum StatusTone { neutral, success, warning, danger, info }

class StatusMeta {
  const StatusMeta(this.label, this.tone);

  final String label;
  final StatusTone tone;
}

/// Nhãn trạng thái tiếng Việt cho mọi enum trạng thái của API, đồng bộ với
/// `frontend/src/components/StatusBadge.tsx`.
const Map<String, StatusMeta> kStatusLabels = {
  // yêu cầu dữ liệu cá nhân
  'RECEIVED': StatusMeta('Chờ xử lý', StatusTone.warning),
  'DONE': StatusMeta('Đã xử lý', StatusTone.success),
  'REJECTED': StatusMeta('Từ chối', StatusTone.danger),
  // tài khoản
  'AWAITING_GUARDIAN_CONSENT': StatusMeta(
    'Chờ đồng ý người giám hộ',
    StatusTone.warning,
  ),
  'PENDING_EMAIL_VERIFICATION': StatusMeta(
    'Chờ xác thực email',
    StatusTone.warning,
  ),
  'INVITED': StatusMeta('Đã mời', StatusTone.info),
  'ACTIVE': StatusMeta('Đang dùng', StatusTone.success),
  'INACTIVE': StatusMeta('Ngừng kích hoạt', StatusTone.neutral),
  // ghi danh
  'PENDING_PAYMENT': StatusMeta('Chờ thanh toán', StatusTone.warning),
  'EXHAUSTED': StatusMeta('Hết buổi', StatusTone.neutral),
  'EXPIRED': StatusMeta('Hết hạn', StatusTone.danger),
  'CANCELLED': StatusMeta('Đã hủy', StatusTone.neutral),
  // buổi học
  'BOOKED': StatusMeta('Đã đặt', StatusTone.info),
  'COMPLETED': StatusMeta('Hoàn thành', StatusTone.success),
  'STUDENT_NO_SHOW': StatusMeta('Học viên vắng', StatusTone.danger),
  'TEACHER_ABSENT': StatusMeta('Giáo viên vắng/hủy', StatusTone.warning),
  'CANCELLED_ON_TIME': StatusMeta('Hủy đúng hạn', StatusTone.neutral),
  'CANCELLED_LATE': StatusMeta('Hủy muộn', StatusTone.danger),
  'CANCELLED_SYSTEM': StatusMeta('Hủy hệ thống', StatusTone.neutral),
  'INTERRUPTED': StatusMeta('Gián đoạn', StatusTone.warning),
  // bài tập
  'PENDING': StatusMeta('Chưa nộp', StatusTone.neutral),
  'SUBMITTED': StatusMeta('Đã nộp', StatusTone.info),
  'GRADED': StatusMeta('Đã chấm', StatusTone.success),
};

String statusLabel(String status) => kStatusLabels[status]?.label ?? status;

StatusTone statusTone(String status) =>
    kStatusLabels[status]?.tone ?? StatusTone.neutral;

/// Badge hiển thị trạng thái tiếng Việt dùng bảng màu tương đương Tailwind FE.
class StatusBadge extends StatelessWidget {
  const StatusBadge({required this.status, super.key});

  final String status;

  static (Color background, Color foreground) _palette(StatusTone tone) {
    return switch (tone) {
      // slate-100 / slate-700
      StatusTone.neutral => (const Color(0xFFF1F5F9), const Color(0xFF334155)),
      // emerald-100 / emerald-800
      StatusTone.success => (const Color(0xFFD1FAE5), const Color(0xFF065F46)),
      // amber-100 / amber-800
      StatusTone.warning => (const Color(0xFFFEF3C7), const Color(0xFF92400E)),
      // red-100 / red-800
      StatusTone.danger => (const Color(0xFFFEE2E2), const Color(0xFF991B1B)),
      // blue-100 / blue-800
      StatusTone.info => (const Color(0xFFDBEAFE), const Color(0xFF1E40AF)),
    };
  }

  @override
  Widget build(BuildContext context) {
    final meta =
        kStatusLabels[status] ?? StatusMeta(status, StatusTone.neutral);
    final (bg, fg) = _palette(meta.tone);
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 3),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        meta.label,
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
