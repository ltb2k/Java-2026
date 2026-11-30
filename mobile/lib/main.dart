import 'package:material_ui/material_ui.dart';

import 'screens/login_screen.dart';
import 'screens/shell_screen.dart';
import 'services/api_service.dart';
import 'widgets/customer_widgets.dart';

void main() => runApp(const SmartMushroomApp());

class SmartMushroomApp extends StatelessWidget {
  const SmartMushroomApp({super.key});
  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'Mushroom Farm',
    debugShowCheckedModeBanner: false,
    theme: ThemeData(
      colorScheme: ColorScheme.fromSeed(seedColor: const Color(0xFF087F5B)),
      scaffoldBackgroundColor: const Color(0xFFF4F7F5),
      useMaterial3: true,
      appBarTheme: const AppBarTheme(
        backgroundColor: Color(0xFFF4F7F5),
        centerTitle: false,
      ),
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        fillColor: Colors.white,
        border: OutlineInputBorder(borderRadius: BorderRadius.circular(12)),
      ),
    ),
    home: const SessionGate(),
  );
}

class SessionGate extends StatefulWidget {
  const SessionGate({super.key});
  @override
  State<SessionGate> createState() => _SessionGateState();
}

class _SessionGateState extends State<SessionGate> {
  final api = ApiService.instance;
  bool checking = true;
  Object? error;
  @override
  void initState() {
    super.initState();
    api.authenticated.addListener(_changed);
    _restore();
  }

  void _changed() {
    if (!mounted) return;
    setState(() {});
    if (!api.authenticated.value) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) Navigator.of(context).popUntil((route) => route.isFirst);
      });
    }
  }

  Future<void> _restore() async {
    setState(() {
      checking = true;
      error = null;
    });
    try {
      await api.currentUser();
    } catch (e) {
      error = e;
    }
    if (mounted) setState(() => checking = false);
  }

  @override
  void dispose() {
    api.authenticated.removeListener(_changed);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    if (checking) {
      return const Scaffold(body: Center(child: CircularProgressIndicator()));
    }
    if (error != null) {
      return Scaffold(
        body: LoadError(error: error!, retry: _restore),
      );
    }
    return api.authenticated.value ? const ShellScreen() : const LoginScreen();
  }
}
