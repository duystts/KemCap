import 'package:flutter/foundation.dart';

/// Gợi ý ghi chú thanh toán khớp `PAYMENT_NOTE_HINT` trong `frontend/src/lib/api/billing.ts`.
const String paymentNoteHint =
    'Không ghi tên, số điện thoại hay thông tin cá nhân của học viên. Chỉ ghi mã giao dịch hoặc nơi thu.';

/// Phương thức thanh toán khớp `Payment.Method` (Backend) và `PAYMENT_METHOD_LABEL` (`billing.ts`).
enum PaymentMethod {
  bankTransfer,
  cash,
  other,
  unknown;

  static PaymentMethod fromApi(String raw) {
    switch (raw.toUpperCase()) {
      case 'BANK_TRANSFER':
        return PaymentMethod.bankTransfer;
      case 'CASH':
        return PaymentMethod.cash;
      case 'OTHER':
        return PaymentMethod.other;
      default:
        return PaymentMethod.unknown;
    }
  }

  String toApi() {
    switch (this) {
      case PaymentMethod.bankTransfer:
        return 'BANK_TRANSFER';
      case PaymentMethod.cash:
        return 'CASH';
      case PaymentMethod.other:
        return 'OTHER';
      case PaymentMethod.unknown:
        return 'UNKNOWN';
    }
  }

  String get label => paymentMethodLabels[this] ?? 'Khác';
}

/// Bảng nhãn phương thức thanh toán khớp 1-1 `PAYMENT_METHOD_LABEL` ở `billing.ts`.
const Map<PaymentMethod, String> paymentMethodLabels = {
  PaymentMethod.bankTransfer: 'Chuyển khoản',
  PaymentMethod.cash: 'Tiền mặt',
  PaymentMethod.other: 'Khác',
};

final RegExp _isoLocalDateRegex = RegExp(r'^\d{4}-\d{2}-\d{2}$');

/// Khoản thu / điều chỉnh trong sao kê ghi danh (`BillingController.PaymentDto`).
class PaymentItem {
  const PaymentItem({
    required this.id,
    required this.amountVnd,
    required this.paidAt,
    required this.method,
    required this.adjustment,
    this.note,
    required this.recordedBy,
    required this.recordedAt,
  });

  final String id;
  final int amountVnd;
  final String paidAt; // YYYY-MM-DD
  final PaymentMethod method;
  final bool adjustment;
  final String? note;
  final String recordedBy;
  final DateTime recordedAt;

  String get methodLabel => method.label;

  factory PaymentItem.fromJson(Map<String, dynamic> json) {
    final paidAt = _requireNonEmptyString(json, 'paidAt');
    if (!_isoLocalDateRegex.hasMatch(paidAt)) {
      throw FormatException('Expected YYYY-MM-DD for "paidAt", got "$paidAt"');
    }
    return PaymentItem(
      id: _requireNonEmptyString(json, 'id'),
      amountVnd: _requireInt(json, 'amountVnd'),
      paidAt: paidAt,
      method: PaymentMethod.fromApi(_requireNonEmptyString(json, 'method')),
      adjustment: _requireBool(json, 'adjustment'),
      note: _optionalString(json, 'note'),
      recordedBy: _requireNonEmptyString(json, 'recordedBy'),
      recordedAt: _requireUtcDateTime(json, 'recordedAt'),
    );
  }

  Map<String, dynamic> toJson() => {
    'id': id,
    'amountVnd': amountVnd,
    'paidAt': paidAt,
    'method': method.toApi(),
    'adjustment': adjustment,
    if (note != null) 'note': note,
    'recordedBy': recordedBy,
    'recordedAt': recordedAt.toUtc().toIso8601String(),
  };

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is PaymentItem &&
          id == other.id &&
          amountVnd == other.amountVnd &&
          paidAt == other.paidAt &&
          method == other.method &&
          adjustment == other.adjustment &&
          note == other.note &&
          recordedBy == other.recordedBy &&
          recordedAt == other.recordedAt;

  @override
  int get hashCode => Object.hash(
    id,
    amountVnd,
    paidAt,
    method,
    adjustment,
    note,
    recordedBy,
    recordedAt,
  );
}

/// Sao kê thanh toán & công nợ từ `GET /api/v1/enrollments/{id}/payments` (object bọc, KHÔNG phải List).
class StatementDto {
  StatementDto({
    required this.enrollmentId,
    required this.amountDueVnd,
    required this.amountPaidVnd,
    required this.debtVnd,
    required List<PaymentItem> payments,
  }) : payments = List.unmodifiable(payments);

  final String enrollmentId;
  final int amountDueVnd;
  final int amountPaidVnd;
  final int debtVnd;
  final List<PaymentItem> payments;

  bool get hasDebt => debtVnd > 0;

  /// Parse fail-closed từ payload `Dio` (`response.data`), chặn lỗi truyền nhầm `List`.
  factory StatementDto.parse(Object? raw) {
    if (raw is Map<String, dynamic>) {
      return StatementDto.fromJson(raw);
    }
    throw FormatException(
      'Expected JSON object for StatementDto, got ${raw.runtimeType}',
    );
  }

  factory StatementDto.fromJson(Map<String, dynamic> json) {
    final rawPayments = _requireList(json, 'payments');
    return StatementDto(
      enrollmentId: _requireNonEmptyString(json, 'enrollmentId'),
      amountDueVnd: _requireInt(json, 'amountDueVnd'),
      amountPaidVnd: _requireInt(json, 'amountPaidVnd'),
      debtVnd: _requireInt(json, 'debtVnd'),
      payments: rawPayments
          .map((e) => PaymentItem.fromJson(_requireMap(e, 'payments[]')))
          .toList(),
    );
  }

  Map<String, dynamic> toJson() => {
    'enrollmentId': enrollmentId,
    'amountDueVnd': amountDueVnd,
    'amountPaidVnd': amountPaidVnd,
    'debtVnd': debtVnd,
    'payments': payments.map((e) => e.toJson()).toList(),
  };

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is StatementDto &&
          enrollmentId == other.enrollmentId &&
          amountDueVnd == other.amountDueVnd &&
          amountPaidVnd == other.amountPaidVnd &&
          debtVnd == other.debtVnd &&
          listEquals(payments, other.payments);

  @override
  int get hashCode => Object.hash(
    enrollmentId,
    amountDueVnd,
    amountPaidVnd,
    debtVnd,
    Object.hashAll(payments),
  );
}

String _requireNonEmptyString(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is String && value.isNotEmpty) return value;
  throw FormatException(
    'Expected non-empty String for "$key", got ${value.runtimeType}',
  );
}

String? _optionalString(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value == null) return null;
  if (value is String) return value;
  throw FormatException(
    'Expected String? for "$key", got ${value.runtimeType}',
  );
}

int _requireInt(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is int) return value;
  throw FormatException('Expected int for "$key", got ${value.runtimeType}');
}

bool _requireBool(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is bool) return value;
  throw FormatException('Expected bool for "$key", got ${value.runtimeType}');
}

DateTime _requireUtcDateTime(Map<String, dynamic> json, String key) {
  final raw = _requireNonEmptyString(json, key);
  final parsed = DateTime.tryParse(raw);
  if (parsed != null) return parsed.toUtc();
  throw FormatException('Invalid ISO-8601 timestamp for "$key": "$raw"');
}

List<dynamic> _requireList(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is List<dynamic>) return value;
  throw FormatException('Expected List for "$key", got ${value.runtimeType}');
}

Map<String, dynamic> _requireMap(Object? value, String context) {
  if (value is Map<String, dynamic>) return value;
  throw FormatException(
    'Expected JSON object for "$context", got ${value.runtimeType}',
  );
}
