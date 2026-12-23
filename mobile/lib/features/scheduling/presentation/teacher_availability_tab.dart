import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../../core/network/api_error.dart';
import '../../../core/utils/date_time_utils.dart';
import '../../auth/providers/auth_provider.dart';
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
  final _reasonCtrl = TextEditingController();
  String? _loadedUid;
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
  }

  @override
  void dispose() {
    _reasonCtrl.dispose();
    super.dispose();
  }

  String _fmtHm(TimeOfDay t) =>
      '${t.hour.toString().padLeft(2, '0')}:${t.minute.toString().padLeft(2, '0')}';

  String _fmtDay(String ymd) => ymd.split('-').reversed.join('/');

  void _toast(String msg) {
    if (mounted) {
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(msg)));
    }
  }

  Future<TimeOfDay?> _pickTime(TimeOfDay initial) => showTimePicker(
    context: context,
    initialTime: initial,
    builder: (ctx, child) => MediaQuery(
      data: MediaQuery.of(ctx).copyWith(alwaysUse24HourFormat: true),
      child: child!,
    ),
  );

  Future<void> _loadAll() async {
    final uid = ref.read(authProvider).user?.id;
    if (uid == null) return;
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
      if (!mounted) return;
      setState(() {
        _draft = List.of(rules);
        _exceptions = List.of(exs)..sort((a, b) => a.date.compareTo(b.date));
        _dirty = false;
        _loading = false;
      });
    } catch (e) {
      if (mounted) {
        setState(() {
          _loadError = apiErrorMessage(e);
          _loading = false;
        });
      }
    }
  }

  void _addRule() {
    final candidate = AvailabilityRuleDto(
      dayOfWeek: _selectedDay,
      startTime: _fmtHm(_newStart),
      endTime: _fmtHm(_newEnd),
    );
    final err = validateNewRule(_draft, candidate);
    if (err != null) return _toast(err);
    setState(() {
      _draft = [..._draft, candidate];
      _dirty = true;
    });
  }

  Future<void> _saveRules(String uid) async {
    setState(() => _savingRules = true);
    try {
      final saved = await ref
          .read(availabilityRepositoryProvider)
          .saveRules(uid, _draft);
      if (!mounted) return;
      setState(() {
        _draft = List.of(saved);
        _dirty = false;
      });
      _toast('Đã lưu lịch rảnh định kỳ.');
    } catch (e) {
      _toast(apiErrorMessage(e));
    } finally {
      if (mounted) setState(() => _savingRules = false);
    }
  }

  Future<void> _pickExceptionDate(String tz) async {
    final p = DateTimeUtils.todayDateString(timeZone: tz).split('-');
    final first = DateTime(int.parse(p[0]), int.parse(p[1]), int.parse(p[2]));
    final picked = await showDatePicker(
      context: context,
      initialDate: first,
      firstDate: first,
      lastDate: first.add(const Duration(days: 365)),
    );
    if (picked != null && mounted) {
      setState(() {
        _exDate =
            '${picked.year.toString().padLeft(4, '0')}-'
            '${picked.month.toString().padLeft(2, '0')}-'
            '${picked.day.toString().padLeft(2, '0')}';
      });
    }
  }

  Future<void> _submitException(String uid) async {
    if (_exDate == null) return;
    String? startHm;
    String? endHm;
    if (!_fullDay) {
      if (_exStart == null || _exEnd == null) {
        return _toast('Vui lòng chọn cả giờ bắt đầu và giờ kết thúc.');
      }
      startHm = _fmtHm(_exStart!);
      endHm = _fmtHm(_exEnd!);
      if (endHm.compareTo(startHm) <= 0) {
        return _toast('Giờ bắt đầu phải trước giờ kết thúc');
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
      final exs = await repo.fetchExceptions(uid);
      if (!mounted) return;
      setState(() {
        _exDate = null;
        _fullDay = true;
        _exStart = null;
        _exEnd = null;
        _reasonCtrl.clear();
        _overlaps = const [];
        _exceptions = List.of(exs)..sort((a, b) => a.date.compareTo(b.date));
      });
      _toast('Đã thêm ngày nghỉ.');
    } catch (e) {
      final apiErr = e is ApiError
          ? e
          : (e is DioException ? ApiError.fromDioException(e) : null);
      if (apiErr != null &&
          apiErr.status == 409 &&
          apiErr.code == 'EXCEPTION_OVERLAPS_SESSIONS') {
        if (mounted) {
          setState(
            () => _overlaps = OverlappingSessionDto.listFromDetails(
              apiErr.details,
            ),
          );
        }
      } else {
        if (mounted) setState(() => _overlaps = const []);
        _toast(apiErrorMessage(e));
      }
    } finally {
      if (mounted) setState(() => _addingEx = false);
    }
  }

  Future<void> _deleteException(String uid, AvailabilityExceptionDto ex) async {
    if (ex.id == null) return;
    final day = _fmtDay(ex.date);
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        content: Text('Xóa ngày nghỉ $day?'),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: const Text('Hủy'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('Xóa'),
          ),
        ],
      ),
    );
    if (ok != true) return;
    try {
      final repo = ref.read(availabilityRepositoryProvider);
      await repo.deleteException(uid, ex.id!);
      final exs = await repo.fetchExceptions(uid);
      if (mounted) {
        setState(
          () =>
              _exceptions = List.of(exs)
                ..sort((a, b) => a.date.compareTo(b.date)),
        );
      }
      _toast('Đã xóa ngày nghỉ.');
    } catch (e) {
      _toast(apiErrorMessage(e));
    }
  }

  @override
  Widget build(BuildContext context) {
    final user = ref.watch(authProvider).user;
    if (user == null) {
      return const Scaffold(body: Center(child: CircularProgressIndicator()));
    }
    if (_loadedUid != user.id) {
      _loadedUid = user.id;
      unawaited(Future.microtask(_loadAll));
    }
    final tz = user.timezone;
    final cs = Theme.of(context).colorScheme;

    return Scaffold(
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
              onRefresh: _loadAll,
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
            const SizedBox(height: 12),
            OutlinedButton.icon(
              onPressed: () => _pickExceptionDate(tz),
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
              onChanged: (v) => setState(() => _fullDay = v),
            ),
            if (!_fullDay)
              Padding(
                padding: const EdgeInsets.only(bottom: 8),
                child: Row(
                  children: [
                    Expanded(
                      child: OutlinedButton(
                        onPressed: () async {
                          final t = await _pickTime(
                            _exStart ?? const TimeOfDay(hour: 8, minute: 0),
                          );
                          if (t != null && mounted) {
                            setState(() => _exStart = t);
                          }
                        },
                        child: Text(
                          _exStart == null ? 'Từ giờ *' : _fmtHm(_exStart!),
                        ),
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: OutlinedButton(
                        onPressed: () async {
                          final t = await _pickTime(
                            _exEnd ?? const TimeOfDay(hour: 12, minute: 0),
                          );
                          if (t != null && mounted) {
                            setState(() => _exEnd = t);
                          }
                        },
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
                          '${DateTimeUtils.formatTime(s.endsAt, timeZone: tz)}',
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
                          icon: const Icon(Icons.delete_outline),
                          onPressed: () => _deleteException(uid, ex),
                        ),
                ),
          ],
        ),
      ),
    );
  }
}
