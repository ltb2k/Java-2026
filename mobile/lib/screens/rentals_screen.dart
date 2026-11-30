import 'dart:convert';

import 'package:material_ui/material_ui.dart';
import 'package:share_plus/share_plus.dart';

import '../services/api_service.dart';
import '../widgets/customer_widgets.dart';

class RentalsScreen extends StatefulWidget {
  final VoidCallback? onLinked;
  const RentalsScreen({super.key, this.onLinked});
  @override
  State<RentalsScreen> createState() => _RentalsScreenState();
}

class _RentalsScreenState extends State<RentalsScreen> {
  final api = ApiService.instance;
  final code = TextEditingController();
  late Future<List<dynamic>> future;
  bool linking = false;
  final Set<int> busy = {};
  Object? linkError;
  @override
  void initState() {
    super.initState();
    future = api.rentals();
  }

  @override
  void dispose() {
    code.dispose();
    super.dispose();
  }

  Future<void> reload() async {
    setState(() => future = api.rentals());
    try {
      await future;
    } catch (_) {}
  }

  Future<void> link() async {
    if (linking || code.text.trim().isEmpty) return;
    setState(() {
      linking = true;
      linkError = null;
    });
    try {
      await api.linkTray(code.text);
      if (!mounted) return;
      code.clear();
      feedback(context, 'Liên kết thành công. Hợp đồng đã được kích hoạt.');
      if (widget.onLinked != null) {
        widget.onLinked!();
      } else {
        await reload();
      }
    } catch (e) {
      if (mounted) setState(() => linkError = e);
    } finally {
      if (mounted) setState(() => linking = false);
    }
  }

  Future<void> cancel(int id) async {
    final accepted = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text('Hủy yêu cầu #$id?'),
        content: const Text('Bạn có thể đăng ký lại gói thuê sau khi hủy.'),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: const Text('Giữ yêu cầu'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('Hủy yêu cầu'),
          ),
        ],
      ),
    );
    if (accepted != true || !mounted || busy.contains(id)) return;
    setState(() => busy.add(id));
    try {
      await api.cancelRental(id);
      if (!mounted) return;
      feedback(context, 'Đã hủy yêu cầu thuê.');
      await reload();
    } catch (e) {
      if (mounted) feedback(context, e);
    } finally {
      if (mounted) setState(() => busy.remove(id));
    }
  }

  Future<void> report(int id, BuildContext buttonContext) async {
    if (busy.contains(id)) return;
    final box = buttonContext.findRenderObject() as RenderBox?;
    final origin = box == null
        ? null
        : box.localToGlobal(Offset.zero) & box.size;
    setState(() => busy.add(id));
    try {
      final text = await api.rentalReport(id);
      if (!mounted) return;
      await SharePlus.instance.share(
        ShareParams(
          title: 'Báo cáo hợp đồng #$id',
          files: [XFile.fromData(utf8.encode(text), mimeType: 'text/plain')],
          fileNameOverrides: ['hop-dong-$id.txt'],
          sharePositionOrigin: origin,
        ),
      );
    } catch (e) {
      if (mounted) feedback(context, e);
    } finally {
      if (mounted) setState(() => busy.remove(id));
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: const Text('Hợp đồng thuê'),
      actions: [
        IconButton(
          onPressed: reload,
          tooltip: 'Làm mới',
          icon: const Icon(Icons.refresh),
        ),
      ],
    ),
    body: RefreshIndicator(
      onRefresh: reload,
      child: ListView(
        padding: const EdgeInsets.all(16),
        physics: const AlwaysScrollableScrollPhysics(),
        children: [
          SectionCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Text(
                  'Kích hoạt khay của bạn',
                  style: Theme.of(context).textTheme.titleLarge,
                ),
                const SizedBox(height: 8),
                const Text(
                  'Nhập mã được cấp sau khi nhân viên phân bổ khay. Mã có hiệu lực 24 giờ và chỉ dùng một lần.',
                ),
                const SizedBox(height: 16),
                TextField(
                  controller: code,
                  enabled: !linking,
                  textCapitalization: TextCapitalization.characters,
                  onChanged: (_) => setState(() {}),
                  decoration: const InputDecoration(
                    labelText: 'Mã liên kết',
                    prefixIcon: Icon(Icons.link),
                  ),
                ),
                if (linkError != null)
                  Padding(
                    padding: const EdgeInsets.only(top: 8),
                    child: Text(
                      '$linkError',
                      style: TextStyle(
                        color: Theme.of(context).colorScheme.error,
                      ),
                    ),
                  ),
                const SizedBox(height: 12),
                FilledButton(
                  onPressed: linking || code.text.trim().isEmpty ? null : link,
                  child: Text(
                    linking ? 'Đang kích hoạt…' : 'Kích hoạt liên kết khay',
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(height: 8),
          Text(
            'Lịch sử hợp đồng',
            style: Theme.of(context).textTheme.titleLarge,
          ),
          const SizedBox(height: 12),
          FutureBuilder<List<dynamic>>(
            future: future,
            builder: (context, snapshot) {
              if (snapshot.connectionState != ConnectionState.done) {
                return const Center(child: CircularProgressIndicator());
              }
              if (snapshot.hasError) {
                return LoadError(error: snapshot.error!, retry: reload);
              }
              final items = snapshot.data ?? [];
              if (items.isEmpty) {
                return const EmptyState(
                  title: 'Chưa có hợp đồng',
                  message: 'Đăng ký một gói thuê để bắt đầu.',
                  icon: Icons.receipt_long_outlined,
                );
              }
              return Column(
                children: [
                  for (final item in items)
                    rentalCard(Map<String, dynamic>.from(item as Map)),
                ],
              );
            },
          ),
        ],
      ),
    ),
  );
  Widget rentalCard(Map<String, dynamic> rental) {
    final id = (rental['id'] as num).toInt();
    final trays = rental['trays'] as List? ?? [];
    return SectionCard(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            '#$id • ${rental['package_name'] ?? ''}',
            style: Theme.of(context).textTheme.titleMedium,
          ),
          const SizedBox(height: 8),
          Align(
            alignment: Alignment.centerLeft,
            child: Chip(label: Text(statusLabel(rental['status']))),
          ),
          Text(
            'Số lượng: ${rental['quantity']} khay • ${rental['duration_days'] ?? '—'} ngày',
          ),
          Text('Đơn giá: ${currency(rental['package_price'])} / khay'),
          Text('Ngày tạo: ${dateLabel(rental['created_at'])}'),
          if (rental['start_date'] != null)
            Text(
              'Thời hạn: ${dateLabel(rental['start_date'])} – ${dateLabel(rental['end_date'])}',
            ),
          if (rental['notes'] != null && '${rental['notes']}'.isNotEmpty)
            Text('Ghi chú: ${rental['notes']}'),
          if (rental['rejection_reason'] != null)
            Text('Lý do: ${rental['rejection_reason']}'),
          if (trays.isNotEmpty)
            Text('Khay: ${trays.map((t) => t['code']).join(', ')}'),
          if (rental['active_link_code'] != null) ...[
            const Divider(),
            SelectableText('Mã liên kết: ${rental['active_link_code']}'),
            if (rental['link_code_expires_at'] != null)
              Text('Hết hạn: ${dateLabel(rental['link_code_expires_at'])}'),
          ],
          if (rental['status'] == 'PENDING')
            Align(
              alignment: Alignment.centerRight,
              child: TextButton(
                onPressed: busy.contains(id) ? null : () => cancel(id),
                child: const Text('Hủy yêu cầu'),
              ),
            ),
          if (rental['report_available'] == true)
            Builder(
              builder: (ctx) => OutlinedButton.icon(
                onPressed: busy.contains(id) ? null : () => report(id, ctx),
                icon: const Icon(Icons.ios_share),
                label: const Text('Lưu / chia sẻ báo cáo (.txt)'),
              ),
            ),
          if (busy.contains(id)) const LinearProgressIndicator(),
        ],
      ),
    );
  }
}
