import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import '../../features/auth/models/user_summary.dart';
import '../../features/auth/presentation/login_screen.dart';
import '../../features/auth/presentation/policy_consent_screen.dart';
import '../../features/auth/providers/auth_provider.dart';
import '../../features/classroom/presentation/classroom_screen.dart';
import '../../features/learning/presentation/student_learning_tab.dart';
import '../../features/notifications/presentation/notifications_tab.dart';
import '../../features/profile/presentation/profile_tab.dart';
import '../../features/scheduling/presentation/student_home_tab.dart';
import '../../features/scheduling/presentation/student_schedule_tab.dart';
import '../../features/scheduling/presentation/teacher_availability_tab.dart';
import '../../features/scheduling/presentation/teacher_schedule_tab.dart';
import '../../features/student/presentation/student_shell.dart';
import '../../features/teacher/presentation/teacher_shell.dart';

/// Danh sách đường dẫn học viên tiềm năng được phép mở (khớp `RequireRole.tsx`).
const Set<String> kProspectAllowedSegments = {
  'welcome',
  'placement',
  'attempts',
  'offerings',
  'consultation',
  'tests',
  'packages',
  'notifications',
  'profile',
};

bool isProspectAllowedPath(String path) {
  if (path.startsWith('/sessions')) return false;
  if (!path.startsWith('/student')) return true;
  final trimmed = path.replaceFirst(RegExp(r'^/student/?'), '');
  if (trimmed.isEmpty) return false;
  final first = trimmed.split('/').first;
  return kProspectAllowedSegments.contains(first);
}

class _AuthRouterRefresh extends ChangeNotifier {
  _AuthRouterRefresh(Ref ref) {
    ref.listen<AuthState>(authProvider, (_, _) => notifyListeners());
  }
}

final appRouterProvider = Provider<GoRouter>((ref) {
  final refresh = _AuthRouterRefresh(ref);
  ref.onDispose(refresh.dispose);

  return GoRouter(
    initialLocation: '/splash',
    refreshListenable: refresh,
    redirect: (context, state) {
      final auth = ref.read(authProvider);
      final path = state.uri.path;

      if (!auth.isInitialized) {
        return path == '/splash' ? null : '/splash';
      }

      if (!auth.isAuthenticated) {
        return path == '/login' ? null : '/login';
      }

      if (auth.isConsentRequired) {
        return path == '/consent' ? null : '/consent';
      }

      final isTeacher = auth.user!.role == UserRole.teacher;
      final defaultHome = isTeacher
          ? '/teacher/schedule'
          : (auth.isProspect ? '/student/welcome' : '/student/home');

      if (path == '/splash' || path == '/login' || path == '/consent') {
        return defaultHome;
      }

      if (isTeacher && (path.startsWith('/student') || path == '/teacher')) {
        return '/teacher/schedule';
      }
      if (!isTeacher && path.startsWith('/teacher')) {
        return defaultHome;
      }
      if (!isTeacher && path == '/student') {
        return defaultHome;
      }
      if (!isTeacher && auth.isProspect && !isProspectAllowedPath(path)) {
        return '/student/welcome';
      }
      return null;
    },
    routes: [
      GoRoute(
        path: '/splash',
        builder: (context, state) =>
            const Scaffold(body: Center(child: CircularProgressIndicator())),
      ),
      GoRoute(path: '/login', builder: (context, state) => const LoginScreen()),
      GoRoute(
        path: '/consent',
        builder: (context, state) => const PolicyConsentScreen(),
      ),
      GoRoute(
        path: '/student/welcome',
        builder: (context, state) => const ProspectWelcomeScreen(),
      ),
      GoRoute(
        path: '/sessions/:id/classroom',
        builder: (context, state) =>
            ClassroomScreen(sessionId: state.pathParameters['id']!),
      ),
      StatefulShellRoute.indexedStack(
        builder: (context, state, navigationShell) =>
            StudentShell(navigationShell: navigationShell),
        branches: [
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: '/student/home',
                builder: (context, state) => StudentHomeTab(
                  onSessionTap: (session) =>
                      context.push('/sessions/${session.id}/classroom'),
                ),
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: '/student/schedule',
                builder: (context, state) => StudentScheduleTab(
                  onJoinTap: (session) =>
                      context.push('/sessions/${session.id}/classroom'),
                ),
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: '/student/learning-path',
                builder: (context, state) => const StudentLearningTab(),
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: '/student/notifications',
                builder: (context, state) => const NotificationsTab(),
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: '/student/profile',
                builder: (context, state) => const ProfileTab(),
              ),
            ],
          ),
        ],
      ),
      StatefulShellRoute.indexedStack(
        builder: (context, state, navigationShell) =>
            TeacherShell(navigationShell: navigationShell),
        branches: [
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: '/teacher/schedule',
                builder: (context, state) => TeacherScheduleTab(
                  onJoinTap: (session) =>
                      context.push('/sessions/${session.id}/classroom'),
                ),
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: '/teacher/availability',
                builder: (context, state) => const TeacherAvailabilityTab(),
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: '/teacher/students',
                builder: (context, state) => const TeacherTabPlaceholder(
                  title: 'Học viên',
                  icon: Icons.groups,
                  description: 'Danh sách học viên được phân công, nộp phiếu đánh giá và giao bài tập.',
                ),
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: '/teacher/notifications',
                builder: (context, state) => const NotificationsTab(),
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: '/teacher/profile',
                builder: (context, state) => const ProfileTab(),
              ),
            ],
          ),
        ],
      ),
    ],
  );
});
