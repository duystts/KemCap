import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../features/auth/models/user_summary.dart';
import '../../features/auth/presentation/login_screen.dart';
import '../../features/auth/providers/auth_provider.dart';
import '../../features/student/presentation/student_shell.dart';
import '../../features/teacher/presentation/teacher_shell.dart';

final appRouterProvider = Provider<GoRouter>((ref) {
  final auth = ref.watch(authProvider);

  return GoRouter(
    initialLocation: '/splash',
    redirect: (context, state) {
      final path = state.uri.path;
      if (!auth.isInitialized) {
        return path == '/splash' ? null : '/splash';
      }

      if (!auth.isAuthenticated) {
        return path == '/login' ? null : '/login';
      }

      final homePath = auth.user!.role == UserRole.teacher
          ? '/teacher'
          : '/student';

      if (path == '/splash' || path == '/login') {
        return homePath;
      }
      if (auth.user!.role == UserRole.teacher && path.startsWith('/student')) {
        return '/teacher';
      }
      if (auth.user!.role != UserRole.teacher && path.startsWith('/teacher')) {
        return '/student';
      }
      return null;
    },
    routes: [
      GoRoute(
        path: '/splash',
        builder: (context, state) => const Scaffold(
          body: Center(child: CircularProgressIndicator()),
        ),
      ),
      GoRoute(
        path: '/login',
        builder: (context, state) => const LoginScreen(),
      ),
      GoRoute(
        path: '/student',
        builder: (context, state) => const StudentShell(),
      ),
      GoRoute(
        path: '/teacher',
        builder: (context, state) => const TeacherShell(),
      ),
    ],
  );
});
