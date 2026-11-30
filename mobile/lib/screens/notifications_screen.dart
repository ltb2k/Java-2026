import 'package:material_ui/material_ui.dart';

import '../services/api_service.dart';
import '../widgets/customer_widgets.dart';

class NotificationsScreen extends StatefulWidget {
  const NotificationsScreen({super.key});
  @override
  State<NotificationsScreen> createState() => _NotificationsScreenState();
}

class _NotificationsScreenState extends State<NotificationsScreen> {
  late Future<List<dynamic>> future;
  @override
  void initState() {
    super.initState();
    future = ApiService.instance.alerts();
  }

  Future<void> reload() async {
    setState(() => future = ApiService.instance.alerts());
    try {
      await future;
    } catch (_) {}
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: const Text('Cảnh báo môi trường'),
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
        final items = snapshot.data ?? [];
        return RefreshIndicator(
          onRefresh: reload,
          child: ListView(
            padding: const EdgeInsets.all(16),
            physics: const AlwaysScrollableScrollPhysics(),
            children: [
              if (items.isEmpty)
                const EmptyState(
                  title: 'Chưa có cảnh báo',
                  message: 'Các cảnh báo môi trường sẽ xuất hiện tại đây.',
                  icon: Icons.notifications_none,
                ),
              for (final item in items)
                SectionCard(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Icon(
                            Icons.warning_amber_rounded,
                            color: item['severity'] == 'CRITICAL'
                                ? Colors.red
                                : Colors.orange,
                          ),
                          const SizedBox(width: 10),
                          Expanded(
                            child: Text(
                              '${item['title'] ?? 'Cảnh báo'}',
                              style: Theme.of(context).textTheme.titleMedium,
                            ),
                          ),
                        ],
                      ),
                      const SizedBox(height: 8),
                      Text('${item['message'] ?? ''}'),
                      const SizedBox(height: 8),
                      Text(
                        '${item['room_name'] ?? 'Chưa xác định phòng'} • ${dateLabel(item['created_at'])}',
                      ),
                      Text(
                        item['status'] == 'RESOLVED'
                            ? 'Đã xử lý'
                            : 'Đang theo dõi',
                        style: Theme.of(context).textTheme.bodySmall,
                      ),
                    ],
                  ),
                ),
            ],
          ),
        );
      },
    ),
  );
}
