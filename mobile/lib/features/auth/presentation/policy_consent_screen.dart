import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import '../../../core/network/api_error.dart';
import '../providers/auth_provider.dart';

/// Màn đồng ý điều khoản và chính sách dữ liệu khi `consentRequired == true`
/// (port từ `frontend/src/features/auth/ConsentGatePage.tsx`, FR-030).
class PolicyConsentScreen extends ConsumerStatefulWidget {
  const PolicyConsentScreen({super.key});

  @override
  ConsumerState<PolicyConsentScreen> createState() =>
      _PolicyConsentScreenState();
}

class _PolicyConsentScreenState extends ConsumerState<PolicyConsentScreen> {
  bool _accepted = false;
  bool _busy = false;
  String? _error;

  Future<void> _submit() async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await ref.read(authProvider.notifier).acceptPolicy();
    } catch (e) {
      if (!mounted) return;
      setState(() => _error = apiErrorMessage(e));
    } finally {
      if (mounted) {
        setState(() => _busy = false);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final user = ref.watch(authProvider).user;
    final policyVersion = user?.currentPolicyVersion ?? '';
    final theme = Theme.of(context);

    return Scaffold(
      body: SafeArea(
        child: Center(
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 440),
              child: Card(
                child: Padding(
                  padding: const EdgeInsets.all(24),
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Icon(
                        Icons.policy_outlined,
                        size: 44,
                        color: theme.colorScheme.primary,
                      ),
                      const SizedBox(height: 12),
                      Text(
                        'Cập nhật điều khoản và chính sách dữ liệu',
                        textAlign: TextAlign.center,
                        style: theme.textTheme.titleLarge,
                      ),
                      if (policyVersion.isNotEmpty) ...[
                        const SizedBox(height: 4),
                        Text(
                          'Phiên bản $policyVersion',
                          textAlign: TextAlign.center,
                          style: theme.textTheme.bodyMedium?.copyWith(
                            color: theme.colorScheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                      const SizedBox(height: 16),
                      Text(
                        'Trung tâm đã cập nhật Điều khoản sử dụng và Chính sách xử lý dữ liệu cá nhân. Bạn cần đồng ý phiên bản mới để tiếp tục sử dụng hệ thống.',
                        style: theme.textTheme.bodyMedium,
                      ),
                      const SizedBox(height: 12),
                      CheckboxListTile(
                        contentPadding: EdgeInsets.zero,
                        controlAffinity: ListTileControlAffinity.leading,
                        value: _accepted,
                        onChanged: _busy
                            ? null
                            : (val) => setState(() => _accepted = val ?? false),
                        title: Text(
                          'Tôi đã đọc và đồng ý với điều khoản và chính sách dữ liệu phiên bản $policyVersion.',
                          style: theme.textTheme.bodySmall,
                        ),
                      ),
                      if (_error != null) ...[
                        const SizedBox(height: 8),
                        Text(
                          _error!,
                          style: theme.textTheme.bodySmall?.copyWith(
                            color: theme.colorScheme.error,
                          ),
                        ),
                      ],
                      const SizedBox(height: 16),
                      FilledButton(
                        onPressed: (!_accepted || _busy) ? null : _submit,
                        child: _busy
                            ? const SizedBox(
                                height: 20,
                                width: 20,
                                child: CircularProgressIndicator(
                                  strokeWidth: 2,
                                ),
                              )
                            : const Text('Đồng ý và tiếp tục'),
                      ),
                      const SizedBox(height: 8),
                      OutlinedButton(
                        onPressed: _busy
                            ? null
                            : () => ref.read(authProvider.notifier).logout(),
                        child: const Text('Đăng xuất'),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
