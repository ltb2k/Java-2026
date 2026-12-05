import 'package:material_ui/material_ui.dart';

String currency(dynamic value) {
  final amount = (num.tryParse('$value') ?? 0).round().toString();
  return '${amount.replaceAllMapped(RegExp(r'(\d)(?=(\d{3})+$)'), (m) => '${m[1]}.')} ₫';
}

String dateLabel(dynamic value) {
  final date = DateTime.tryParse('$value')?.toLocal();
  return date == null
      ? '—'
      : '${date.day.toString().padLeft(2, '0')}/${date.month.toString().padLeft(2, '0')}/${date.year}';
}

String stageLabel(dynamic stage) =>
    const {
      'PREPARATION': 'Chuẩn bị phôi',
      'INCUBATION': 'Ươm tơ',
      'FRUITING': 'Ra quả thể',
      'READY_TO_HARVEST': 'Sẵn sàng thu hoạch',
      'HARVESTED': 'Đã thu hoạch',
      'COMPLETED': 'Hoàn tất',
    }[stage] ??
    '$stage';
String statusLabel(dynamic status) =>
    const {
      'PENDING': 'Chờ duyệt',
      'APPROVED': 'Đã duyệt',
      'ASSIGNED': 'Chờ kích hoạt',
      'ACTIVE': 'Đang hoạt động',
      'COMPLETED': 'Hoàn tất',
      'REJECTED': 'Từ chối',
      'CANCELLED': 'Đã hủy',
    }[status] ??
    '$status';
void feedback(BuildContext context, Object message) =>
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(content: Text('$message')));

class LoadError extends StatelessWidget {
  final Object error;
  final VoidCallback retry;
  const LoadError({super.key, required this.error, required this.retry});
  @override
  Widget build(BuildContext context) => Center(
    child: SingleChildScrollView(
      padding: const EdgeInsets.all(24),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          const Icon(Icons.cloud_off_outlined, size: 48),
          const SizedBox(height: 12),
          Text('$error', textAlign: TextAlign.center),
          const SizedBox(height: 12),
          FilledButton.tonal(onPressed: retry, child: const Text('Thử lại')),
        ],
      ),
    ),
  );
}

class EmptyState extends StatelessWidget {
  final String title;
  final String message;
  final IconData icon;
  const EmptyState({
    super.key,
    required this.title,
    required this.message,
    this.icon = Icons.spa_outlined,
  });
  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.symmetric(vertical: 40, horizontal: 16),
    child: Column(
      children: [
        Icon(icon, size: 48, color: Theme.of(context).colorScheme.primary),
        const SizedBox(height: 16),
        Text(title, style: Theme.of(context).textTheme.titleMedium),
        const SizedBox(height: 8),
        Text(message, textAlign: TextAlign.center),
      ],
    ),
  );
}

class SectionCard extends StatelessWidget {
  final Widget child;
  const SectionCard({super.key, required this.child});
  @override
  Widget build(BuildContext context) => Card(
    elevation: 0,
    color: Colors.white,
    margin: const EdgeInsets.only(bottom: 12),
    shape: RoundedRectangleBorder(
      borderRadius: BorderRadius.circular(18),
      side: const BorderSide(color: Color(0xFFE2EAE5)),
    ),
    child: Padding(padding: const EdgeInsets.all(16), child: child),
  );
}

class SensorPanel extends StatelessWidget {
  final Map<String, dynamic> data;
  const SensorPanel({super.key, required this.data});
  @override
  Widget build(BuildContext context) => Wrap(
    spacing: 10,
    runSpacing: 10,
    children: [
      for (final metric in [
        ('temperature', 'Nhiệt độ', '°C', Icons.thermostat, Colors.orange),
        ('humidity', 'Độ ẩm', '%', Icons.water_drop_outlined, Colors.blue),
        ('light', 'Ánh sáng', 'lux', Icons.light_mode_outlined, Colors.purple),
      ])
        SizedBox(
          width: 140,
          child: SectionCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Icon(metric.$4, color: metric.$5),
                const SizedBox(height: 8),
                Text(
                  '${data[metric.$1]?['value'] ?? '—'} ${data[metric.$1]?['unit'] ?? metric.$3}',
                  style: Theme.of(context).textTheme.titleMedium,
                ),
                Text(metric.$2),
              ],
            ),
          ),
        ),
      SizedBox(
        width: double.infinity,
        child: Text(
          'Cập nhật: ${dateLabel(data['last_updated'])}',
          style: Theme.of(context).textTheme.bodySmall,
        ),
      ),
    ],
  );
}
