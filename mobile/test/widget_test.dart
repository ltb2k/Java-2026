import 'dart:convert';

import 'package:material_ui/material_ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:mobile/main.dart';
import 'package:mobile/screens/browse_screen.dart';
import 'package:mobile/screens/rentals_screen.dart';
import 'package:mobile/services/api_service.dart';
import 'package:shared_preferences/shared_preferences.dart';

void main() {
  setUp(() {
    SharedPreferences.setMockInitialValues({});
    ApiService.instance = ApiService(
      client: MockClient(
        (_) async => http.Response(
          '[]',
          200,
          headers: {'content-type': 'application/json; charset=utf-8'},
        ),
      ),
    );
  });
  testWidgets('login and registration fit a narrow phone with validation', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(320, 720);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    await tester.pumpWidget(const SmartMushroomApp());
    await tester.pumpAndSettle();
    expect(find.text('Smart Mushroom Farm'), findsOneWidget);
    await tester.tap(find.text('Đăng nhập'));
    await tester.pumpAndSettle();
    expect(find.text('Vui lòng nhập email hợp lệ.'), findsOneWidget);
    await tester.ensureVisible(find.text('Chưa có tài khoản? Đăng ký ngay'));
    await tester.tap(find.text('Chưa có tài khoản? Đăng ký ngay'));
    await tester.pumpAndSettle();
    expect(find.text('Nhập lại mật khẩu'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });
  testWidgets(
    'stored customer session opens shell and logout returns to login',
    (tester) async {
      SharedPreferences.setMockInitialValues({'token': 'access'});
      ApiService.instance = ApiService(
        client: MockClient(
          (request) async => http.Response(
            request.url.path.endsWith('/auth/me')
                ? '{"role":"CUSTOMER","full_name":"Khách hàng","email":"customer@farm.test"}'
                : '[]',
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          ),
        ),
      );
      await tester.pumpWidget(const SmartMushroomApp());
      await tester.pumpAndSettle();
      expect(find.byType(NavigationBar), findsOneWidget);
      await tester.tap(find.text('Tài khoản'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Đăng xuất'));
      await tester.pumpAndSettle();
      expect(find.text('Đăng nhập'), findsOneWidget);
      expect(
        (await SharedPreferences.getInstance()).getString('token'),
        isNull,
      );
    },
  );
  testWidgets(
    'rental form sends once and accepts Java camelCase package duration',
    (tester) async {
      var submitted = 0;
      Map<String, dynamic>? payload;
      ApiService.instance = ApiService(
        client: MockClient((request) async {
          if (request.method == 'POST') {
            submitted++;
            payload = jsonDecode(request.body);
            return http.Response('{"id":1}', 201);
          }
          return http.Response(
            '[{"id":7,"name":"Gói nấm","durationDays":45,"price":120000.0,"status":"ACTIVE"}]',
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }),
      );
      await tester.pumpWidget(const MaterialApp(home: BrowseScreen()));
      await tester.pumpAndSettle();
      expect(find.text('45 ngày'), findsOneWidget);
      expect(find.text('120.000 ₫ / khay'), findsOneWidget);
      await tester.tap(find.text('Đăng ký thuê'));
      await tester.pumpAndSettle();
      await tester.ensureVisible(find.text('Gửi yêu cầu thuê'));
      await tester.tap(find.text('Gửi yêu cầu thuê'));
      await tester.pumpAndSettle();
      expect(submitted, 1);
      expect(payload, {'package_id': 7, 'quantity': 1, 'notes': null});
      expect(tester.takeException(), isNull);
    },
  );
  testWidgets(
    'contracts show activation, pending cancel and available report',
    (tester) async {
      ApiService.instance = ApiService(
        client: MockClient(
          (_) async => http.Response(
            '[{"id":1,"package_name":"Gói A","quantity":2,"status":"PENDING"},{"id":2,"package_name":"Gói B","quantity":1,"status":"COMPLETED","report_available":true}]',
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          ),
        ),
      );
      await tester.pumpWidget(const MaterialApp(home: RentalsScreen()));
      await tester.pumpAndSettle();
      expect(find.text('Kích hoạt liên kết khay'), findsOneWidget);
      await tester.scrollUntilVisible(
        find.text('Hủy yêu cầu'),
        250,
        scrollable: find.byType(Scrollable).first,
      );
      expect(find.text('Hủy yêu cầu'), findsOneWidget);
      await tester.scrollUntilVisible(
        find.text('Lưu / chia sẻ báo cáo (.txt)'),
        250,
        scrollable: find.byType(Scrollable).first,
      );
      expect(find.text('Lưu / chia sẻ báo cáo (.txt)'), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );
  testWidgets('expired session on tray detail returns to login', (
    tester,
  ) async {
    SharedPreferences.setMockInitialValues({'token': 'access'});
    ApiService.instance = ApiService(
      client: MockClient((request) async {
        if (request.url.path.endsWith('/auth/me')) {
          return http.Response(
            '{"role":"CUSTOMER","full_name":"Customer"}',
            200,
          );
        }
        if (request.url.path == '/api/trays') {
          return http.Response(
            '[{"id":8,"code":"TRAY-8","growth_day":1,"growth_total_days":30}]',
            200,
          );
        }
        return http.Response('', 401);
      }),
    );
    await tester.pumpWidget(const SmartMushroomApp());
    await tester.pumpAndSettle();
    await tester.tap(find.text('TRAY-8'));
    await tester.pumpAndSettle();
    expect(find.text('Đăng nhập'), findsOneWidget);
    expect(find.byType(NavigationBar), findsNothing);
    expect(
      find.text('Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.'),
      findsOneWidget,
    );
    expect(tester.takeException(), isNull);
  });
}
