/// Phòng học mở trước giờ học 10 phút (khớp `JoinService` backend & `countdown.ts` FE).
const Duration kRoomOpensBefore = Duration(minutes: 10);

/// Đã tới giờ mở mà máy chủ chưa cho vào (lệch đồng hồ máy): thử lại sau mỗi khoảng này.
const Duration kWaitingRoomRetryInterval = Duration(seconds: 10);

/// Thời điểm UTC phòng học bắt đầu mở cửa.
DateTime roomOpensAt(DateTime startsAt) {
  return startsAt.toUtc().subtract(kRoomOpensBefore);
}

String _pad2(int n) => n.toString().padLeft(2, '0');

/// Định dạng đếm ngược tới lúc mở phòng (CRS-002):
/// `"1 ngày 03 giờ 20 phút"`, `"02 giờ 15 phút"`, `"05 phút 30 giây"`.
/// Hết giờ (`<= 0`) trả chuỗi rỗng.
String formatCountdown(Duration remaining) {
  final ms = remaining.inMilliseconds;
  if (ms <= 0) return '';
  final totalSeconds = (ms / 1000).ceil();
  final days = totalSeconds ~/ 86400;
  final hours = (totalSeconds % 86400) ~/ 3600;
  final minutes = (totalSeconds % 3600) ~/ 60;
  final seconds = totalSeconds % 60;
  if (days > 0) return '$days ngày ${_pad2(hours)} giờ ${_pad2(minutes)} phút';
  if (hours > 0) return '${_pad2(hours)} giờ ${_pad2(minutes)} phút';
  return '${_pad2(minutes)} phút ${_pad2(seconds)} giây';
}
