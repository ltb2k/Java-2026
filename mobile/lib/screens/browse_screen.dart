import 'package:material_ui/material_ui.dart';

import '../services/api_service.dart';
import '../widgets/customer_widgets.dart';

class BrowseScreen extends StatefulWidget {
  final VoidCallback? onCreated;
  const BrowseScreen({super.key, this.onCreated});
  @override
  State<BrowseScreen> createState() => _BrowseScreenState();
}

class _BrowseScreenState extends State<BrowseScreen> {
  late Future<List<dynamic>> future;
  @override
  void initState() {
    super.initState();
    future = ApiService.instance.packages();
  }

  Future<void> reload() async {
    setState(() => future = ApiService.instance.packages());
    try {
      await future;
    } catch (_) {}
  }

  Future<void> rent(Map<String, dynamic> pkg) async {
    final created = await showModalBottomSheet<bool>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (_) => RentalForm(package: pkg),
    );
    if (created == true && mounted) {
      feedback(
        context,
        'Đã gửi yêu cầu thuê. Nhân viên sẽ duyệt và phân bổ khay.',
      );
      widget.onCreated?.call();
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: const Text('Gói thuê nấm'),
      actions: [
        IconButton(
          onPressed: reload,
          tooltip: 'Làm mới',
          icon: const Icon(Icons.refresh),
        ),
      ],
    ),
    body: FutureBuilder<List<dynamic>>(
      future: future,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return const Center(child: CircularProgressIndicator());
        }
        if (snapshot.hasError) {
          return LoadError(error: snapshot.error!, retry: reload);
        }
        final packages = snapshot.data ?? [];
        return RefreshIndicator(
          onRefresh: reload,
          child: ListView(
            padding: const EdgeInsets.all(16),
            physics: const AlwaysScrollableScrollPhysics(),
            children: [
              const Text(
                'Chọn gói phù hợp. Bạn có thể gửi yêu cầu thuê từ 1 đến 5 khay.',
                style: TextStyle(fontSize: 16),
              ),
              const SizedBox(height: 16),
              if (packages.isEmpty)
                const EmptyState(
                  title: 'Chưa có gói thuê',
                  message: 'Hiện chưa có gói hoạt động. Kéo xuống để làm mới.',
                  icon: Icons.storefront_outlined,
                ),
              for (final raw in packages)
                _packageCard(Map<String, dynamic>.from(raw as Map)),
            ],
          ),
        );
      },
    ),
  );
  Widget _packageCard(Map<String, dynamic> pkg) => SectionCard(
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        const Icon(Icons.eco_outlined, size: 32, color: Color(0xFF087F5B)),
        const SizedBox(height: 12),
        Text('${pkg['name']}', style: Theme.of(context).textTheme.titleLarge),
        const SizedBox(height: 8),
        Text(
          '${currency(pkg['price'])} / khay',
          style: const TextStyle(
            fontSize: 22,
            fontWeight: FontWeight.bold,
            color: Color(0xFF087F5B),
          ),
        ),
        Text('${pkg['durationDays'] ?? pkg['duration_days'] ?? '—'} ngày'),
        const SizedBox(height: 12),
        Text('${pkg['description'] ?? ''}'),
        const SizedBox(height: 16),
        SizedBox(
          width: double.infinity,
          child: FilledButton(
            onPressed: () => rent(pkg),
            child: const Text('Đăng ký thuê'),
          ),
        ),
      ],
    ),
  );
}

class RentalForm extends StatefulWidget {
  final Map<String, dynamic> package;
  const RentalForm({super.key, required this.package});
  @override
  State<RentalForm> createState() => _RentalFormState();
}

class _RentalFormState extends State<RentalForm> {
  int quantity = 1;
  final notes = TextEditingController();
  bool busy = false;
  Object? error;
  @override
  void dispose() {
    notes.dispose();
    super.dispose();
  }

  Future<void> submit() async {
    if (busy) return;
    setState(() {
      busy = true;
      error = null;
    });
    try {
      await ApiService.instance.createRental(
        packageId: (widget.package['id'] as num).toInt(),
        quantity: quantity,
        notes: notes.text,
      );
      if (mounted) Navigator.pop(context, true);
    } catch (e) {
      if (mounted) setState(() => error = e);
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => PopScope(
    canPop: !busy,
    child: Padding(
      padding: EdgeInsets.only(bottom: MediaQuery.viewInsetsOf(context).bottom),
      child: SingleChildScrollView(
        padding: const EdgeInsets.all(24),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(
              'Đăng ký ${widget.package['name']}',
              style: Theme.of(context).textTheme.titleLarge,
            ),
            const SizedBox(height: 16),
            DropdownButtonFormField<int>(
              initialValue: quantity,
              decoration: const InputDecoration(labelText: 'Số lượng khay'),
              items: [
                for (var i = 1; i <= 5; i++)
                  DropdownMenuItem(value: i, child: Text('$i khay')),
              ],
              onChanged: busy ? null : (v) => setState(() => quantity = v ?? 1),
            ),
            const SizedBox(height: 16),
            TextField(
              controller: notes,
              enabled: !busy,
              maxLines: 3,
              decoration: const InputDecoration(
                labelText: 'Ghi chú cho nhân viên',
              ),
            ),
            const SizedBox(height: 16),
            Text(
              'Tổng tiền dự kiến: ${currency((num.tryParse('${widget.package['price']}') ?? 0) * quantity)}',
              style: Theme.of(context).textTheme.titleMedium,
            ),
            const SizedBox(height: 8),
            const Text(
              'Yêu cầu sẽ được duyệt trước khi phân bổ và kích hoạt khay.',
            ),
            if (error != null)
              Padding(
                padding: const EdgeInsets.only(top: 12),
                child: Text(
                  '$error',
                  style: TextStyle(color: Theme.of(context).colorScheme.error),
                ),
              ),
            const SizedBox(height: 20),
            FilledButton(
              onPressed: busy ? null : submit,
              child: Text(busy ? 'Đang gửi…' : 'Gửi yêu cầu thuê'),
            ),
          ],
        ),
      ),
    ),
  );
}
