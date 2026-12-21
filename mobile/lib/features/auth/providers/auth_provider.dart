import 'dart:async';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../data/auth_repository.dart';
import '../models/user_summary.dart';

class AuthState {
  const AuthState({
    this.user,
    this.studentStatus,
    this.isInitialized = false,
    this.isLoading = false,
    this.errorMessage,
  });

  final UserSummary? user;
  final StudentStatus? studentStatus;
  final bool isInitialized;
  final bool isLoading;
  final String? errorMessage;

  bool get isAuthenticated => user != null;
  bool get isConsentRequired => user?.consentRequired == true;
  bool get isProspect =>
      user?.role == UserRole.student && (studentStatus?.prospect ?? false);

  AuthState copyWith({
    UserSummary? user,
    bool clearUser = false,
    StudentStatus? studentStatus,
    bool clearStudentStatus = false,
    bool? isInitialized,
    bool? isLoading,
    String? errorMessage,
    bool clearError = false,
  }) {
    return AuthState(
      user: clearUser ? null : (user ?? this.user),
      studentStatus: clearStudentStatus
          ? null
          : (studentStatus ?? this.studentStatus),
      isInitialized: isInitialized ?? this.isInitialized,
      isLoading: isLoading ?? this.isLoading,
      errorMessage: clearError ? null : (errorMessage ?? this.errorMessage),
    );
  }
}

final authProvider = NotifierProvider<AuthNotifier, AuthState>(
  AuthNotifier.new,
);

class AuthNotifier extends Notifier<AuthState> {
  bool _refreshingPolicy = false;

  @override
  AuthState build() {
    Future.microtask(_restore);
    return const AuthState();
  }

  Future<StudentStatus?> _loadStudentStatusIfNeeded(UserSummary user) async {
    if (user.role != UserRole.student || user.consentRequired) {
      return null;
    }
    try {
      return await ref.read(authRepositoryProvider).fetchStudentStatus();
    } catch (_) {
      return null;
    }
  }

  Future<void> _restore() async {
    try {
      final user = await ref.read(authRepositoryProvider).restoreSession();
      final status = user == null
          ? null
          : await _loadStudentStatusIfNeeded(user);
      state = state.copyWith(
        user: user,
        clearUser: user == null,
        studentStatus: status,
        clearStudentStatus: status == null,
        isInitialized: true,
      );
    } catch (_) {
      state = state.copyWith(
        clearUser: true,
        clearStudentStatus: true,
        isInitialized: true,
      );
    }
  }

  Future<bool> login({required String email, required String password}) async {
    state = state.copyWith(isLoading: true, clearError: true);
    try {
      final user = await ref
          .read(authRepositoryProvider)
          .login(email: email, password: password);
      final status = await _loadStudentStatusIfNeeded(user);
      state = state.copyWith(
        user: user,
        studentStatus: status,
        clearStudentStatus: status == null,
        isInitialized: true,
        isLoading: false,
        clearError: true,
      );
      return true;
    } on AuthException catch (e) {
      state = state.copyWith(isLoading: false, errorMessage: e.message);
      return false;
    } catch (_) {
      state = state.copyWith(
        isLoading: false,
        errorMessage: 'Đã xảy ra lỗi không xác định.',
      );
      return false;
    }
  }

  Future<void> reloadMe() async {
    final me = await ref.read(authRepositoryProvider).fetchMe();
    final status = await _loadStudentStatusIfNeeded(me);
    state = state.copyWith(
      user: me,
      studentStatus: status,
      clearStudentStatus: status == null,
      isInitialized: true,
    );
  }

  Future<void> acceptPolicy() async {
    final policyVersion = state.user?.currentPolicyVersion;
    if (policyVersion == null || policyVersion.isEmpty) {
      throw const AuthException('Không xác định được phiên bản chính sách.');
    }
    await ref.read(authRepositoryProvider).acceptPolicy(policyVersion);
    await reloadMe();
  }

  void markConsentRequired() {
    final current = state.user;
    if (current == null) {
      return;
    }
    if (!current.consentRequired) {
      state = state.copyWith(user: current.copyWith(consentRequired: true));
    }
    if (!_refreshingPolicy) {
      _refreshingPolicy = true;
      unawaited(_refreshPolicyVersion());
    }
  }

  Future<void> _refreshPolicyVersion() async {
    try {
      await reloadMe();
    } catch (_) {
      // Giữ nguyên trạng thái consentRequired=true để người dùng không vượt qua gate.
    } finally {
      _refreshingPolicy = false;
    }
  }

  Future<void> logout() async {
    state = state.copyWith(isLoading: true);
    await ref.read(authRepositoryProvider).logout();
    state = const AuthState(isInitialized: true);
  }

  /// Được gọi khi refresh token bị thu hồi / hết hạn để đưa người dùng về `/login`.
  void handleSessionExpired() {
    state = const AuthState(isInitialized: true);
  }
}
