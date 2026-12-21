import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/core/network/api_error.dart';

void main() {
  final req = RequestOptions(path: '/test');

  test('kErrorMessages chứa đầy đủ 48 mã lỗi khớp FE & backend ErrorCode', () {
    // 46 mã từ ErrorCode.java + INTERNAL_ERROR (FE) + NETWORK_ERROR (mobile)
    expect(kErrorMessages.length, 48);
    expect(kErrorMessages['ROOM_NOT_OPEN'], isNotNull);
    expect(kErrorMessages['SLOT_TAKEN'], isNotNull);
    expect(kErrorMessages['RATE_LIMITED'], isNotNull);
    expect(kErrorMessages['PATH_DRAFT_EMPTY'], isNotNull);
    expect(kErrorMessages['INTERNAL_ERROR'], isNotNull);
    expect(kErrorMessages['NETWORK_ERROR'], isNotNull);
  });

  test('phân tích RFC 9457, extra details và header Retry-After cho 429', () {
    final err = DioException.badResponse(
      statusCode: 429,
      requestOptions: req,
      response: Response(
        requestOptions: req,
        statusCode: 429,
        headers: Headers.fromMap({
          'Retry-After': ['45'],
        }),
        data: {
          'code': 'RATE_LIMITED',
          'detail': 'Conflict',
          'sessions': ['s1', 's2'],
        },
      ),
    );

    final apiError = ApiError.fromDioException(err);
    expect(apiError.status, 429);
    expect(apiError.code, 'RATE_LIMITED');
    expect(apiError.retryAfterSeconds, 45);
    expect(apiError.details['sessions'], ['s1', 's2']);
    expect(apiError.displayMessage, kErrorMessages['RATE_LIMITED']);
  });

  test('ưu tiên thông điệp field error đầu tiên', () {
    final err = DioException.badResponse(
      statusCode: 400,
      requestOptions: req,
      response: Response(
        requestOptions: req,
        statusCode: 400,
        data: {
          'code': 'VALIDATION_FAILED',
          'detail': 'Bad Request',
          'errors': [
            {'field': 'email', 'message': 'Email không hợp lệ'},
          ],
        },
      ),
    );

    final apiError = ApiError.fromDioException(err);
    expect(apiError.errors, hasLength(1));
    expect(apiError.displayMessage, 'Email không hợp lệ (email)');
  });

  test('lỗi mạng trả ApiError NETWORK_ERROR với isNetworkError = true', () {
    final err = DioException.connectionError(
      requestOptions: req,
      reason: 'Connection refused',
    );

    final apiError = ApiError.fromDioException(err);
    expect(apiError.isNetworkError, isTrue);
    expect(apiError.status, 0);
    expect(apiError.code, 'NETWORK_ERROR');
    expect(apiErrorMessage(err), 'Không thể kết nối máy chủ.');
  });
}
