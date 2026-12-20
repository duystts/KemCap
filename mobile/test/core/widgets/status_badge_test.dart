import 'package:material_ui/material_ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/core/widgets/status_badge.dart';

void main() {
  test('statusLabel khớp toàn bộ 23 nhãn FE (bao gồm EXHAUSTED)', () {
    expect(statusLabel('EXHAUSTED'), 'Hết buổi');
    expect(statusLabel('PENDING_PAYMENT'), 'Chờ thanh toán');
    expect(statusLabel('ACTIVE'), 'Đang dùng');
    expect(statusLabel('BOOKED'), 'Đã đặt');
    expect(statusLabel('COMPLETED'), 'Hoàn thành');
    expect(statusLabel('SUBMITTED'), 'Đã nộp');
    expect(statusLabel('GRADED'), 'Đã chấm');
    expect(statusLabel('UNKNOWN_CODE'), 'UNKNOWN_CODE');
    expect(kStatusLabels.length, 23);
  });

  testWidgets('StatusBadge render đúng nhãn tiếng Việt', (tester) async {
    await tester.pumpWidget(
      const MaterialApp(
        home: Scaffold(
          body: StatusBadge(status: 'EXHAUSTED'),
        ),
      ),
    );

    expect(find.text('Hết buổi'), findsOneWidget);
  });
}
