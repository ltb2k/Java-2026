import 'package:material_ui/material_ui.dart';

import '../services/api_service.dart';
import '../widgets/customer_widgets.dart';

class ProfileScreen extends StatefulWidget {
  final Future<void> Function() onLogout;
  const ProfileScreen({super.key, required this.onLogout});
  @override
  State<ProfileScreen> createState() => _ProfileScreenState();
}

class _ProfileScreenState extends State<ProfileScreen> {
  late Future<Map<String, dynamic>> future;
  bool busy = false;
  @override
  void initState() {
    super.initState();
    future = ApiService.instance.me();
  }

  void reload() => setState(() => future = ApiService.instance.me());
  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Tài khoản')),
    body: FutureBuilder<Map<String, dynamic>>(
      future: future,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return const Center(child: CircularProgressIndicator());
        }
        if (snapshot.hasError) {
          return LoadError(error: snapshot.error!, retry: reload);
        }
        final user = snapshot.data!;
        return ListView(
          padding: const EdgeInsets.all(20),
          children: [
            const CircleAvatar(
              radius: 36,
              child: Icon(Icons.person_outline, size: 40),
            ),
            const SizedBox(height: 20),
            SectionCard(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    '${user['full_name'] ?? user['name'] ?? ''}',
                    style: Theme.of(context).textTheme.headlineSmall,
                  ),
                  const SizedBox(height: 8),
                  Text('${user['email'] ?? ''}'),
                  const SizedBox(height: 8),
                  const Text('Khách hàng'),
                  Text('Trạng thái: ${statusLabel(user['status'])}'),
                ],
              ),
            ),
            OutlinedButton.icon(
              onPressed: busy
                  ? null
                  : () async {
                      final updated = await Navigator.of(context).push<bool>(
                        MaterialPageRoute(
                          builder: (_) => ProfileEditScreen(
                            fullName: '${user['full_name'] ?? ''}',
                          ),
                        ),
                      );
                      if (updated == true && mounted) reload();
                    },
              icon: const Icon(Icons.edit_outlined),
              label: const Text('Cập nhật họ tên'),
            ),
            OutlinedButton.icon(
              onPressed: busy
                  ? null
                  : () => Navigator.of(context).push(
                      MaterialPageRoute<void>(
                        builder: (_) => const PasswordScreen(),
                      ),
                    ),
              icon: const Icon(Icons.lock_outline),
              label: const Text('Đổi mật khẩu'),
            ),
            const SizedBox(height: 24),
            FilledButton.tonal(
              onPressed: busy
                  ? null
                  : () async {
                      setState(() => busy = true);
                      try {
                        await widget.onLogout();
                      } catch (e) {
                        if (context.mounted) feedback(context, e);
                      } finally {
                        if (mounted) setState(() => busy = false);
                      }
                    },
              child: const Text('Đăng xuất'),
            ),
          ],
        );
      },
    ),
  );
}

class ProfileEditScreen extends StatefulWidget {
  final String fullName;
  const ProfileEditScreen({super.key, required this.fullName});
  @override
  State<ProfileEditScreen> createState() => _ProfileEditScreenState();
}

class _ProfileEditScreenState extends State<ProfileEditScreen> {
  late final TextEditingController name = TextEditingController(
    text: widget.fullName,
  );
  final form = GlobalKey<FormState>();
  bool busy = false;
  Object? error;
  @override
  void dispose() {
    name.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Cập nhật họ tên')),
    body: SingleChildScrollView(
      padding: const EdgeInsets.all(20),
      child: Form(
        key: form,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            TextFormField(
              controller: name,
              enabled: !busy,
              decoration: const InputDecoration(labelText: 'Họ và tên'),
              validator: (v) => v == null || v.trim().isEmpty
                  ? 'Vui lòng nhập họ tên.'
                  : null,
            ),
            if (error != null)
              Text(
                '$error',
                style: TextStyle(color: Theme.of(context).colorScheme.error),
              ),
            const SizedBox(height: 20),
            FilledButton(
              onPressed: busy
                  ? null
                  : () async {
                      if (!form.currentState!.validate()) return;
                      setState(() {
                        busy = true;
                        error = null;
                      });
                      try {
                        await ApiService.instance.updateMe(name.text);
                        if (context.mounted) Navigator.pop(context, true);
                      } catch (e) {
                        if (mounted) setState(() => error = e);
                      } finally {
                        if (mounted) setState(() => busy = false);
                      }
                    },
              child: Text(busy ? 'Đang lưu…' : 'Lưu thay đổi'),
            ),
          ],
        ),
      ),
    ),
  );
}

class PasswordScreen extends StatefulWidget {
  const PasswordScreen({super.key});
  @override
  State<PasswordScreen> createState() => _PasswordScreenState();
}

class _PasswordScreenState extends State<PasswordScreen> {
  final form = GlobalKey<FormState>();
  final current = TextEditingController();
  final next = TextEditingController();
  final confirm = TextEditingController();
  bool busy = false;
  Object? error;
  @override
  void dispose() {
    current.dispose();
    next.dispose();
    confirm.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Đổi mật khẩu')),
    body: SingleChildScrollView(
      padding: const EdgeInsets.all(20),
      child: Form(
        key: form,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            TextFormField(
              controller: current,
              enabled: !busy,
              obscureText: true,
              decoration: const InputDecoration(labelText: 'Mật khẩu hiện tại'),
              validator: (v) => v == null || v.isEmpty
                  ? 'Vui lòng nhập mật khẩu hiện tại.'
                  : null,
            ),
            const SizedBox(height: 16),
            TextFormField(
              controller: next,
              enabled: !busy,
              obscureText: true,
              decoration: const InputDecoration(labelText: 'Mật khẩu mới'),
              validator: (v) => v == null || v.length < 6
                  ? 'Mật khẩu cần ít nhất 6 ký tự.'
                  : null,
            ),
            const SizedBox(height: 16),
            TextFormField(
              controller: confirm,
              enabled: !busy,
              obscureText: true,
              decoration: const InputDecoration(
                labelText: 'Xác nhận mật khẩu mới',
              ),
              validator: (v) =>
                  v != next.text ? 'Mật khẩu xác nhận chưa khớp.' : null,
            ),
            const SizedBox(height: 16),
            if (error != null)
              Text(
                '$error',
                style: TextStyle(color: Theme.of(context).colorScheme.error),
              ),
            FilledButton(
              onPressed: busy
                  ? null
                  : () async {
                      if (!form.currentState!.validate()) return;
                      setState(() {
                        busy = true;
                        error = null;
                      });
                      try {
                        await ApiService.instance.changePassword(
                          current.text,
                          next.text,
                        );
                        if (!context.mounted) return;
                        feedback(context, 'Đã đổi mật khẩu thành công.');
                        Navigator.pop(context);
                      } catch (e) {
                        if (mounted) setState(() => error = e);
                      } finally {
                        if (mounted) setState(() => busy = false);
                      }
                    },
              child: Text(busy ? 'Đang lưu…' : 'Đổi mật khẩu'),
            ),
          ],
        ),
      ),
    ),
  );
}
