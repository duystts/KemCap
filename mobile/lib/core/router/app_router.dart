import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import '../../features/auth/models/user_summary.dart';
import '../../features/auth/presentation/login_screen.dart';
import '../../features/auth/presentation/policy_consent_screen.dart';
import '../../features/auth/providers/auth_provider.dart';
import '../../features/classroom/presentation/classroom_screen.dart';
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
                builder: (context, state) => const StudentTabPlaceholder(
                  title: 'Trang chủ',
                  icon: Icons.home,
                  description:
                      'Buổi học sắp tới, số buổi còn lại và truy cập nhanh phòng học.',
                ),
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: '/student/schedule',
                builder: (context, state) => const StudentTabPlaceholder(
                  title: 'Lịch học',
                  icon: Icons.calendar_month,
                  description:
                      'Đặt lịch mới theo lịch rảnh giáo viên, hủy/đổi lịch và vào lớp.',
                ),
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: '/student/learning-path',
                builder: (context, state) => const StudentTabPlaceholder(
                  title: 'Lộ trình',
                  icon: Icons.route,
                  description:
                      'Lộ trình cá nhân hóa, phiếu đánh giá sau buổi học và bài tập.',
                ),
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: '/student/notifications',
                builder: (context, state) => const StudentTabPlaceholder(
                  title: 'Thông báo',
                  icon: Icons.notifications,
                  description:
                      'Nhắc lịch học, phản hồi của giáo viên và cập nhật gói học.',
                ),
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: '/student/profile',
                builder: (context, state) => const StudentTabPlaceholder(
                  title: 'Hồ sơ',
                  icon: Icons.person,
                  description:
                      'Thông tin cá nhân, múi giờ, gói học và đăng xuất.',
                ),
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
                builder: (context, state) => const TeacherTabPlaceholder(
                  title: 'Lịch dạy',
                  icon: Icons.today,
                  description:
                      'Danh sách buổi dạy sắp tới, vào phòng LiveKit và chấm hoàn thành buổi.',
                ),
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: '/teacher/availability',
                builder: (context, state) => const TeacherTabPlaceholder(
                  title: 'Lịch rảnh',
                  icon: Icons.event_available,
                  description:
                      'Thiết lập và cập nhật khung giờ rảnh để học viên đặt lịch.',
                ),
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
                  description:
                      'Danh sách học viên được phân công, nộp phiếu đánh giá và giao bài tập.',
                ),
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: '/teacher/notifications',
                builder: (context, state) => const TeacherTabPlaceholder(
                  title: 'Thông báo',
                  icon: Icons.notifications,
                  description:
                      'Lịch đặt mới, yêu cầu đổi/hủy lịch và nhắc nộp phiếu đánh giá.',
                ),
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: '/teacher/profile',
                builder: (context, state) => const TeacherTabPlaceholder(
                  title: 'Hồ sơ',
                  icon: Icons.person,
                  description:
                      'Thông tin giáo viên, thống kê buổi đã dạy và đăng xuất.',
                ),
              ),
            ],
          ),
        ],
      ),
    ],
  );
});
