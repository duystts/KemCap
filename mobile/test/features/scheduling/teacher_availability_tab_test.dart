import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kemcap_mobile/features/auth/models/user_summary.dart';
import 'package:kemcap_mobile/features/auth/providers/auth_provider.dart';
import 'package:kemcap_mobile/features/scheduling/data/availability_repository.dart';
import 'package:kemcap_mobile/features/scheduling/models/availability_dto.dart';
import 'package:kemcap_mobile/features/scheduling/presentation/teacher_availability_tab.dart';
import 'package:material_ui/material_ui.dart';

class _FakeTeacherAuth extends AuthNotifier {
  @override
  AuthState build() => const AuthState(
    isInitialized: true,
    user: UserSummary(
      id: 't1',
      email: 'teacher1@demo.local',
      fullName: 'Nguyễn Thị Lan',
      role: UserRole.teacher,
      timezone: 'Asia/Ho_Chi_Minh',
    ),
  );
}

class _FakeAvailabilityRepo extends AvailabilityRepository {
  _FakeAvailabilityRepo({
    this.initialRules = const [],
    this.addExceptionError,
    this.fetchRulesError,
  }) : super(Dio());

  final List<AvailabilityRuleDto> initialRules;
  final Object? addExceptionError;
  final Object? fetchRulesError;
  List<AvailabilityRuleDto>? savedRules;

  @override
  Future<List<AvailabilityRuleDto>> fetchRules(String teacherId) async {
    if (fetchRulesError != null) throw fetchRulesError!;
    return initialRules;
  }

  @override
  Future<List<AvailabilityRuleDto>> saveRules(
    String teacherId,
    List<AvailabilityRuleDto> rules,
  ) async {
    savedRules = List.of(rules);
    return rules;
  }

  @override
  Future<List<AvailabilityExceptionDto>> fetchExceptions(
    String teacherId,
  ) async => const [];

  @override
  Future<AvailabilityExceptionDto> addException(
    String teacherId,
    AvailabilityExceptionRequest req,
  ) async {
    if (addExceptionError != null) throw addExceptionError!;
    return AvailabilityExceptionDto(id: 'ex1', date: req.date);
  }
}

void main() {
  Future<_FakeAvailabilityRepo> pumpTab(
    WidgetTester tester, {
    _FakeAvailabilityRepo? repo,
    String? initialExceptionDate,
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
    final err = DioException(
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
    );

    await pumpTab(
      tester,
      repo: _FakeAvailabilityRepo(addExceptionError: err),
      initialExceptionDate: '2026-12-25',
    );
    await tester.tap(find.text('Thêm ngày nghỉ'));
    await tester.pumpAndSettle();

    expect(find.textContaining('trùng 2 buổi'), findsOneWidget);
    expect(find.text('25/12/2026 09:00 - 10:00'), findsOneWidget);
    expect(find.text('25/12/2026 14:00 - 15:00'), findsOneWidget);
  });

  testWidgets('409 khác code không hiện khối cảnh báo mà hiện SnackBar', (
    tester,
  ) async {
    final opts = RequestOptions(path: '/teachers/t1/availability/exceptions');
    final err = DioException(
      requestOptions: opts,
      response: Response(
        requestOptions: opts,
        statusCode: 409,
        data: {'code': 'CONCURRENT_MODIFICATION'},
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
}
