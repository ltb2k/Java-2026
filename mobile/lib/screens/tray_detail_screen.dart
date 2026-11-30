import 'package:material_ui/material_ui.dart';

import '../services/api_service.dart';
import '../widgets/customer_widgets.dart';

class TrayDetailScreen extends StatefulWidget {
  final Map<String, dynamic> tray;
  const TrayDetailScreen({super.key, required this.tray});
  @override
  State<TrayDetailScreen> createState() => _TrayDetailScreenState();
}

class _TrayDetailScreenState extends State<TrayDetailScreen> {
  final api = ApiService.instance;
  late Future<Map<String, dynamic>> trayFuture;
  @override
  void initState() {
    super.initState();
    trayFuture = api.tray((widget.tray['id'] as num).toInt());
  }

  Future<void> reload() async {
    setState(() => trayFuture = api.tray((widget.tray['id'] as num).toInt()));
    try {
      await trayFuture;
    } catch (_) {}
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: Text('Khay ${widget.tray['code']}'),
      actions: [
        IconButton(
          onPressed: reload,
          tooltip: 'Làm mới',
          icon: const Icon(Icons.refresh),
        ),
      ],
    ),
    body: FutureBuilder<Map<String, dynamic>>(
      future: trayFuture,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return const Center(child: CircularProgressIndicator());
        }
        if (snapshot.hasError) {
          return LoadError(error: snapshot.error!, retry: reload);
        }
        final tray = snapshot.data!;
        return TrayContent(key: ObjectKey(tray), tray: tray, reload: reload);
      },
    ),
  );
}

class TrayContent extends StatefulWidget {
  final Map<String, dynamic> tray;
  final Future<void> Function() reload;
  const TrayContent({super.key, required this.tray, required this.reload});
  @override
  State<TrayContent> createState() => _TrayContentState();
}

class _TrayContentState extends State<TrayContent> {
  late Future<Map<String, dynamic>>? sensors;
  late Future<List<dynamic>> logs;
  @override
  void initState() {
    super.initState();
    final room = widget.tray['room_id'] as num?;
    sensors = room == null
        ? null
        : ApiService.instance.latestSensors(roomId: room.toInt());
    logs = ApiService.instance.growthLogs((widget.tray['id'] as num).toInt());
  }

  @override
  Widget build(BuildContext context) {
    final tray = widget.tray;
    return RefreshIndicator(
      onRefresh: widget.reload,
      child: ListView(
        padding: const EdgeInsets.all(16),
        physics: const AlwaysScrollableScrollPhysics(),
        children: [
          SectionCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  '${tray['mushroom_variety'] ?? 'Nấm'}',
                  style: Theme.of(context).textTheme.titleLarge,
                ),
                const SizedBox(height: 8),
                Text('Phòng: ${tray['room_name'] ?? 'Chưa phân bổ'}'),
                Text('Giai đoạn: ${stageLabel(tray['growth_stage'])}'),
                Text(
                  'Ngày ${tray['growth_day'] ?? 0}/${tray['growth_total_days'] ?? '—'}',
                ),
              ],
            ),
          ),
          Text(
            'Môi trường phòng',
            style: Theme.of(context).textTheme.titleLarge,
          ),
          const SizedBox(height: 12),
          if (sensors == null)
            const Text('Khay chưa có phòng để theo dõi cảm biến.')
          else
            FutureBuilder<Map<String, dynamic>>(
              future: sensors,
              builder: (context, snapshot) {
                if (snapshot.connectionState != ConnectionState.done) {
                  return const LinearProgressIndicator();
                }
                if (snapshot.hasError) {
                  return LoadError(
                    error: snapshot.error!,
                    retry: () => setState(
                      () => sensors = ApiService.instance.latestSensors(
                        roomId: (tray['room_id'] as num).toInt(),
                      ),
                    ),
                  );
                }
                return SensorPanel(data: snapshot.data ?? {});
              },
            ),
          const SizedBox(height: 24),
          Text(
            'Nhật ký sinh trưởng',
            style: Theme.of(context).textTheme.titleLarge,
          ),
          const SizedBox(height: 12),
          FutureBuilder<List<dynamic>>(
            future: logs,
            builder: (context, snapshot) {
              if (snapshot.connectionState != ConnectionState.done) {
                return const LinearProgressIndicator();
              }
              if (snapshot.hasError) {
                return LoadError(
                  error: snapshot.error!,
                  retry: () => setState(
                    () => logs = ApiService.instance.growthLogs(
                      (tray['id'] as num).toInt(),
                    ),
                  ),
                );
              }
              final items = snapshot.data ?? [];
              if (items.isEmpty) {
                return const Text('Chưa có nhật ký sinh trưởng.');
              }
              return Column(
                children: [
                  for (final item in items)
                    SectionCard(
                      child: ListTile(
                        contentPadding: EdgeInsets.zero,
                        leading: const Icon(Icons.timeline),
                        title: Text(stageLabel(item['stage'])),
                        subtitle: Text(
                          '${item['notes'] ?? ''}\n${item['recorder_name'] ?? ''} • ${dateLabel(item['created_at'])}',
                        ),
                      ),
                    ),
                ],
              );
            },
          ),
        ],
      ),
    );
  }
}
