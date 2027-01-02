import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/core/network/api_error.dart';
import 'package:kemcap_mobile/features/auth/models/user_summary.dart';
import 'package:kemcap_mobile/features/auth/providers/auth_provider.dart';
import 'package:kemcap_mobile/features/learning/data/learning_repository.dart';
import 'package:kemcap_mobile/features/learning/models/student_summary_dto.dart';
import 'package:kemcap_mobile/features/scheduling/data/availability_repository.dart';
import 'package:kemcap_mobile/features/scheduling/models/availability_dto.dart';
import 'package:kemcap_mobile/features/scheduling/presentation/teacher_availability_tab.dart';
import 'package:material_ui/material_ui.dart';

UserSummary _teacher(String id) => UserSummary(
  id: id,
  email: '$id@demo.local',
  fullName: 'Giáo viên $id',
  role: UserRole.teacher,
  timezone: 'Asia/Ho_Chi_Minh',
);

class _FakeTeacherAuth extends AuthNotifier {
  @override
  AuthState build() => AuthState(isInitialized: true, user: _teacher('t1'));

  void switchTo(String id) =>
      state = AuthState(isInitialized: true, user: _teacher(id));
}

ApiError _overlapError(Object? sessions) => ApiError(
  status: 409,
  code: 'EXCEPTION_OVERLAPS_SESSIONS',
  message: 'Ngày nghỉ trùng buổi học đã đặt',
  details: {'sessions': sessions},
);

const _session = {
  'id': 's1',
  'studentId': 'st1',
  'startsAt': '2026-12-25T02:00:00Z',
  'endsAt': '2026-12-25T03:00:00Z',
};

const _mondayAfternoon = AvailabilityRuleDto(
  dayOfWeek: AvailabilityDayOfWeek.monday,
  startTime: '14:00',
  endTime: '16:00',
);

class _FakeAvailabilityRepo extends AvailabilityRepository {
  _FakeAvailabilityRepo({
    this.initialRules = const [],
    this.addExceptionError,
    this.fetchRulesError,
    this.exceptions = const [],
  }) : super(Dio());

  final List<AvailabilityRuleDto> initialRules;
  final Object? addExceptionError;
  final Object? fetchRulesError;
  List<AvailabilityRuleDto>? savedRules;
  List<AvailabilityExceptionDto> exceptions;
  int fetchRulesCalls = 0;
  final List<String> deletedIds = [];

  /// Đặt để giữ request của một giáo viên / thao tác ở trạng thái đang chờ.
  final Map<String, Completer<List<AvailabilityRuleDto>>> pendingRules = {};
  Completer<List<AvailabilityRuleDto>>? pendingSave;
  Completer<void>? pendingDelete;

  @override
  Future<List<AvailabilityRuleDto>> fetchRules(String teacherId) async {
    fetchRulesCalls++;
    if (fetchRulesError != null) throw fetchRulesError!;
    final pending = pendingRules[teacherId];
    if (pending != null) return pending.future;
    return initialRules;
  }

  @override
  Future<List<AvailabilityRuleDto>> saveRules(
    String teacherId,
    List<AvailabilityRuleDto> rules,
  ) async {
    savedRules = List.of(rules);
    if (pendingSave != null) return pendingSave!.future;
    return rules;
  }

  @override
  Future<List<AvailabilityExceptionDto>> fetchExceptions(
    String teacherId,
  ) async => exceptions;

  @override
  Future<void> deleteException(String teacherId, String exceptionId) async {
    deletedIds.add(exceptionId);
    await pendingDelete?.future;
    exceptions = exceptions.where((e) => e.id != exceptionId).toList();
  }

  @override
  Future<AvailabilityExceptionDto> addException(
    String teacherId,
    AvailabilityExceptionRequest req,
  ) async {
    if (addExceptionError != null) throw addExceptionError!;
    return AvailabilityExceptionDto(id: 'ex1', date: req.date);
  }
}

/// Chỉ biết học viên `st1`; đặt [error] để giả lập tải danh sách bị lỗi.
class _FakeLearningRepo extends LearningRepository {
  _FakeLearningRepo({this.error}) : super(dio: Dio());

  final Object? error;

  @override
  Future<List<StudentSummaryDto>> fetchStudents({
    String? q,
    String? teacherId,
    String? status,
    bool? needsConsulting,
  }) async {
    if (error != null) throw error!;
    return const [
      StudentSummaryDto(
        id: 'st1',
        fullName: 'Trần Minh An',
        email: 'an@demo.local',
        status: 'ACTIVE',
        teacherIds: ['t1'],
        needsConsulting: false,
      ),
    ];
  }
}

void main() {
  Future<_FakeAvailabilityRepo> pumpTab(
    WidgetTester tester, {
    _FakeAvailabilityRepo? repo,
    String? initialExceptionDate,
    Object? studentsError,
  }) async {
    tester.view.physicalSize = const Size(800, 1600);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(() {
      tester.view.resetPhysicalSize();
      tester.view.resetDevicePixelRatio();
    });
    final fakeRepo = repo ?? _FakeAvailabilityRepo();
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          authProvider.overrideWith(_FakeTeacherAuth.new),
          availabilityRepositoryProvider.overrideWithValue(fakeRepo),
          learningRepositoryProvider.overrideWithValue(
            _FakeLearningRepo(error: studentsError),
          ),
        ],
        child: MaterialApp(
          home: TeacherAvailabilityTab(
            initialExceptionDate: initialExceptionDate,
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    return fakeRepo;
  }

  test(
    'validateNewRule kiểm tra giờ ngược, chồng lấn, khác ngày và liền kề',
    () {
      const base = [
        AvailabilityRuleDto(
          dayOfWeek: AvailabilityDayOfWeek.monday,
          startTime: '08:00',
          endTime: '10:00',
        ),
      ];

      expect(
        validateNewRule(
          base,
          const AvailabilityRuleDto(
            dayOfWeek: AvailabilityDayOfWeek.monday,
            startTime: '12:00',
            endTime: '08:00',
          ),
        ),
        'Giờ bắt đầu phải trước giờ kết thúc',
      );
      expect(
        validateNewRule(
          base,
          const AvailabilityRuleDto(
            dayOfWeek: AvailabilityDayOfWeek.monday,
            startTime: '09:00',
            endTime: '11:00',
          ),
        ),
        'Khung giờ này bị trùng hoặc chồng lấn với khung giờ đã có trong ngày!',
      );
      expect(
        validateNewRule(
          base,
          const AvailabilityRuleDto(
            dayOfWeek: AvailabilityDayOfWeek.tuesday,
            startTime: '08:00',
            endTime: '10:00',
          ),
        ),
        isNull,
      );
      expect(
        validateNewRule(
          base,
          const AvailabilityRuleDto(
            dayOfWeek: AvailabilityDayOfWeek.monday,
            startTime: '10:00',
            endTime: '12:00',
          ),
        ),
        isNull,
      );
    },
  );

  testWidgets('409 EXCEPTION_OVERLAPS_SESSIONS hiện khối cảnh báo giờ UTC+7', (
    tester,
  ) async {
    final opts = RequestOptions(path: '/teachers/t1/availability/exceptions');
    final err = ApiError.fromDioException(
      DioException(
        requestOptions: opts,
        response: Response(
          requestOptions: opts,
          statusCode: 409,
          data: {
            'code': 'EXCEPTION_OVERLAPS_SESSIONS',
            'detail': 'Ngày nghỉ trùng buổi học đã đặt',
            'sessions': [
              {
                'id': 's1',
                'studentId': 'st1',
                'startsAt': '2026-12-25T02:00:00Z',
                'endsAt': '2026-12-25T03:00:00Z',
              },
              {
                'id': 's2',
                'studentId': 'st2',
                'startsAt': '2026-12-25T07:00:00Z',
                'endsAt': '2026-12-25T08:00:00Z',
              },
            ],
          },
        ),
      ),
    );

    await pumpTab(
      tester,
      repo: _FakeAvailabilityRepo(addExceptionError: err),
      initialExceptionDate: '2026-12-25',
    );
    await tester.tap(find.text('Thêm ngày nghỉ'));
    await tester.pumpAndSettle();

    expect(find.textContaining('trùng 2 buổi'), findsOneWidget);
    // BUG-06: kèm tên học viên; không có trong danh sách thì ghi "Học viên".
    expect(
      find.text('25/12/2026 09:00 - 10:00 · Trần Minh An'),
      findsOneWidget,
    );
    expect(find.text('25/12/2026 14:00 - 15:00 · Học viên'), findsOneWidget);
  });

  testWidgets('BUG-06: không tải được tên học viên vẫn hiện buổi trùng', (
    tester,
  ) async {
    await pumpTab(
      tester,
      repo: _FakeAvailabilityRepo(addExceptionError: _overlapError([_session])),
      initialExceptionDate: '2026-12-25',
      studentsError: Exception('offline'),
    );
    await tester.tap(find.text('Thêm ngày nghỉ'));
    await tester.pumpAndSettle();
    expect(find.text('25/12/2026 09:00 - 10:00 · Học viên'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('409 khác code không hiện khối cảnh báo mà hiện SnackBar', (
    tester,
  ) async {
    final opts = RequestOptions(path: '/teachers/t1/availability/exceptions');
    final err = ApiError.fromDioException(
      DioException(
        requestOptions: opts,
        response: Response(
          requestOptions: opts,
          statusCode: 409,
          data: {'code': 'CONCURRENT_MODIFICATION'},
        ),
      ),
    );

    await pumpTab(
      tester,
      repo: _FakeAvailabilityRepo(addExceptionError: err),
      initialExceptionDate: '2026-12-25',
    );
    await tester.tap(find.text('Thêm ngày nghỉ'));
    await tester.pumpAndSettle();

    expect(find.textContaining('buổi đã đặt. Hủy các buổi'), findsNothing);
    expect(find.byType(SnackBar), findsOneWidget);
  });

  testWidgets(
    'Thêm khung giờ mới và Lưu thay đổi gửi danh sách gồm khung mới',
    (tester) async {
      const existing = AvailabilityRuleDto(
        dayOfWeek: AvailabilityDayOfWeek.monday,
        startTime: '14:00',
        endTime: '16:00',
      );
      final repo = await pumpTab(
        tester,
        repo: _FakeAvailabilityRepo(initialRules: const [existing]),
      );

      await tester.tap(find.text('Thêm khung giờ'));
      await tester.pump();
      expect(find.text('Có thay đổi chưa lưu.'), findsOneWidget);

      await tester.tap(find.text('Lưu thay đổi'));
      await tester.pumpAndSettle();

      expect(repo.savedRules, [
        existing,
        const AvailabilityRuleDto(
          dayOfWeek: AvailabilityDayOfWeek.monday,
          startTime: '08:00',
          endTime: '12:00',
        ),
      ]);
    },
  );

  testWidgets('Lỗi mạng khi tải hiện đúng thông điệp và nút Thử lại', (
    tester,
  ) async {
    await pumpTab(
      tester,
      repo: _FakeAvailabilityRepo(
        fetchRulesError: DioException.connectionError(
          requestOptions: RequestOptions(path: '/teachers/t1/availability'),
          reason: 'offline',
        ),
      ),
    );

    expect(find.text('Không thể kết nối máy chủ.'), findsOneWidget);
    expect(find.text('Thử lại'), findsOneWidget);
  });

  _FakeTeacherAuth authOf(WidgetTester tester) => ProviderScope.containerOf(
    tester.element(find.byType(TeacherAvailabilityTab)),
  ).read(authProvider.notifier) as _FakeTeacherAuth;

  Future<void> pullToRefresh(WidgetTester tester) async {
    await tester.fling(
      find.text('Lịch rảnh định kỳ'),
      const Offset(0, 500),
      1000,
    );
    await tester.pumpAndSettle();
  }

  for (final (name, sessions) in <(String, Object?)>[
    ('rỗng', <Object>[]),
    ('sai kiểu', <Object>['không phải object']),
    (
      'thiếu trường',
      <Object>[
        <String, dynamic>{'id': 's1'},
      ],
    ),
  ]) {
    testWidgets('409 trùng lịch có sessions $name vẫn báo lỗi qua SnackBar', (
      tester,
    ) async {
      await pumpTab(
        tester,
        repo: _FakeAvailabilityRepo(addExceptionError: _overlapError(sessions)),
        initialExceptionDate: '2026-12-25',
      );
      await tester.tap(find.text('Thêm ngày nghỉ'));
      await tester.pumpAndSettle();

      expect(tester.takeException(), isNull);
      expect(
        find.widgetWithText(SnackBar, 'Ngày nghỉ trùng buổi học đã đặt'),
        findsOneWidget,
      );
    });
  }

  testWidgets('Đổi công tắc nghỉ cả ngày thì xóa cảnh báo trùng lịch cũ', (
    tester,
  ) async {
    await pumpTab(
      tester,
      repo: _FakeAvailabilityRepo(addExceptionError: _overlapError([_session])),
      initialExceptionDate: '2026-12-25',
    );
    await tester.tap(find.text('Thêm ngày nghỉ'));
    await tester.pumpAndSettle();
    expect(find.textContaining('trùng 1 buổi'), findsOneWidget);

    await tester.tap(find.byType(Switch));
    await tester.pumpAndSettle();
    expect(find.textContaining('trùng 1 buổi'), findsNothing);
  });

  testWidgets('Đổi tài khoản: xóa state cũ, bỏ kết quả tải trễ của GV trước', (
    tester,
  ) async {
    final repo = _FakeAvailabilityRepo();
    await pumpTab(tester, repo: repo, initialExceptionDate: '2026-12-25');
    await tester.tap(find.text('Thêm khung giờ'));
    await tester.enterText(find.byType(TextField), 'Lý do của GV A');
    await tester.pump();

    final lateT2 = repo.pendingRules['t2'] = Completer();
    authOf(tester).switchTo('t2');
    await tester.pump();
    authOf(tester).switchTo('t3');
    await tester.pumpAndSettle();
    lateT2.complete(const [_mondayAfternoon]);
    await tester.pumpAndSettle();

    expect(find.text('14:00 - 16:00'), findsNothing);
    expect(find.text('Chưa có khung giờ rảnh.'), findsOneWidget);
    expect(find.text('Có thay đổi chưa lưu.'), findsNothing);
    expect(find.text('Ngày nghỉ *'), findsOneWidget);
    expect(find.text('Lý do của GV A'), findsNothing);
  });

  testWidgets('Đổi tài khoản khi đang lưu: kết quả lưu không đè GV mới', (
    tester,
  ) async {
    final repo = _FakeAvailabilityRepo()..pendingSave = Completer();
    await pumpTab(tester, repo: repo);
    await tester.tap(find.text('Thêm khung giờ'));
    await tester.pump();
    await tester.tap(find.text('Lưu thay đổi'));
    await tester.pump();

    authOf(tester).switchTo('t2');
    await tester.pumpAndSettle();
    repo.pendingSave!.complete(const [_mondayAfternoon]);
    await tester.pumpAndSettle();

    expect(find.text('14:00 - 16:00'), findsNothing);
    expect(find.byType(SnackBar), findsNothing);
    expect(find.text('Lưu thay đổi'), findsOneWidget);
  });

  testWidgets('Sửa tiếp trong lúc đang lưu thì giữ bản nháp mới', (
    tester,
  ) async {
    final repo = _FakeAvailabilityRepo(initialRules: const [_mondayAfternoon])
      ..pendingSave = Completer();
    await pumpTab(tester, repo: repo);
    await tester.tap(find.text('Thêm khung giờ'));
    await tester.pump();
    await tester.tap(find.text('Lưu thay đổi'));
    await tester.pump();
    await tester.tap(find.byTooltip('Xóa khung giờ').last);
    await tester.pump();
    repo.pendingSave!.complete(repo.savedRules!);
    await tester.pumpAndSettle();

    expect(find.text('14:00 - 16:00'), findsNothing);
    expect(find.text('Có thay đổi chưa lưu.'), findsOneWidget);
  });

  testWidgets('Kéo tải lại khi có bản nháp phải xác nhận trước', (
    tester,
  ) async {
    final repo = await pumpTab(tester);
    await tester.tap(find.text('Thêm khung giờ'));
    await tester.pump();

    await pullToRefresh(tester);
    await tester.tap(find.text('Hủy'));
    await tester.pumpAndSettle();
    expect(repo.fetchRulesCalls, 1);
    expect(find.text('08:00 - 12:00'), findsOneWidget);

    await pullToRefresh(tester);
    await tester.tap(find.text('Tải lại'));
    await tester.pumpAndSettle();
    expect(repo.fetchRulesCalls, 2);
    expect(find.text('08:00 - 12:00'), findsNothing);
  });

  testWidgets('Xóa ngày nghỉ: khóa nút khi đang xóa và cập nhật danh sách', (
    tester,
  ) async {
    final repo = _FakeAvailabilityRepo(
      exceptions: const [
        AvailabilityExceptionDto(id: 'ex1', date: '2026-12-25'),
      ],
    )..pendingDelete = Completer();
    await pumpTab(tester, repo: repo);

    final button = find.byTooltip('Xóa ngày nghỉ');
    // Hai lần bấm trong cùng một frame chỉ mở một hộp thoại.
    await tester.tap(button);
    await tester.tap(button, warnIfMissed: false);
    await tester.pumpAndSettle();
    expect(find.byType(AlertDialog), findsOneWidget);
    await tester.tap(find.text('Xóa'));
    await tester.pumpAndSettle();
    await tester.tap(button);
    await tester.pumpAndSettle();
    expect(find.byType(AlertDialog), findsNothing);

    repo.pendingDelete!.complete();
    await tester.pumpAndSettle();
    expect(repo.deletedIds, ['ex1']);
    expect(find.text('Chưa có ngày nghỉ ngoại lệ nào.'), findsOneWidget);
    expect(find.text('Đã xóa ngày nghỉ.'), findsOneWidget);
  });

  testWidgets('Cả hai card đều hiện nhãn múi giờ (TCH-002)', (tester) async {
    await pumpTab(tester);
    expect(find.textContaining('· Asia/Ho_Chi_Minh'), findsNWidgets(2));
  });
}
