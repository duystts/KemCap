import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/app.dart';
import 'package:kemcap_mobile/features/auth/providers/auth_provider.dart';

class _UnauthenticatedAuthNotifier extends AuthNotifier {
  @override
  AuthState build() => const AuthState(isInitialized: true);
}

void main() {
  testWidgets('Hiển thị màn hình đăng nhập khi chưa có phiên', (tester) async {
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          authProvider.overrideWith(_UnauthenticatedAuthNotifier.new),
        ],
        child: const KemCapApp(),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('KemCap'), findsOneWidget);
    expect(find.text('Đăng nhập'), findsOneWidget);
    expect(find.byType(TextFormField), findsNWidgets(2));
    expect(find.byType(ActionChip), findsNothing);
    expect(find.textContaining('Tài khoản demo'), findsNothing);
    expect(find.textContaining('Demo@1234'), findsNothing);
    expect(find.textContaining('demo.local'), findsNothing);
    expect(find.textContaining('API:'), findsNothing);
    expect(find.textContaining('http://'), findsNothing);
  });
}
