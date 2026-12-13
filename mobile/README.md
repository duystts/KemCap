# KemCap Mobile (Flutter)

Ứng dụng di động cho **Học viên (Student)** và **Giáo viên (Teacher)** của nền tảng KemCap, kết nối trực tiếp tới Backend Spring Boot (`/api/v1`).

## Yêu cầu môi trường
- Flutter 3.x (hiện khởi tạo trên Flutter 3.50.1 / Dart 3.14.0)
- Backend đang chạy ở local (`http://localhost:8080/api/v1`) cùng dữ liệu demo (`local,demo-seed`)

## Chạy ứng dụng

```bash
cd mobile
flutter pub get

# Android Emulator (mặc định gọi http://10.0.2.2:8080/api/v1)
flutter run

# Thiết bị thật trong cùng mạng Wi-Fi (thay bằng IP LAN của máy chạy backend)
flutter run --dart-define=API_BASE_URL=http://192.168.1.10:8080/api/v1
```

Tài khoản demo (mật khẩu `Demo@1234`, có nút điền nhanh ở chế độ debug):
- Học viên: `student1@demo.local`
- Giáo viên: `teacher1@demo.local`

## Kiểm thử & phân tích tĩnh

```bash
cd mobile
flutter analyze
flutter test
```

## Cấu trúc thư mục (`lib/`)

```text
lib/
├── main.dart
├── app.dart
├── core/
│   ├── config/env.dart               # Cấu hình API_BASE_URL (--dart-define)
│   ├── network/api_client.dart       # Dio + JWT Bearer + tự động refresh token
│   ├── router/app_router.dart        # GoRouter + phân luồng theo vai trò
│   ├── storage/token_storage.dart    # FlutterSecureStorage
│   └── theme/app_theme.dart          # Material 3 Light/Dark theme
└── features/
    ├── auth/                         # Đăng nhập, mô hình UserSummary, AuthNotifier
    ├── student/                      # Shell 5 tab cho Học viên
    └── teacher/                      # Shell 5 tab cho Giáo viên
```
