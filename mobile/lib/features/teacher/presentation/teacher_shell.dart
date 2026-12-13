import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../auth/providers/auth_provider.dart';

class TeacherShell extends ConsumerStatefulWidget {
  const TeacherShell({super.key});

  @override
  ConsumerState<TeacherShell> createState() => _TeacherShellState();
}

class _TeacherShellState extends ConsumerState<TeacherShell> {
  int _selectedIndex = 0;

  static const _tabs = [
    _TabMeta(
      title: 'Lịch dạy',
      icon: Icons.today_outlined,
      activeIcon: Icons.today,
      description: 'Danh sách buổi dạy sắp tới, vào phòng LiveKit và chấm hoàn thành buổi.',
    ),
    _TabMeta(
      title: 'Lịch rảnh',
      icon: Icons.event_available_outlined,
      activeIcon: Icons.event_available,
      description: 'Thiết lập và cập nhật khung giờ rảnh để học viên đặt lịch.',
    ),
    _TabMeta(
      title: 'Học viên',
      icon: Icons.groups_outlined,
      activeIcon: Icons.groups,
      description: 'Danh sách học viên được phân công, nộp phiếu đánh giá và giao bài tập.',
    ),
    _TabMeta(
      title: 'Thông báo',
      icon: Icons.notifications_outlined,
      activeIcon: Icons.notifications,
      description: 'Lịch đặt mới, yêu cầu đổi/hủy lịch và nhắc nộp phiếu đánh giá.',
    ),
    _TabMeta(
      title: 'Hồ sơ',
      icon: Icons.person_outline,
      activeIcon: Icons.person,
      description: 'Thông tin giáo viên, thống kê buổi đã dạy và đăng xuất.',
    ),
  ];

  @override
  Widget build(BuildContext context) {
    final user = ref.watch(authProvider).user;
    final current = _tabs[_selectedIndex];

    return Scaffold(
      appBar: AppBar(
        title: Text(current.title),
        actions: [
          IconButton(
            tooltip: 'Đăng xuất',
            icon: const Icon(Icons.logout),
            onPressed: () => ref.read(authProvider.notifier).logout(),
          ),
        ],
      ),
      body: Padding(
        padding: const EdgeInsets.all(20),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Card(
              child: ListTile(
                leading: CircleAvatar(
                  child: Text(
                    (user?.fullName.isNotEmpty ?? false)
                        ? user!.fullName[0].toUpperCase()
                        : 'T',
                  ),
                ),
                title: Text(user?.fullName ?? 'Giáo viên'),
                subtitle: Text('${user?.role.displayName ?? ''} • ${user?.email ?? ''}'),
              ),
            ),
            const SizedBox(height: 16),
            Expanded(
              child: Center(
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(
                      current.activeIcon,
                      size: 48,
                      color: Theme.of(context).colorScheme.primary,
                    ),
                    const SizedBox(height: 12),
                    Text(
                      current.title,
                      style: Theme.of(context).textTheme.titleLarge,
                    ),
                    const SizedBox(height: 8),
                    Text(
                      current.description,
                      textAlign: TextAlign.center,
                      style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                        color: Theme.of(context).colorScheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ],
        ),
      ),
      bottomNavigationBar: NavigationBar(
        selectedIndex: _selectedIndex,
        onDestinationSelected: (i) => setState(() => _selectedIndex = i),
        destinations: [
          for (final t in _tabs)
            NavigationDestination(
              icon: Icon(t.icon),
              selectedIcon: Icon(t.activeIcon),
              label: t.title,
            ),
        ],
      ),
    );
  }
}

class _TabMeta {
  const _TabMeta({
    required this.title,
    required this.icon,
    required this.activeIcon,
    required this.description,
  });

  final String title;
  final IconData icon;
  final IconData activeIcon;
  final String description;
}
