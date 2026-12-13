import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../auth/providers/auth_provider.dart';

class StudentShell extends ConsumerStatefulWidget {
  const StudentShell({super.key});

  @override
  ConsumerState<StudentShell> createState() => _StudentShellState();
}

class _StudentShellState extends ConsumerState<StudentShell> {
  int _selectedIndex = 0;

  static const _tabs = [
    _TabMeta(
      title: 'Trang chủ',
      icon: Icons.home_outlined,
      activeIcon: Icons.home,
      description: 'Buổi học sắp tới, số buổi còn lại và truy cập nhanh phòng học.',
    ),
    _TabMeta(
      title: 'Lịch học',
      icon: Icons.calendar_month_outlined,
      activeIcon: Icons.calendar_month,
      description: 'Đặt lịch mới theo lịch rảnh giáo viên, hủy/đổi lịch và vào lớp.',
    ),
    _TabMeta(
      title: 'Lộ trình',
      icon: Icons.route_outlined,
      activeIcon: Icons.route,
      description: 'Lộ trình cá nhân hóa, phiếu đánh giá sau buổi học và bài tập.',
    ),
    _TabMeta(
      title: 'Thông báo',
      icon: Icons.notifications_outlined,
      activeIcon: Icons.notifications,
      description: 'Nhắc lịch học, phản hồi của giáo viên và cập nhật gói học.',
    ),
    _TabMeta(
      title: 'Hồ sơ',
      icon: Icons.person_outline,
      activeIcon: Icons.person,
      description: 'Thông tin cá nhân, múi giờ, gói học và đăng xuất.',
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
                        : 'S',
                  ),
                ),
                title: Text(user?.fullName ?? 'Học viên'),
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
