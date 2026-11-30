import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:mobile/services/api_service.dart';
import 'package:shared_preferences/shared_preferences.dart';

void main() {
  setUp(() => SharedPreferences.setMockInitialValues({}));

  test(
    'customer login persists token and sends bearer token on next request',
    () async {
      final api = ApiService(
        baseUrl: 'http://farm.test/',
        client: MockClient((request) async {
          if (request.url.path.endsWith('/login')) {
            expect(jsonDecode(request.body), {
              'email': 'customer@farm.test',
              'password': 'secret',
            });
            return http.Response(
              jsonEncode({
                'token': 'access',
                'user': {'role': 'CUSTOMER'},
              }),
              200,
            );
          }
          expect(request.url.path, '/api/auth/me');
          expect(request.headers['Authorization'], 'Bearer access');
          return http.Response('{"role":"CUSTOMER"}', 200);
        }),
      );
      await api.login(' customer@farm.test ', 'secret');
      expect(api.authenticated.value, isTrue);
      expect((await api.me())['role'], 'CUSTOMER');
    },
  );

  test('staff accounts are rejected without persisting their token', () async {
    final api = ApiService(
      client: MockClient(
        (_) async =>
            http.Response('{"token":"staff","user":{"role":"ADMIN"}}', 200),
      ),
    );
    await expectLater(
      api.login('admin@farm.test', 'secret'),
      throwsA(isA<ApiException>()),
    );
    expect((await SharedPreferences.getInstance()).getString('token'), isNull);
  });

  test('rental uses package_id, quantity and trimmed notes, invalid quantities never send', () async {
    var calls = 0;
    final api = ApiService(
      client: MockClient((request) async {
        calls++;
        expect(request.method, 'POST');
        expect(request.url.path, '/api/rentals');
        expect(jsonDecode(request.body), {
          'package_id': 7,
          'quantity': 5,
          'notes': 'Ghi chú',
        });
        return http.Response('{"id":12,"status":"PENDING"}', 201);
      }),
    );
    expect(
      (await api.createRental(
        packageId: 7,
        quantity: 5,
        notes: ' Ghi chú ',
      ))['status'],
      'PENDING',
    );
    for (final quantity in [0, 6]) {
      await expectLater(
        api.createRental(packageId: 7, quantity: quantity),
        throwsA(isA<ApiException>()),
      );
    }
    expect(calls, 1);
  });

  test('link and cancel use the existing Java endpoints', () async {
    final paths = <String>[];
    final api = ApiService(
      client: MockClient((request) async {
        paths.add(request.url.path);
        expect(request.method, 'POST');
        if (request.url.path.endsWith('/link')) {
          expect(jsonDecode(request.body), {'code': 'ABCD1234'});
        }
        return http.Response('{"rental":{"id":3}}', 200);
      }),
    );
    await api.linkTray(' ABCD1234 ');
    await api.cancelRental(3);
    expect(paths, ['/api/rentals/link', '/api/rentals/3/cancel']);
  });

  test('sensor query is scoped to selected tray room', () async {
    final api = ApiService(
      client: MockClient((request) async {
        expect(request.url.path, '/api/sensors/latest');
        expect(request.url.queryParameters, {'room_id': '9'});
        return http.Response('{"temperature":{"value":26.5}}', 200);
      }),
    );
    expect((await api.latestSensors(roomId: 9))['temperature']['value'], 26.5);
  });

  test(
    '401 with HTML body ends session and preserves unrelated preferences',
    () async {
      SharedPreferences.setMockInitialValues({
        'token': 'expired',
        'theme': 'dark',
        'user': '{}',
      });
      final api = ApiService(
        client: MockClient(
          (_) async => http.Response('<html>Unauthorized</html>', 401),
        ),
      );
      api.authenticated.value = true;
      await expectLater(
        api.me(),
        throwsA(isA<ApiException>().having((e) => e.statusCode, 'status', 401)),
      );
      expect(api.authenticated.value, isFalse);
      final prefs = await SharedPreferences.getInstance();
      expect(prefs.getString('token'), isNull);
      expect(prefs.getString('theme'), 'dark');
    },
  );

  test('temporary network failure keeps stored session for retry', () async {
    SharedPreferences.setMockInitialValues({'token': 'valid'});
    final api = ApiService(
      client: MockClient((_) async => throw http.ClientException('offline')),
    );
    await expectLater(api.currentUser(), throwsA(isA<ApiException>()));
    expect((await SharedPreferences.getInstance()).getString('token'), 'valid');
  });

  test('report keeps Vietnamese text from plain text response', () async {
    final report = 'Báo cáo hợp đồng #1\nSản lượng: 2,5 kg';
    final api = ApiService(
      client: MockClient((request) async {
        expect(request.url.path, '/api/rentals/1/report');
        return http.Response.bytes(
          utf8.encode(report),
          200,
          headers: {'content-type': 'text/plain;charset=UTF-8'},
        );
      }),
    );
    expect(await api.rentalReport(1), report);
  });

  test(
    'validation messages and non-JSON gateway errors are readable',
    () async {
      var first = true;
      final api = ApiService(
        client: MockClient((_) async {
          if (first) {
            first = false;
            return http.Response('{"errors":{"quantity":"1-5"}}', 400);
          }
          return http.Response('<html>bad gateway</html>', 502);
        }),
      );
      await expectLater(
        api.me(),
        throwsA(isA<ApiException>().having((e) => e.message, 'message', '1-5')),
      );
      await expectLater(
        api.me(),
        throwsA(isA<ApiException>().having((e) => e.statusCode, 'status', 502)),
      );
    },
  );
}
