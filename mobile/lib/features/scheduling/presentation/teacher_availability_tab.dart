import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../../core/network/api_error.dart';
import '../../../core/utils/date_time_utils.dart';
import '../../auth/providers/auth_provider.dart';
import '../../learning/models/student_summary_dto.dart';
import '../../learning/providers/learning_providers.dart';
import '../data/availability_repository.dart';
import '../models/availability_dto.dart';

class TeacherAvailabilityTab extends ConsumerStatefulWidget {
  const TeacherAvailabilityTab({
    super.key,
    @visibleForTesting this.initialExceptionDate,
  });

  final String? initialExceptionDate;

  @override
  ConsumerState<TeacherAvailabilityTab> createState() =>
      _TeacherAvailabilityTabState();
}

class _TeacherAvailabilityTabState
    extends ConsumerState<TeacherAvailabilityTab> {
  final _scaffoldKey = GlobalKey<ScaffoldState>();
  final _reasonCtrl = TextEditingController();
  String? _loadedUid;

  /// Tăng mỗi lần đổi tài khoản; kết quả API của phiên cũ bị bỏ qua.
  int _epoch = 0;
  bool _fetching = false;
  final Set<String> _deletingIds = {};
  String? _loadError;
  String? _exDate;
  bool _loading = true;
  bool _dirty = false;
  bool _savingRules = false;
  bool _addingEx = false;
  bool _fullDay = true;

  AvailabilityDayOfWeek _selectedDay = AvailabilityDayOfWeek.monday;
  TimeOfDay _newStart = const TimeOfDay(hour: 8, minute: 0);
  TimeOfDay _newEnd = const TimeOfDay(hour: 12, minute: 0);
  TimeOfDay? _exStart;
  TimeOfDay? _exEnd;

  List<AvailabilityRuleDto> _draft = const [];
  List<AvailabilityExceptionDto> _exceptions = const [];
  List<OverlappingSessionDto> _overlaps = const [];

  @override
  void initState() {
    super.initState();
    _exDate = widget.initialExceptionDate;
    _loadedUid = ref.read(authProvider).user?.id;
    if (_loadedUid != null) unawaited(Future.microtask(_loadAll));
  }

  @override
  void dispose() {
    _reasonCtrl.dispose();
    super.dispose();
  }

  String _fmtHm(TimeOfDay t) =>
      '${t.hour.toString().padLeft(2, '0')}:${t.minute.toString().padLeft(2, '0')}';

  String _fmtDay(String ymd) => ymd.split('-').reversed.join('/');

  /// Bắt messenger/scaffold trước `await`; bỏ qua nếu màn hình đã đóng hoặc đã đổi tài khoản.
  void Function(String msg) _toaster() {
    final messenger = ScaffoldMessenger.maybeOf(context);
    // `context` nằm trên Scaffold của tab nên phải lấy qua key thay vì `Scaffold.maybeOf`.
    final scaffold = _scaffoldKey.currentState;
    final epoch = _epoch;
    return (msg) {
      if (_isCurrent(epoch) &&
          messenger != null &&
          messenger.mounted &&
          scaffold != null &&
          scaffold.mounted) {
        messenger.showSnackBar(SnackBar(content: Text(msg)));
      }
    };
  }

  bool _isCurrent(int epoch) =>
      mounted &&
      epoch == _epoch &&
      ref.read(authProvider).user?.id == _loadedUid;

  /// Xóa toàn bộ dữ liệu của giáo viên trước rồi tải lại cho tài khoản mới.
  void _onAccountChanged(String? uid) {
    _epoch++;
    _reasonCtrl.clear();
    setState(() {
      _loadedUid = uid;
      _loadError = null;
      _loading = true;
      _fetching = false;
      _dirty = false;
      _savingRules = false;
      _addingEx = false;
      _deletingIds.clear();
      _draft = const [];
      _exceptions = const [];
      _overlaps = const [];
      _exDate = null;
      _exStart = null;
      _exEnd = null;
      _fullDay = true;
    });
    if (uid != null) unawaited(_loadAll());
  }

  Future<bool> _confirm(String message, String action) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        content: Text(message),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: const Text('Hủy'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(ctx, true),
            child: Text(action),
          ),
        ],
      ),
    );
    return ok ?? false;
  }

  Future<TimeOfDay?> _pickTime(TimeOfDay initial) => showTimePicker(
    context: context,
    initialTime: initial,
    builder: (ctx, child) => MediaQuery(
      data: MediaQuery.of(ctx).copyWith(alwaysUse24HourFormat: true),
      child: child!,
    ),
  );

  /// Có thao tác ghi đang chạy thì không tải lại, tránh dữ liệu cũ đè kết quả vừa lưu.
  bool get _writing => _savingRules || _addingEx || _deletingIds.isNotEmpty;

  Future<void> _refresh() async {
    if (_writing) return;
    if (_dirty) {
      // Không chờ hộp thoại để vòng xoay của RefreshIndicator ẩn đi trong lúc hỏi.
      unawaited(_confirmReload());
      return;
    }
    await _loadAll();
  }

  Future<void> _confirmReload() async {
    final epoch = _epoch;
    final ok = await _confirm(
      'Có thay đổi lịch rảnh chưa lưu. Tải lại sẽ mất các thay đổi này.',
      'Tải lại',
    );
    if (ok && _isCurrent(epoch)) await _loadAll();
  }

  Future<void> _loadAll() async {
    final uid = _loadedUid;
    if (!mounted || uid == null || _fetching) return;
    final epoch = _epoch;
    _fetching = true;
    setState(() {
      _loading = true;
      _loadError = null;
    });
    try {
      final repo = ref.read(availabilityRepositoryProvider);
      final rulesFuture = repo.fetchRules(uid);
      final exsFuture = repo.fetchExceptions(uid);
      // Future.wait ném lại lỗi gốc; record `.wait` bọc trong ParallelWaitError làm mất thông điệp API.
      await Future.wait([rulesFuture, exsFuture]);
      final rules = await rulesFuture;
      final exs = await exsFuture;
      if (!_isCurrent(epoch)) return;
      setState(() {
        _draft = List.of(rules);
        _exceptions = _sorted(exs);
        _overlaps = const [];
        _dirty = false;
      });
    } catch (e) {
      if (_isCurrent(epoch)) setState(() => _loadError = apiErrorMessage(e));
    } finally {
      if (mounted && epoch == _epoch) {
        setState(() {
          _fetching = false;
          _loading = false;
        });
      }
    }
  }

  static List<AvailabilityExceptionDto> _sorted(
    List<AvailabilityExceptionDto> items,
  ) => List.of(items)..sort((a, b) => a.date.compareTo(b.date));

  void _addRule() {
    final candidate = AvailabilityRuleDto(
      dayOfWeek: _selectedDay,
      startTime: _fmtHm(_newStart),
      endTime: _fmtHm(_newEnd),
    );
    final err = validateNewRule(_draft, candidate);
    if (err != null) return _toaster()(err);
    setState(() {
      _draft = [..._draft, candidate];
      _dirty = true;
    });
  }

  Future<void> _saveRules(String uid) async {
    final toast = _toaster();
    final epoch = _epoch;
    final sent = _draft;
    setState(() => _savingRules = true);
    try {
      final saved = await ref
          .read(availabilityRepositoryProvider)
          .saveRules(uid, sent);
      if (!_isCurrent(epoch)) return;
      // Người dùng sửa tiếp trong lúc lưu thì giữ nguyên bản nháp mới.
      if (identical(_draft, sent)) {
        setState(() {
          _draft = List.of(saved);
          _dirty = false;
        });
      }
      toast('Đã lưu lịch rảnh định kỳ.');
    } catch (e) {
      toast(apiErrorMessage(e));
    } finally {
      if (mounted && epoch == _epoch) setState(() => _savingRules = false);
    }
  }

  Future<void> _pickExceptionDate(String tz) async {
    final p = DateTimeUtils.todayDateString(timeZone: tz).split('-');
    final first = DateTime(int.parse(p[0]), int.parse(p[1]), int.parse(p[2]));
    final epoch = _epoch;
    final picked = await showDatePicker(
      context: context,
      initialDate: first,
      firstDate: first,
      lastDate: first.add(const Duration(days: 365)),
    );
    if (picked != null && _isCurrent(epoch)) {
      setState(() {
        _overlaps = const [];
        _exDate =
            '${picked.year.toString().padLeft(4, '0')}-'
            '${picked.month.toString().padLeft(2, '0')}-'
            '${picked.day.toString().padLeft(2, '0')}';
      });
    }
  }

  Future<void> _pickExceptionTime(
    TimeOfDay initial,
    void Function(TimeOfDay t) apply,
  ) async {
    final epoch = _epoch;
    final t = await _pickTime(initial);
    if (t == null || !_isCurrent(epoch)) return;
    setState(() {
      apply(t);
      _overlaps = const [];
    });
  }

  Future<void> _submitException(String uid) async {
    if (_exDate == null) return;
    final toast = _toaster();
    final epoch = _epoch;
    String? startHm;
    String? endHm;
    if (!_fullDay) {
      if (_exStart == null || _exEnd == null) {
        return toast('Vui lòng chọn cả giờ bắt đầu và giờ kết thúc.');
      }
      startHm = _fmtHm(_exStart!);
      endHm = _fmtHm(_exEnd!);
      if (endHm.compareTo(startHm) <= 0) {
        return toast('Giờ bắt đầu phải trước giờ kết thúc');
      }
    }
    setState(() => _addingEx = true);
    try {
      final repo = ref.read(availabilityRepositoryProvider);
      await repo.addException(
        uid,
        AvailabilityExceptionRequest(
          date: _exDate!,
          startTime: startHm,
          endTime: endHm,
          reason: _reasonCtrl.text.trim(),
        ),
      );
      if (!_isCurrent(epoch)) return;
      final exs = await repo.fetchExceptions(uid);
      if (!_isCurrent(epoch)) return;
      setState(() {
        _exDate = null;
        _fullDay = true;
        _exStart = null;
        _exEnd = null;
        _reasonCtrl.clear();
        _overlaps = const [];
        _exceptions = _sorted(exs);
      });
      toast('Đã thêm ngày nghỉ.');
    } catch (e) {
      if (!_isCurrent(epoch)) return;
      final overlaps = _overlapsFrom(e);
      setState(() => _overlaps = overlaps);
      // Không có danh sách buổi trùng để hiện thì luôn báo lỗi qua SnackBar.
      if (overlaps.isEmpty) toast(apiErrorMessage(e));
    } finally {
      if (mounted && epoch == _epoch) setState(() => _addingEx = false);
    }
  }

  static List<OverlappingSessionDto> _overlapsFrom(Object error) {
    if (error is! ApiError ||
        error.status != 409 ||
        error.code != 'EXCEPTION_OVERLAPS_SESSIONS') {
      return const [];
    }
    try {
      return OverlappingSessionDto.listFromDetails(error.details);
    } on FormatException {
      return const [];
    }
  }

  Future<void> _deleteException(String uid, AvailabilityExceptionDto ex) async {
    final id = ex.id;
    if (id == null || _deletingIds.contains(id)) return;
    final toast = _toaster();
    final epoch = _epoch;
    // Khóa ngay từ lúc mở hộp thoại để bấm đúp không mở hai hộp thoại.
    setState(() => _deletingIds.add(id));
    try {
      final ok = await _confirm('Xóa ngày nghỉ ${_fmtDay(ex.date)}?', 'Xóa');
      if (!ok || !_isCurrent(epoch)) return;
      final repo = ref.read(availabilityRepositoryProvider);
      await repo.deleteException(uid, id);
      if (!_isCurrent(epoch)) return;
      final exs = await repo.fetchExceptions(uid);
      if (!_isCurrent(epoch)) return;
      setState(() => _exceptions = _sorted(exs));
      toast('Đã xóa ngày nghỉ.');
    } catch (e) {
      toast(apiErrorMessage(e));
    } finally {
      if (mounted && epoch == _epoch) {
        setState(() => _deletingIds.remove(id));
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    ref.listen<String?>(authProvider.select((s) => s.user?.id), (_, next) {
      if (next != _loadedUid) _onAccountChanged(next);
    });
    final user = ref.watch(authProvider).user;
    if (user == null || user.id != _loadedUid) {
      return const Scaffold(body: Center(child: CircularProgressIndicator()));
    }
    final tz = user.timezone;
    final cs = Theme.of(context).colorScheme;

    return Scaffold(
      key: _scaffoldKey,
      appBar: AppBar(title: const Text('Lịch rảnh')),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _loadError != null
          ? Center(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(_loadError!, textAlign: TextAlign.center),
                  const SizedBox(height: 12),
                  FilledButton(
                    onPressed: _loadAll,
                    child: const Text('Thử lại'),
                  ),
                ],
              ),
            )
          : RefreshIndicator(
              onRefresh: _refresh,
              child: SingleChildScrollView(
                physics: const AlwaysScrollableScrollPhysics(),
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    _buildRulesCard(user.id, tz, cs),
                    const SizedBox(height: 12),
                    _buildExceptionsCard(user.id, tz, cs),
                  ],
                ),
              ),
            ),
    );
  }

  Widget _buildRulesCard(String uid, String tz, ColorScheme cs) {
    final dayRules = _draft.where((r) => r.dayOfWeek == _selectedDay).toList()
      ..sort((a, b) => a.startHm.compareTo(b.startHm));

    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(
              'Lịch rảnh định kỳ',
              style: Theme.of(context).textTheme.titleMedium,
            ),
            const SizedBox(height: 4),
            Text(
              'Giờ ${DateTimeUtils.utcOffsetLabel(tz)} · $tz',
              style: TextStyle(fontSize: 12, color: cs.onSurfaceVariant),
            ),
            const SizedBox(height: 12),
            SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: Row(
                children: [
                  for (final d in AvailabilityDayOfWeek.values)
                    Padding(
                      padding: const EdgeInsets.only(right: 6),
                      child: ChoiceChip(
                        label: Text(
                          '${d.label} (${_draft.where((r) => r.dayOfWeek == d).length})',
                        ),
                        selected: _selectedDay == d,
                        onSelected: (_) => setState(() => _selectedDay = d),
                      ),
                    ),
                ],
              ),
            ),
            const SizedBox(height: 12),
            if (dayRules.isEmpty)
              const Text('Chưa có khung giờ rảnh.')
            else
              for (final r in dayRules)
                ListTile(
                  contentPadding: EdgeInsets.zero,
                  dense: true,
                  title: Text('${r.startHm} - ${r.endHm}'),
                  trailing: IconButton(
                    tooltip: 'Xóa khung giờ',
                    icon: const Icon(Icons.delete_outline),
                    onPressed: () => setState(() {
                      _draft = _draft.where((x) => x != r).toList();
                      _dirty = true;
                    }),
                  ),
                ),
            const SizedBox(height: 8),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                OutlinedButton(
                  onPressed: () async {
                    final t = await _pickTime(_newStart);
                    if (t != null && mounted) {
                      setState(() => _newStart = t);
                    }
                  },
                  child: Text(_fmtHm(_newStart)),
                ),
                const Text('–'),
                OutlinedButton(
                  onPressed: () async {
                    final t = await _pickTime(_newEnd);
                    if (t != null && mounted) {
                      setState(() => _newEnd = t);
                    }
                  },
                  child: Text(_fmtHm(_newEnd)),
                ),
                OutlinedButton(
                  onPressed: _addRule,
                  child: const Text('Thêm khung giờ'),
                ),
              ],
            ),
            if (_dirty) ...[
              const SizedBox(height: 8),
              Text(
                'Có thay đổi chưa lưu.',
                style: TextStyle(fontSize: 12, color: cs.primary),
              ),
            ],
            const SizedBox(height: 12),
            FilledButton(
              onPressed: (!_dirty || _savingRules)
                  ? null
                  : () => _saveRules(uid),
              child: _savingRules
                  ? const SizedBox(
                      width: 18,
                      height: 18,
                      child: CircularProgressIndicator(strokeWidth: 2),
                    )
                  : const Text('Lưu thay đổi'),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildExceptionsCard(String uid, String tz, ColorScheme cs) {
    // API buổi trùng chỉ có `studentId`; chỉ tải tên khi có buổi trùng (BUG-06).
    final studentNames = <String, String>{
      if (_overlaps.isNotEmpty)
        for (final s
            in ref.watch(teacherStudentsProvider).value ??
                const <StudentSummaryDto>[])
          s.id: s.fullName,
    };
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(
              'Ngày nghỉ ngoại lệ',
              style: Theme.of(context).textTheme.titleMedium,
            ),
            const SizedBox(height: 4),
            Text(
              'Giờ ${DateTimeUtils.utcOffsetLabel(tz)} · $tz',
              style: TextStyle(fontSize: 12, color: cs.onSurfaceVariant),
            ),
            const SizedBox(height: 12),
            OutlinedButton.icon(
              onPressed: _addingEx ? null : () => _pickExceptionDate(tz),
              icon: const Icon(Icons.event),
              label: Text(
                _exDate == null
                    ? 'Ngày nghỉ *'
                    : 'Ngày nghỉ: ${_fmtDay(_exDate!)}',
              ),
            ),
            SwitchListTile(
              contentPadding: EdgeInsets.zero,
              title: const Text('Nghỉ cả ngày'),
              value: _fullDay,
              onChanged: _addingEx
                  ? null
                  : (v) => setState(() {
                      _fullDay = v;
                      _overlaps = const [];
                    }),
            ),
            if (!_fullDay)
              Padding(
                padding: const EdgeInsets.only(bottom: 8),
                child: Row(
                  children: [
                    Expanded(
                      child: OutlinedButton(
                        onPressed: _addingEx
                            ? null
                            : () => _pickExceptionTime(
                                _exStart ?? const TimeOfDay(hour: 8, minute: 0),
                                (t) => _exStart = t,
                              ),
                        child: Text(
                          _exStart == null ? 'Từ giờ *' : _fmtHm(_exStart!),
                        ),
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: OutlinedButton(
                        onPressed: _addingEx
                            ? null
                            : () => _pickExceptionTime(
                                _exEnd ?? const TimeOfDay(hour: 12, minute: 0),
                                (t) => _exEnd = t,
                              ),
                        child: Text(
                          _exEnd == null ? 'Đến giờ *' : _fmtHm(_exEnd!),
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            TextField(
              controller: _reasonCtrl,
              maxLength: 200,
              decoration: const InputDecoration(labelText: 'Lý do nghỉ'),
            ),
            const SizedBox(height: 8),
            FilledButton(
              onPressed: (_exDate == null || _addingEx)
                  ? null
                  : () => _submitException(uid),
              child: const Text('Thêm ngày nghỉ'),
            ),
            if (_overlaps.isNotEmpty) ...[
              const SizedBox(height: 12),
              Semantics(
                liveRegion: true,
                child: Container(
                  padding: const EdgeInsets.all(12),
                  decoration: BoxDecoration(
                    color: cs.errorContainer,
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        'Ngày nghỉ trùng ${_overlaps.length} buổi đã đặt. '
                        'Hủy các buổi này trước rồi thêm lại ngày nghỉ.',
                        style: TextStyle(
                          color: cs.onErrorContainer,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                      const SizedBox(height: 6),
                      for (final s in _overlaps)
                        Text(
                          '${DateTimeUtils.formatDateTime(s.startsAt, timeZone: tz)} - '
                          '${DateTimeUtils.formatTime(s.endsAt, timeZone: tz)}'
                          ' · ${studentNames[s.studentId] ?? 'Học viên'}',
                          style: TextStyle(color: cs.onErrorContainer),
                        ),
                    ],
                  ),
                ),
              ),
            ],
            const SizedBox(height: 12),
            if (_exceptions.isEmpty)
              const Text('Chưa có ngày nghỉ ngoại lệ nào.')
            else
              for (final ex in _exceptions)
                ListTile(
                  contentPadding: EdgeInsets.zero,
                  title: Text(
                    '${_fmtDay(ex.date)} '
                    '${ex.isFullDay ? '(Cả ngày)' : '(${ex.startHm} - ${ex.endHm})'}',
                  ),
                  subtitle: (ex.reason != null && ex.reason!.isNotEmpty)
                      ? Text(ex.reason!)
                      : null,
                  trailing: ex.id == null
                      ? null
                      : IconButton(
                          tooltip: 'Xóa ngày nghỉ',
                          icon: const Icon(Icons.delete_outline),
                          onPressed: _deletingIds.contains(ex.id)
                              ? null
                              : () => _deleteException(uid, ex),
                        ),
                ),
          ],
        ),
      ),
    );
  }
}
