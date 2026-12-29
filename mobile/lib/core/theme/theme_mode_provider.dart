import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:material_ui/material_ui.dart';

const String _themeModeKey = 'kemcap_theme_mode';
const FlutterSecureStorage _storage = FlutterSecureStorage();

/// Chế độ đã lưu, đọc trước `runApp` trong `main.dart` để tránh chớp màn hình.
final initialThemeModeProvider = Provider<ThemeMode>((ref) => ThemeMode.system);

final themeModeProvider = NotifierProvider<ThemeModeNotifier, ThemeMode>(
  ThemeModeNotifier.new,
);

class ThemeModeNotifier extends Notifier<ThemeMode> {
  @override
  ThemeMode build() => ref.watch(initialThemeModeProvider);

  /// Giữ lựa chọn cả sau khi đăng xuất (`TokenStorage.clear()` chỉ xóa khóa phiên).
  static Future<ThemeMode> readSaved() async {
    try {
      final saved = await _storage.read(key: _themeModeKey);
      return ThemeMode.values.firstWhere(
        (m) => m.name == saved,
        orElse: () => ThemeMode.system,
      );
    } catch (_) {
      return ThemeMode.system;
    }
  }

  Future<void> setMode(ThemeMode mode) async {
    state = mode;
    try {
      await _storage.write(key: _themeModeKey, value: mode.name);
    } catch (_) {
      // Không lưu được thì vẫn áp dụng cho phiên hiện tại.
    }
  }
}
