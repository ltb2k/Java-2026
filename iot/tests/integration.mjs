// Synthetic measurements are ONLY for the isolated stack in compose.yml.
import assert from 'node:assert/strict';
import { setTimeout as delay } from 'node:timers/promises';
import { connectAsync } from 'mqtt';
import { writeFile } from 'node:fs/promises';

const API = 'http://127.0.0.1:15001/api';
let token;
async function request(method, path, body, auth = token) {
  const response = await fetch(API + path, { method, headers: {
    'Content-Type': 'application/json', ...(auth ? { Authorization: `Bearer ${auth}` } : {}),
  }, body: body === undefined ? undefined : JSON.stringify(body) });
  return { status: response.status, data: await response.json() };
}
const checks = [];
function check(name, assertion) { assertion(); checks.push(name); console.log(`PASS ${name}`); }
async function waitUntil(read, valid, description) {
  for (let i = 0; i < 60; i++) { const data = await read(); if (valid(data)) return data; await delay(200); }
  throw Error(`Timeout: ${description}`);
}
await waitUntil(() => fetch('http://127.0.0.1:15001/health').then(r => r.json()).catch(() => null),
  r => r?.mqtt_connected === true, 'backend startup and MQTT connection');
const login = await request('POST', '/auth/login', { email: 'admin@mushroom.local', password: 'Admin@123456' });
assert.equal(login.status, 200, JSON.stringify(login.data)); token = login.data.token;
assert.ok(token, 'admin access token');
const room = (await request('POST', '/rooms', { name: `IoT test ${Date.now()}`, location: 'ISOLATED TEST' })).data;
const sensor = (await request('POST', '/devices', { name: 'ESP32 test sensor', device_type: 'SENSOR', room_id: room.id })).data;
const fan = (await request('POST', '/devices', { name: 'ESP32 test fan', device_type: 'FAN', room_id: room.id })).data;
assert.ok(sensor.id && fan.id, 'fixture device IDs');
const mqtt = await connectAsync('mqtt://127.0.0.1:11883', { reconnectPeriod: 0 });
const publish = (topic, data) => mqtt.publishAsync(topic, JSON.stringify(data), { qos: 1, retain: false });
const state = id => `mushroom/devices/${id}/state`;
const ack = id => `mushroom/devices/${id}/ack`;
let mode = 'ACKED', output = false, settings = {}, lastSequence = 0;
await mqtt.subscribeAsync(`mushroom/devices/${fan.id}/commands`, { qos: 1 });
mqtt.on('message', async (topic, bytes) => {
  if (!topic.endsWith('/commands')) return;
  const command = JSON.parse(bytes);
  assert.ok(Number.isInteger(command.command_seq) && command.command_seq > lastSequence, "backend command sequence must increase");
  lastSequence = command.command_seq;
  if (mode === 'TIMEOUT') return;
  if (mode === 'WRONG_DEVICE') {
    await publish(ack(sensor.id), { device_id: sensor.id, command_id: command.command_id, status: 'ACKED', is_on: true });
    return;
  }
  if (mode === 'ACKED') {
    if (command.action === 'CONFIG') settings = command.payload;
    else output = command.action === 'TURN_ON';
  }
  await publish(ack(fan.id), { device_id: fan.id, command_id: command.command_id, status: mode, is_on: output, message: 'isolated emulator' });
});
let socket;
try {
  await publish(state(sensor.id), { device_id: sensor.id, online: true, sensor_ok: true });
  await publish(state(fan.id), { device_id: fan.id, online: true, is_on: false });
  await waitUntil(() => request('GET', `/devices/${fan.id}`), r => r.data.status === 'ONLINE', 'heartbeat');
  check('MQTT heartbeat makes registered device online', () => assert.ok(true));
  const ticket = (await request('POST', '/iot/stream-ticket')).data.ticket;
  socket = new WebSocket(`ws://127.0.0.1:15001/ws/iot?ticket=${ticket}`);
  await new Promise((resolve, reject) => { socket.onopen = resolve; socket.onerror = reject; });
  let events = 0; socket.onmessage = () => events++;
  await new Promise((resolve, reject) => {
    const replay = new WebSocket(`ws://127.0.0.1:15001/ws/iot?ticket=${ticket}`);
    replay.onopen = () => { replay.close(); reject(Error('ticket reuse was accepted')); };
    replay.onerror = resolve;
  });
  check('WebSocket ticket can only be redeemed once', () => assert.ok(true));
  const batch = { device_id: sensor.id, message_id: `check-${Date.now()}`, readings: [
    { sensor_type: 'TEMPERATURE', value: 31.5, unit: '°C', source: 'DHT22' },
    { sensor_type: 'HUMIDITY', value: 63, unit: '%', source: 'SUBSTRATE_PROBE' },
    { sensor_type: 'LIGHT', value: 82, unit: '%', source: 'LDR_RELATIVE' },
  ] };
  await publish(`mushroom/telemetry/${sensor.id}`, batch);
  await waitUntil(() => request('GET', `/sensors/latest?room_id=${room.id}`), r => r.data.temperature?.value === 31.5, 'telemetry');
  const env = (await request('GET', `/sensors/latest?room_id=${room.id}`)).data;
  check('three metrics reach PostgreSQL and REST with correct source/units', () => {
    assert.equal(env.humidity.source, 'SUBSTRATE_PROBE'); assert.equal(env.light.unit, '%'); assert.equal(env.light.value, 82);
  });
  await waitUntil(async () => events, n => n > 0, 'WebSocket refresh');
  check('committed MQTT measurement produces authenticated WebSocket refresh', () => assert.ok(events > 0));
  await publish(`mushroom/telemetry/${sensor.id}`, batch); await delay(500);
  const history = (await request('GET', `/sensors/history?room_id=${room.id}`)).data;
  check('QoS replay is deduplicated in PostgreSQL', () => assert.equal(history.length, 3));
  await publish(`mushroom/telemetry/${fan.id}`, { ...batch, device_id: sensor.id, message_id: 'spoofed-topic' }); await delay(300);
  check('spoofed telemetry topic is rejected', () => assert.ok(true));
  assert.equal((await request('GET', `/sensors/history?room_id=${room.id}`)).data.length, 3);
  let result = await request('POST', `/devices/${fan.id}/command`, { action: 'TURN_ON' });
  check('correct fan ACK confirms GPIO state', () => { assert.equal(result.status, 200); assert.equal(result.data.device.is_on, true); });
  result = await request('POST', `/devices/${fan.id}/command`, { action: 'CONFIG', payload: { auto_enabled: true, temperature_on: 30, temperature_off: 28 } });
  check('thermostat configuration roundtrip', () => { assert.equal(result.status, 200); assert.equal(settings.temperature_on, 30); assert.equal(result.data.device.auto_enabled, true); });
  mode = 'FAILED'; result = await request('POST', `/devices/${fan.id}/command`, { action: 'TURN_OFF' });
  check('FAILED yields 502 and persists command history', () => assert.equal(result.status, 502));
  mode = 'WRONG_DEVICE'; result = await request('POST', `/devices/${fan.id}/command`, { action: 'TURN_OFF' });
  check('ACK from wrong device cannot complete command; timeout yields 504', () => assert.equal(result.status, 504));
  const logs = (await request('GET', `/devices/${fan.id}/commands`)).data;
  check('FAILED/TIMEOUT survive transaction and history contains no user secrets', () => {
    assert.ok(logs.some(c => c.status === 'FAILED')); assert.ok(logs.some(c => c.status === 'TIMEOUT'));
    assert.ok(!JSON.stringify(logs).includes('passwordHash')); assert.ok(logs.every(c => typeof c.issued_by !== 'object'));
  });
  const registration = await request('POST', '/auth/register', { full_name: 'IoT test customer', email: `iot-${Date.now()}@example.com`, password: 'TestCustomer123!' });
  assert.equal(registration.status, 201);
  const customer = (await request('POST', '/auth/login', { email: registration.data.user.email, password: 'TestCustomer123!' })).data;
  const forbidden = await request('POST', `/devices/${fan.id}/command`, { action: 'TURN_ON' }, customer.token);
  check('Customer cannot control devices or read an unleased room', () => assert.equal(forbidden.status, 403));
  const denied = await request('GET', `/sensors/latest?room_id=${room.id}`, undefined, customer.token);
  assert.equal(denied.status, 403);
  const customerTicket = (await request('POST', '/iot/stream-ticket', undefined, customer.token)).data.ticket;
  const customerSocket = new WebSocket(`ws://127.0.0.1:15001/ws/iot?ticket=${customerTicket}`);
  await new Promise((resolve, reject) => { customerSocket.onopen = resolve; customerSocket.onerror = reject; });
  let customerEvents = 0; customerSocket.onmessage = () => customerEvents++;
  await delay(300); customerEvents = 0;
  const staffBefore = events;
  await publish(`mushroom/telemetry/${sensor.id}`, { ...batch, message_id: `privacy-${Date.now()}` });
  await waitUntil(async () => events, count => count > staffBefore, 'staff refresh for privacy check');
  await delay(200); customerSocket.close();
  check('Customer WebSocket receives no refresh from an unleased room', () => assert.equal(customerEvents, 0));
  await writeFile(new URL('./last-run.json', import.meta.url), JSON.stringify({ at: new Date().toISOString(), checks, room_id: room.id, sensor_id: sensor.id, fan_id: fan.id }, null, 2));
  console.log(`\n${checks.length} integration checks passed (synthetic MQTT client, real broker/Java/PostgreSQL/WebSocket).`);
} finally { socket?.close(); await mqtt.endAsync(); }
