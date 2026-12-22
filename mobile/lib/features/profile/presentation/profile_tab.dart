import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:intl/intl.dart';
import 'package:material_ui/material_ui.dart';

import '../../../core/network/api_error.dart';
import '../../../core/theme/theme_mode_provider.dart';
import '../../../core/widgets/status_badge.dart';
import '../../auth/models/user_summary.dart';
import '../../auth/providers/auth_provider.dart';
import '../../scheduling/models/enrollment_dto.dart';
import '../data/profile_repository.dart';
import '../models/profile_models.dart';

final _myTeacherProvider = FutureProvider.autoDispose<AssignedTeacherDto?>(
  (ref) => ref.watch(profileRepositoryProvider).fetchMyTeacher(),
);
final _myEnrollmentsProvider = FutureProvider.autoDispose
    .family<List<EnrollmentDto>, String>(
      (ref, id) => ref.watch(profileRepositoryProvider).fetchMyEnrollments(id),
    );
final _statementProvider = FutureProvider.autoDispose
    .family<StatementDto, String>(
      (ref, id) => ref.watch(profileRepositoryProvider).fetchStatement(id),
    );
final _teacherProfileProvider = FutureProvider.autoDispose
    .family<TeacherProfileDto, String>(
      (ref, id) => ref.watch(profileRepositoryProvider).fetchTeacherProfile(id),
    );

final NumberFormat _vnd = NumberFormat.currency(
  locale: 'vi_VN',
  symbol: '₫',
  decimalDigits: 0,
);

/// Hồ sơ dùng chung cho Học viên và Giáo viên.
class ProfileTab extends ConsumerWidget {
  const ProfileTab({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final user = ref.watch(authProvider).user;
    if (user == null) {
      return const Scaffold(body: Center(child: CircularProgressIndicator()));
    }
    return Scaffold(
      appBar: AppBar(title: const Text('Hồ sơ')),
      // Không dùng ListView: nó hủy form khi cuộn khỏi màn hình làm mất nội dung chưa lưu.
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            _PersonalInfoCard(key: ValueKey(user.id), user: user),
            const _ThemeCard(),
            if (user.role == UserRole.student) ...[
              const _MyTeacherCard(),
              _EnrollmentsCard(studentId: user.id),
            ],
            if (user.role == UserRole.teacher)
              _TeacherProfileCard(teacherId: user.id),
            const _LogoutButton(),
          ],
        ),
      ),
    );
  }
}

class _SectionCard extends StatelessWidget {
  const _SectionCard({required this.title, required this.children});

  final String title;
  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    return Card(
      margin: const EdgeInsets.only(bottom: 12),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(title, style: Theme.of(context).textTheme.titleMedium),
            const SizedBox(height: 10),
            ...children,
          ],
        ),
      ),
    );
  }
}

/// Chạy tác vụ với cờ bận; hiện thông điệp thành công hoặc lỗi API tiếng Việt.
mixin _Submitting<T extends StatefulWidget> on State<T> {
  Future<void> submit(
    void Function(bool busy) setBusy,
    Future<String> Function() work,
  ) async {
    final messenger = ScaffoldMessenger.of(context);
    setState(() => setBusy(true));
    String message;
    try {
      message = await work();
    } catch (e) {
      message = apiErrorMessage(e);
    } finally {
      if (mounted) setState(() => setBusy(false));
    }
    messenger.showSnackBar(SnackBar(content: Text(message)));
  }
}

Widget _buttonChild(bool busy, String label) => busy
    ? const SizedBox(
        width: 18,
        height: 18,
        child: CircularProgressIndicator(strokeWidth: 2),
      )
    : Text(label);

class _PersonalInfoCard extends ConsumerStatefulWidget {
  const _PersonalInfoCard({required this.user, super.key});

  final UserSummary user;

  @override
  ConsumerState<_PersonalInfoCard> createState() => _PersonalInfoCardState();
}

class _PersonalInfoCardState extends ConsumerState<_PersonalInfoCard>
    with _Submitting {
  final _formKey = GlobalKey<FormState>();
  late final _name = TextEditingController(text: widget.user.fullName);
  late final _phone = TextEditingController(text: widget.user.phone ?? '');
  bool _busy = false;

  @override
  void dispose() {
    _name.dispose();
    _phone.dispose();
    super.dispose();
  }

  void _save() {
    if (!_formKey.currentState!.validate()) return;
    submit((b) => _busy = b, () async {
      await ref
          .read(profileRepositoryProvider)
          .updateMe(
            UpdateMeRequest(fullName: _name.text.trim(), phone: _phone.text),
          );
      await ref.read(authProvider.notifier).reloadMe();
      return 'Đã lưu thông tin.';
    });
  }

  @override
  Widget build(BuildContext context) {
    final user = widget.user;
    return _SectionCard(
      title: 'Thông tin cá nhân',
      children: [
        Text('${user.email} • ${user.role.displayName} • ${user.timezone}'),
        const SizedBox(height: 10),
        Form(
          key: _formKey,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              TextFormField(
                controller: _name,
                decoration: const InputDecoration(labelText: 'Họ và tên'),
                validator: (v) {
                  final name = v?.trim() ?? '';
                  if (name.isEmpty) return 'Vui lòng nhập họ và tên.';
                  if (name.length > 150) return 'Tối đa 150 ký tự.';
                  return null;
                },
              ),
              const SizedBox(height: 10),
              TextFormField(
                controller: _phone,
                keyboardType: TextInputType.phone,
                decoration: const InputDecoration(
                  labelText: 'Số điện thoại',
                  hintText: 'VD: 0912 345 678',
                ),
                validator: (v) => phoneError(v ?? ''),
              ),
              const SizedBox(height: 10),
              FilledButton(
                onPressed: _busy ? null : _save,
                child: _buttonChild(_busy, 'Lưu'),
              ),
            ],
          ),
        ),
      ],
    );
  }
}

class _ThemeCard extends ConsumerWidget {
  const _ThemeCard();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return _SectionCard(
      title: 'Giao diện',
      children: [
        SegmentedButton<ThemeMode>(
          segments: const [
            ButtonSegment(value: ThemeMode.light, label: Text('Sáng')),
            ButtonSegment(value: ThemeMode.dark, label: Text('Tối')),
            ButtonSegment(
              value: ThemeMode.system,
              label: Text('Theo hệ thống'),
            ),
          ],
          selected: {ref.watch(themeModeProvider)},
          onSelectionChanged: (s) =>
              ref.read(themeModeProvider.notifier).setMode(s.first),
        ),
      ],
    );
  }
}

Widget _asyncError(Object error, VoidCallback onRetry) => Row(
  children: [
    Expanded(child: Text(apiErrorMessage(error))),
    TextButton(onPressed: onRetry, child: const Text('Thử lại')),
  ],
);

const Widget _loading = Center(
  child: Padding(
    padding: EdgeInsets.all(8),
    child: CircularProgressIndicator(),
  ),
);

class _MyTeacherCard extends ConsumerWidget {
  const _MyTeacherCard();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return _SectionCard(
      title: 'Giáo viên phụ trách',
      children: [
        ref
            .watch(_myTeacherProvider)
            .when(
              loading: () => _loading,
              error: (e, _) =>
                  _asyncError(e, () => ref.invalidate(_myTeacherProvider)),
              data: (t) => t == null
                  ? const Text('Chưa có giáo viên phụ trách')
                  : Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          t.fullName,
                          style: const TextStyle(fontWeight: FontWeight.bold),
                        ),
                        if (t.bio != null && t.bio!.isNotEmpty) Text(t.bio!),
                        if (t.specialties.isNotEmpty)
                          Wrap(
                            spacing: 6,
                            children: [
                              for (final s in t.specialties)
                                Chip(label: Text(s)),
                            ],
                          ),
                      ],
                    ),
            ),
      ],
    );
  }
}

class _EnrollmentsCard extends ConsumerWidget {
  const _EnrollmentsCard({required this.studentId});

  final String studentId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final provider = _myEnrollmentsProvider(studentId);
    return _SectionCard(
      title: 'Gói học & thanh toán',
      children: [
        ref
            .watch(provider)
            .when(
              loading: () => _loading,
              error: (e, _) => _asyncError(e, () => ref.invalidate(provider)),
              data: (all) {
                final list = all
                    .where((e) => e.status != EnrollmentStatus.cancelled)
                    .toList();
                if (list.isEmpty) return const Text('Chưa có gói học nào.');
                return Column(
                  children: [
                    for (final e in list)
                      ExpansionTile(
                        tilePadding: EdgeInsets.zero,
                        title: Text(
                          'Gói ${e.sessionsTotal} buổi · còn ${e.sessionsRemaining} buổi',
                        ),
                        trailing: StatusBadge(status: e.status.toApi()),
                        children: [_StatementView(enrollmentId: e.id)],
                      ),
                  ],
                );
              },
            ),
      ],
    );
  }
}

/// Chỉ tải sao kê khi người dùng mở gói (ExpansionTile dựng con khi mở).
class _StatementView extends ConsumerWidget {
  const _StatementView({required this.enrollmentId});

  final String enrollmentId;

  static String _formatPaidAt(String isoDate) =>
      isoDate.split('-').reversed.join('/');

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final provider = _statementProvider(enrollmentId);
    final errorColor = Theme.of(context).colorScheme.error;
    return ref
        .watch(provider)
        .when(
          loading: () => _loading,
          error: (e, _) => _asyncError(e, () => ref.invalidate(provider)),
          data: (st) => Padding(
            padding: const EdgeInsets.only(bottom: 8),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Row(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  children: [
                    Text('Học phí: ${_vnd.format(st.amountDueVnd)}'),
                    Text('Đã đóng: ${_vnd.format(st.amountPaidVnd)}'),
                  ],
                ),
                Text(
                  'Còn nợ: ${_vnd.format(st.debtVnd)}',
                  style: TextStyle(
                    color: st.hasDebt ? errorColor : null,
                    fontWeight: FontWeight.w600,
                  ),
                ),
                const SizedBox(height: 6),
                if (st.payments.isEmpty)
                  const Text('Chưa có khoản thanh toán nào.')
                else
                  for (final p in st.payments)
                    Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        Text(
                          '${_formatPaidAt(p.paidAt)} · ${p.methodLabel}'
                          '${p.adjustment ? ' (Điều chỉnh)' : ''}',
                        ),
                        Text(_vnd.format(p.amountVnd)),
                      ],
                    ),
              ],
            ),
          ),
        );
  }
}

/// Chỉ hiển thị form khi đã tải xong hồ sơ, tránh ghi đè dữ liệu trên server bằng ô trống.
class _TeacherProfileCard extends ConsumerWidget {
  const _TeacherProfileCard({required this.teacherId});

  final String teacherId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final provider = _teacherProfileProvider(teacherId);
    return ref
        .watch(provider)
        .when(
          loading: () => const _SectionCard(
            title: 'Hồ sơ giảng dạy',
            children: [_loading],
          ),
          error: (e, _) => _SectionCard(
            title: 'Hồ sơ giảng dạy',
            children: [_asyncError(e, () => ref.invalidate(provider))],
          ),
          data: (profile) =>
              _TeacherProfileForm(teacherId: teacherId, profile: profile),
        );
  }
}

class _TeacherProfileForm extends ConsumerStatefulWidget {
  const _TeacherProfileForm({required this.teacherId, required this.profile});

  final String teacherId;
  final TeacherProfileDto profile;

  @override
  ConsumerState<_TeacherProfileForm> createState() =>
      _TeacherProfileFormState();
}

class _TeacherProfileFormState extends ConsumerState<_TeacherProfileForm>
    with _Submitting {
  final _urlKey = GlobalKey<FormState>();
  late final _bio = TextEditingController(text: widget.profile.bio ?? '');
  late final _specialties = TextEditingController(
    text: widget.profile.specialties.join(', '),
  );
  late final _certificates = TextEditingController(
    text: widget.profile.certificates ?? '',
  );
  late final _url = TextEditingController(
    text: widget.profile.meetingUrl ?? '',
  );
  bool _busyProfile = false;
  bool _busyUrl = false;

  @override
  void dispose() {
    for (final c in [_bio, _specialties, _certificates, _url]) {
      c.dispose();
    }
    super.dispose();
  }

  void _saveProfile() {
    submit((b) => _busyProfile = b, () async {
      final specialties = _specialties.text
          .split(',')
          .map((s) => s.trim())
          .where((s) => s.isNotEmpty)
          .toList();
      await ref
          .read(profileRepositoryProvider)
          .updateTeacherProfile(
            widget.teacherId,
            UpdateTeacherProfileRequest(
              bio: _bio.text.trim(),
              specialties: specialties,
              certificates: _certificates.text.trim(),
            ),
          );
      return 'Đã lưu hồ sơ giảng dạy.';
    });
  }

  void _saveUrl() {
    if (!_urlKey.currentState!.validate()) return;
    submit((b) => _busyUrl = b, () async {
      final url = _url.text.trim();
      await ref
          .read(profileRepositoryProvider)
          .updateMeetingUrl(widget.teacherId, url);
      return url.isEmpty
          ? 'Đã xóa link phòng học.'
          : 'Đã cập nhật link phòng học.';
    });
  }

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        _SectionCard(
          title: 'Hồ sơ giảng dạy',
          children: [
            TextFormField(
              controller: _bio,
              maxLines: 3,
              decoration: const InputDecoration(labelText: 'Giới thiệu'),
            ),
            const SizedBox(height: 10),
            TextFormField(
              controller: _specialties,
              decoration: const InputDecoration(
                labelText: 'Chuyên môn (phân cách bằng dấu phẩy)',
              ),
            ),
            const SizedBox(height: 10),
            TextFormField(
              controller: _certificates,
              decoration: const InputDecoration(labelText: 'Chứng chỉ'),
            ),
            const SizedBox(height: 10),
            FilledButton(
              onPressed: _busyProfile ? null : _saveProfile,
              child: _buttonChild(_busyProfile, 'Lưu hồ sơ'),
            ),
          ],
        ),
        _SectionCard(
          title: 'Link phòng học',
          children: [
            Form(
              key: _urlKey,
              child: TextFormField(
                controller: _url,
                keyboardType: TextInputType.url,
                decoration: const InputDecoration(
                  labelText: 'Link phòng học (https://...)',
                ),
                validator: (v) => meetingUrlError(v ?? ''),
              ),
            ),
            const SizedBox(height: 10),
            FilledButton(
              onPressed: _busyUrl ? null : _saveUrl,
              child: _buttonChild(_busyUrl, 'Lưu link'),
            ),
          ],
        ),
      ],
    );
  }
}

class _LogoutButton extends ConsumerWidget {
  const _LogoutButton();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final error = Theme.of(context).colorScheme.error;
    return OutlinedButton.icon(
      style: OutlinedButton.styleFrom(foregroundColor: error),
      icon: const Icon(Icons.logout),
      label: const Text('Đăng xuất'),
      onPressed: () async {
        final ok = await showDialog<bool>(
          context: context,
          builder: (c) => AlertDialog(
            content: const Text('Bạn có chắc muốn đăng xuất?'),
            actions: [
              TextButton(
                onPressed: () => Navigator.pop(c, false),
                child: const Text('Hủy'),
              ),
              FilledButton(
                onPressed: () => Navigator.pop(c, true),
                child: const Text('Đăng xuất'),
              ),
            ],
          ),
        );
        if (ok == true) await ref.read(authProvider.notifier).logout();
      },
    );
  }
}
