import 'package:material_ui/material_ui.dart';

import '../services/api_service.dart';
import 'browse_screen.dart';
import 'home_screen.dart';
import 'rentals_screen.dart';
import 'notifications_screen.dart';
import 'profile_screen.dart';

class ShellScreen extends StatefulWidget {
  const ShellScreen({super.key});
  @override
  State<ShellScreen> createState() => _ShellScreenState();
}

class _ShellScreenState extends State<ShellScreen> {
  int index = 0;
  int revision = 0;
  void _rented() => setState(() {
    revision++;
    index = 2;
  });
  void _linked() => setState(() {
    revision++;
    index = 0;
  });
  @override
  Widget build(BuildContext context) {
    final pages = [
      const HomeScreen(),
      BrowseScreen(onCreated: _rented),
      RentalsScreen(onLinked: _linked),
      const NotificationsScreen(),
      ProfileScreen(onLogout: ApiService.instance.logout),
    ];
    return Scaffold(
      body: KeyedSubtree(
        key: ValueKey('$index-$revision'),
        child: pages[index],
      ),
      bottomNavigationBar: NavigationBar(
        selectedIndex: index,
        onDestinationSelected: (i) => setState(() => index = i),
        destinations: const [
          NavigationDestination(
            icon: Icon(Icons.spa_outlined),
            label: 'Khay nấm',
          ),
          NavigationDestination(
            icon: Icon(Icons.storefront_outlined),
            label: 'Gói thuê',
          ),
          NavigationDestination(
            icon: Icon(Icons.receipt_long_outlined),
            label: 'Hợp đồng',
          ),
          NavigationDestination(
            icon: Icon(Icons.notifications_outlined),
            label: 'Cảnh báo',
          ),
          NavigationDestination(
            icon: Icon(Icons.person_outline),
            label: 'Tài khoản',
          ),
        ],
      ),
    );
  }
}
