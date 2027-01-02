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

/// Khóa theo `studentId` để không giữ giáo viên của tài khoản trước.
final _myTeacherProvider = FutureProvider.autoDispose
    .family<AssignedTeacherDto?, String>(
      (ref, studentId) => ref.watch(profileRepositoryProvider).fetchMyTeacher(),
      retry: (_, _) => null,
    );
final _myEnrollmentsProvider = FutureProvider.autoDispose
    .family<List<EnrollmentDto>, String>(
      (ref, id) => ref.watch(profileRepositoryProvider).fetchMyEnrollments(id),
      retry: (_, _) => null,
    );
final _statementProvider = FutureProvider.autoDispose
    .family<StatementDto, String>(
      (ref, id) => ref.watch(profileRepositoryProvider).fetchStatement(id),
      retry: (_, _) => null,
    );
final _teacherProfileProvider = FutureProvider.autoDispose
    .family<TeacherProfileDto, String>(
      (ref, id) => ref.watch(profileRepositoryProvider).fetchTeacherProfile(id),
      retry: (_, _) => null,
    );

/// Tải lại dữ liệu tab Hồ sơ khi mở từ nơi khác (ví dụ từ thông báo).
void invalidateProfileTab(WidgetRef ref) {
  ref.invalidate(_myTeacherProvider);
  ref.invalidate(_myEnrollmentsProvider);
  ref.invalidate(_statementProvider);
  ref.invalidate(_teacherProfileProvider);
}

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
              _MyTeacherCard(studentId: user.id),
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
    final messenger = ScaffoldMessenger.maybeOf(context);
    final scaffold = Scaffold.maybeOf(context);
    setState(() => setBusy(true));
    String message;
    try {
      message = await work();
    } catch (e) {
      message = apiErrorMessage(e);
    } finally {
      if (mounted) setState(() => setBusy(false));
    }
    // Form đã đóng (đăng xuất, đổi tài khoản) thì không báo kết quả của phiên cũ.
    if (mounted &&
        messenger != null &&
        messenger.mounted &&
        scaffold != null &&
        scaffold.mounted) {
      messenger.showSnackBar(SnackBar(content: Text(message)));
    }
  }
}

/// Cập nhật ô nhập khi server trả giá trị mới, trừ khi người dùng đang sửa dở.
/// [sent] là nội dung ô ở lần lưu gần nhất.
void _syncField(
  TextEditingController controller, {
  required String oldValue,
  required String newValue,
  String? sent,
}) {
  final text = controller.text;
  if (oldValue != newValue && (text == oldValue || text == sent)) {
    controller.text = newValue;
  }
}

/// Giới hạn khớp `TeacherProfileRequest` ở `ProfileController.java`.
String? _longTextError(String? value) =>
    (value?.trim().length ?? 0) > 5000 ? 'Tối đa 5000 ký tự.' : null;

List<String> _parseSpecialties(String raw) =>
    raw.split(',').map((s) => s.trim()).where((s) => s.isNotEmpty).toList();

String? _specialtiesError(String? value) {
  final items = _parseSpecialties(value ?? '');
  if (items.length > 20) return 'Tối đa 20 chuyên môn.';
  if (items.any((s) => s.length > 100)) {
    return 'Mỗi chuyên môn tối đa 100 ký tự.';
  }
  return null;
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
  String? _sentName;
  String? _sentPhone;
  bool _busy = false;

  @override
  void didUpdateWidget(_PersonalInfoCard oldWidget) {
    super.didUpdateWidget(oldWidget);
    _syncField(
      _name,
      oldValue: oldWidget.user.fullName,
      newValue: widget.user.fullName,
      sent: _sentName,
    );
    _syncField(
      _phone,
      oldValue: oldWidget.user.phone ?? '',
      newValue: widget.user.phone ?? '',
      sent: _sentPhone,
    );
  }

  @override
  void dispose() {
    _name.dispose();
    _phone.dispose();
    super.dispose();
  }

  void _save() {
    if (!_formKey.currentState!.validate()) return;
    final sentName = _name.text;
    final sentPhone = _phone.text;
    submit((b) => _busy = b, () async {
      await ref
          .read(profileRepositoryProvider)
          .updateMe(
            UpdateMeRequest(fullName: sentName.trim(), phone: sentPhone),
          );
      _sentName = sentName;
      _sentPhone = sentPhone;
      if (mounted) await ref.read(authProvider.notifier).reloadMe();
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
  const _MyTeacherCard({required this.studentId});

  final String studentId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final provider = _myTeacherProvider(studentId);
    return _SectionCard(
      title: 'Giáo viên phụ trách',
      children: [
        ref
            .watch(provider)
            .when(
              loading: () => _loading,
              error: (e, _) => _asyncError(e, () => ref.invalidate(provider)),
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
                Wrap(
                  spacing: 12,
                  runSpacing: 4,
                  alignment: WrapAlignment.spaceBetween,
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
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Expanded(
                          child: Text(
                            '${_formatPaidAt(p.paidAt)} · ${p.methodLabel}'
                            '${p.adjustment ? ' (Điều chỉnh)' : ''}',
                          ),
                        ),
                        const SizedBox(width: 8),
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
          // Tải lại sau khi lưu bị lỗi thì vẫn giữ form và nội dung đang sửa.
          skipError: true,
          skipLoadingOnReload: true,
          loading: () => const _SectionCard(
            title: 'Hồ sơ giảng dạy',
            children: [_loading],
          ),
          error: (e, _) => _SectionCard(
            title: 'Hồ sơ giảng dạy',
            children: [_asyncError(e, () => ref.invalidate(provider))],
          ),
          data: (profile) => _TeacherProfileForm(
            key: ValueKey(teacherId),
            teacherId: teacherId,
            profile: profile,
          ),
        );
  }
}

class _TeacherProfileForm extends ConsumerStatefulWidget {
  const _TeacherProfileForm({
    required this.teacherId,
    required this.profile,
    super.key,
  });

  final String teacherId;
  final TeacherProfileDto profile;

  @override
  ConsumerState<_TeacherProfileForm> createState() =>
      _TeacherProfileFormState();
}

class _TeacherProfileFormState extends ConsumerState<_TeacherProfileForm>
    with _Submitting {
  final _profileKey = GlobalKey<FormState>();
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
  String? _sentBio;
  String? _sentSpecialties;
  String? _sentCertificates;
  String? _sentUrl;
  bool _busyProfile = false;
  bool _busyUrl = false;

  @override
  void didUpdateWidget(_TeacherProfileForm oldWidget) {
    super.didUpdateWidget(oldWidget);
    final old = oldWidget.profile;
    final now = widget.profile;
    _syncField(
      _bio,
      oldValue: old.bio ?? '',
      newValue: now.bio ?? '',
      sent: _sentBio,
    );
    _syncField(
      _specialties,
      oldValue: old.specialties.join(', '),
      newValue: now.specialties.join(', '),
      sent: _sentSpecialties,
    );
    _syncField(
      _certificates,
      oldValue: old.certificates ?? '',
      newValue: now.certificates ?? '',
      sent: _sentCertificates,
    );
    _syncField(
      _url,
      oldValue: old.meetingUrl ?? '',
      newValue: now.meetingUrl ?? '',
      sent: _sentUrl,
    );
  }

  @override
  void dispose() {
    for (final c in [_bio, _specialties, _certificates, _url]) {
      c.dispose();
    }
    super.dispose();
  }

  /// Bỏ cache để lần mở sau không hiện hồ sơ cũ.
  void _refreshProfile() {
    if (mounted) ref.invalidate(_teacherProfileProvider(widget.teacherId));
  }

  void _saveProfile() {
    if (!_profileKey.currentState!.validate()) return;
    final sentBio = _bio.text;
    final sentSpecialties = _specialties.text;
    final sentCertificates = _certificates.text;
    submit((b) => _busyProfile = b, () async {
      await ref
          .read(profileRepositoryProvider)
          .updateTeacherProfile(
            widget.teacherId,
            UpdateTeacherProfileRequest(
              bio: sentBio.trim(),
              specialties: _parseSpecialties(sentSpecialties),
              certificates: sentCertificates.trim(),
            ),
          );
      _sentBio = sentBio;
      _sentSpecialties = sentSpecialties;
      _sentCertificates = sentCertificates;
      _refreshProfile();
      return 'Đã lưu hồ sơ giảng dạy.';
    });
  }

  void _saveUrl() {
    if (!_urlKey.currentState!.validate()) return;
    final sentUrl = _url.text;
    submit((b) => _busyUrl = b, () async {
      final url = sentUrl.trim();
      await ref
          .read(profileRepositoryProvider)
          .updateMeetingUrl(widget.teacherId, url);
      _sentUrl = sentUrl;
      _refreshProfile();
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
            Form(
              key: _profileKey,
              child: Column(
                children: [
                  TextFormField(
                    controller: _bio,
                    maxLines: 3,
                    decoration: const InputDecoration(labelText: 'Giới thiệu'),
                    validator: _longTextError,
                  ),
                  const SizedBox(height: 10),
                  TextFormField(
                    controller: _specialties,
                    decoration: const InputDecoration(
                      labelText: 'Chuyên môn (phân cách bằng dấu phẩy)',
                    ),
                    validator: _specialtiesError,
                  ),
                  const SizedBox(height: 10),
                  TextFormField(
                    controller: _certificates,
                    decoration: const InputDecoration(labelText: 'Chứng chỉ'),
                    validator: _longTextError,
                  ),
                ],
              ),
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

class _LogoutButton extends ConsumerStatefulWidget {
  const _LogoutButton();

  @override
  ConsumerState<_LogoutButton> createState() => _LogoutButtonState();
}

class _LogoutButtonState extends ConsumerState<_LogoutButton> {
  bool _busy = false;

  Future<void> _logout() async {
    if (_busy) return;
    setState(() => _busy = true);
    try {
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
      if (ok == true && mounted) {
        await ref.read(authProvider.notifier).logout();
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final error = Theme.of(context).colorScheme.error;
    return OutlinedButton.icon(
      style: OutlinedButton.styleFrom(foregroundColor: error),
      icon: const Icon(Icons.logout),
      label: const Text('Đăng xuất'),
      onPressed: _busy ? null : _logout,
    );
  }
}
