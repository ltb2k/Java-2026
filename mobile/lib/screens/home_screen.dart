import 'package:material_ui/material_ui.dart';

import '../services/api_service.dart';
import '../widgets/customer_widgets.dart';
import 'tray_detail_screen.dart';

class HomeScreen extends StatefulWidget {
  const HomeScreen({super.key});
  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  final api = ApiService.instance;
  late Future<List<dynamic>> future;
  @override
  void initState() {
    super.initState();
    future = api.myTrays();
  }

  Future<void> reload() async {
    setState(() => future = api.myTrays());
    try {
      await future;
    } catch (_) {
      /* FutureBuilder displays the error. */
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: const Text('Khay nấm của tôi'),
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
        final trays = snapshot.data ?? [];
        return RefreshIndicator(
          onRefresh: reload,
          child: ListView(
            padding: const EdgeInsets.all(16),
            physics: const AlwaysScrollableScrollPhysics(),
            children: [
              SectionCard(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      'Vườn nấm của bạn',
                      style: Theme.of(context).textTheme.headlineSmall,
                    ),
                    const SizedBox(height: 8),
                    Text('${trays.length} khay đang theo dõi'),
                    const Text(
                      'Mở từng khay để xem môi trường phòng và nhật ký sinh trưởng.',
                    ),
                  ],
                ),
              ),
              if (trays.isEmpty)
                const EmptyState(
                  title: 'Chưa có khay đang kích hoạt',
                  message: 'Chọn gói thuê, chờ phân bổ khay rồi nhập mã liên kết trong mục Hợp đồng.',
                ),
              for (final raw in trays)
                _trayCard(Map<String, dynamic>.from(raw as Map)),
            ],
          ),
        );
      },
    ),
  );
  Widget _trayCard(Map<String, dynamic> tray) {
    final day = (tray['growth_day'] as num?)?.toDouble() ?? 0;
    final total = (tray['growth_total_days'] as num?)?.toDouble() ?? 0;
    return SectionCard(
      child: InkWell(
        borderRadius: BorderRadius.circular(12),
        onTap: () => Navigator.of(context).push(
          MaterialPageRoute<void>(builder: (_) => TrayDetailScreen(tray: tray)),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                const Icon(Icons.spa, color: Color(0xFF087F5B)),
                const SizedBox(width: 12),
                Expanded(
                  child: Text(
                    '${tray['code']}',
                    style: Theme.of(context).textTheme.titleLarge,
                  ),
                ),
                const Icon(Icons.chevron_right),
              ],
            ),
            const SizedBox(height: 12),
            Text(
              '${tray['mushroom_variety'] ?? 'Nấm'} • ${tray['room_name'] ?? 'Chưa có phòng'}',
            ),
            const SizedBox(height: 8),
            Text(stageLabel(tray['growth_stage'])),
            const SizedBox(height: 10),
            LinearProgressIndicator(
              value: total > 0 ? (day / total).clamp(0.0, 1.0) : 0,
              minHeight: 6,
              borderRadius: BorderRadius.circular(8),
            ),
            const SizedBox(height: 8),
            Text('Ngày ${day.toInt()}/${total.toInt()}'),
          ],
        ),
      ),
    );
  }
}
