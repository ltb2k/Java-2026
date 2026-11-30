import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;
import 'package:shared_preferences/shared_preferences.dart';

class ApiException implements Exception {
  final String message;
  final int? statusCode;
  const ApiException(this.message, [this.statusCode]);
  @override
  String toString() => message;
}

class ApiService {
  static ApiService instance = ApiService();
  static const configuredUrl = String.fromEnvironment('API_URL');
  static String get defaultBaseUrl => configuredUrl.isNotEmpty
      ? configuredUrl
      : (!kIsWeb && defaultTargetPlatform == TargetPlatform.android
            ? 'http://10.0.2.2:5001/api'
            : 'http://localhost:5001/api');

  final http.Client _client;
  final String baseUrl;
  final Duration timeout;
  final ValueNotifier<bool> authenticated = ValueNotifier(false);
  final ValueNotifier<String?> sessionMessage = ValueNotifier(null);
  ApiService({
    http.Client? client,
    String? baseUrl,
    this.timeout = const Duration(seconds: 15),
  }) : _client = client ?? http.Client(),
       baseUrl = _normalize(baseUrl ?? defaultBaseUrl);

  static String _normalize(String url) {
    final clean = url.trim().replaceAll(RegExp(r'/+$'), '');
    return clean.endsWith('/api') ? clean : '$clean/api';
  }

  Future<dynamic> _send(
    String method,
    String path, {
    Object? body,
    bool auth = true,
    bool text = false,
    Map<String, String>? query,
  }) async {
    final prefs = await SharedPreferences.getInstance();
    final token = auth ? prefs.getString('token') : null;
    final uri = Uri.parse('$baseUrl$path').replace(queryParameters: query);
    final request = http.Request(method, uri)
      ..headers.addAll({
        'Content-Type': 'application/json',
        'Accept': text ? 'text/plain' : 'application/json',
      })
      ..body = body == null ? '' : jsonEncode(body);
    if (token != null) request.headers['Authorization'] = 'Bearer $token';
    late http.Response response;
    try {
      response = await _client
          .send(request)
          .then(http.Response.fromStream)
          .timeout(timeout);
    } on TimeoutException {
      throw const ApiException('Kết nối quá thời gian. Vui lòng thử lại.');
    } on http.ClientException {
      throw ApiException(
        'Không thể kết nối máy chủ. Kiểm tra mạng và địa chỉ API: $baseUrl',
      );
    }
    // Handle authorization before decoding: proxies may return an empty or HTML body.
    if (response.statusCode == 401 && auth) {
      if (prefs.getString('token') == token) {
        await logout();
        sessionMessage.value =
            'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.';
      }
      throw const ApiException(
        'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.',
        401,
      );
    }
    final raw = utf8.decode(response.bodyBytes, allowMalformed: true);
    dynamic data;
    try {
      data = raw.isEmpty ? null : jsonDecode(raw);
    } on FormatException {
      data = null;
    }
    if (response.statusCode < 200 || response.statusCode >= 300) {
      final errors = data is Map ? data['errors'] : null;
      final message = errors is Map && errors.isNotEmpty
          ? errors.values.join('; ')
          : data is Map
          ? data['message']?.toString()
          : null;
      throw ApiException(
        message ?? 'Không thể thực hiện yêu cầu (HTTP ${response.statusCode}).',
        response.statusCode,
      );
    }
    if (text) return raw;
    if (raw.isNotEmpty && data == null) {
      throw const ApiException(
        'Dữ liệu máy chủ không hợp lệ. Vui lòng thử lại.',
      );
    }
    return data;
  }

  Future<Map<String, dynamic>> login(String email, String password) async {
    final data = Map<String, dynamic>.from(
      await _send(
        'POST',
        '/auth/login',
        body: {'email': email.trim(), 'password': password},
        auth: false,
      ) as Map,
    );
    final user = Map<String, dynamic>.from(data['user'] as Map);
    if (user['role'] != 'CUSTOMER') {
      throw const ApiException(
        'Ứng dụng dành cho khách hàng. Vui lòng dùng tài khoản CUSTOMER.',
      );
    }
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString('token', data['token'] as String);
    await prefs.setString('user', jsonEncode(user));
    sessionMessage.value = null;
    authenticated.value = true;
    return data;
  }

  Future<void> register(String fullName, String email, String password) async {
    await _send(
      'POST',
      '/auth/register',
      auth: false,
      body: {
        'full_name': fullName.trim(),
        'email': email.trim(),
        'password': password,
      },
    );
  }

  Future<Map<String, dynamic>?> currentUser() async {
    final prefs = await SharedPreferences.getInstance();
    if (prefs.getString('token') == null) return null;
    try {
      final user = await me();
      if (user['role'] != 'CUSTOMER') {
        await logout();
        return null;
      }
      await prefs.setString('user', jsonEncode(user));
      authenticated.value = true;
      return user;
    } on ApiException catch (e) {
      if (e.statusCode == 401) return null;
      // A network outage must not silently delete the stored session.
      rethrow;
    }
  }

  Future<void> logout() async {
    final prefs = await SharedPreferences.getInstance();
    for (final key in ['token', 'refreshToken', 'user']) {
      await prefs.remove(key);
    }
    authenticated.value = false;
  }

  Future<Map<String, dynamic>> me() async =>
      Map<String, dynamic>.from(await _send('GET', '/auth/me') as Map);
  Future<Map<String, dynamic>> updateMe(String fullName) async {
    final user = Map<String, dynamic>.from(
      await _send('PUT', '/auth/me', body: {'full_name': fullName.trim()})
          as Map,
    );
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString('user', jsonEncode(user));
    return user;
  }

  Future<void> changePassword(String current, String next) async {
    await _send(
      'PUT',
      '/auth/change-password',
      body: {'currentPassword': current, 'newPassword': next},
    );
  }

  Future<List<dynamic>> myTrays() async =>
      List<dynamic>.from(await _send('GET', '/trays') as List);
  Future<Map<String, dynamic>> tray(int id) async =>
      Map<String, dynamic>.from(await _send('GET', '/trays/$id') as Map);
  Future<List<dynamic>> growthLogs(int id) async =>
      List<dynamic>.from(await _send('GET', '/trays/$id/growth-logs') as List);
  Future<List<dynamic>> packages() async =>
      List<dynamic>.from(await _send('GET', '/packages', auth: false) as List)
          .where((p) => p['status'] == 'ACTIVE')
          .toList();
  Future<Map<String, dynamic>> createRental({
    required int packageId,
    int quantity = 1,
    String? notes,
  }) async {
    if (quantity < 1 || quantity > 5) {
      throw const ApiException('Số lượng khay phải từ 1 đến 5.');
    }
    return Map<String, dynamic>.from(
      await _send(
        'POST',
        '/rentals',
        body: {
          'package_id': packageId,
          'quantity': quantity,
          'notes': notes?.trim().isEmpty == true ? null : notes?.trim(),
        },
      ) as Map,
    );
  }

  Future<Map<String, dynamic>> linkTray(String code) async =>
      Map<String, dynamic>.from(
        await _send('POST', '/rentals/link', body: {'code': code.trim()})
            as Map,
      );
  Future<void> cancelRental(int id) async {
    await _send(
      'POST',
      '/rentals/$id/cancel',
      body: {'reason': 'Khách hàng hủy yêu cầu'},
    );
  }

  Future<String> rentalReport(int id) async =>
      await _send('GET', '/rentals/$id/report', text: true) as String;
  Future<List<dynamic>> rentals() async =>
      List<dynamic>.from(await _send('GET', '/rentals') as List);
  Future<Map<String, dynamic>> latestSensors({required int roomId}) async =>
      Map<String, dynamic>.from(
        await _send('GET', '/sensors/latest', query: {'room_id': '$roomId'})
            as Map,
      );
  Future<List<dynamic>> alerts() async => List<dynamic>.from(
    await _send('GET', '/alerts', query: {'limit': '50'}) as List,
  );
}
