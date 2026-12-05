import { useState } from 'react';
import api from '../../services/api';

export default function FanAutomation({ device, onRefresh }) {
  const [draft, setDraft] = useState({});
  const enabled = draft.enabled ?? Boolean(device.auto_enabled);
  const on = draft.on ?? device.temperature_on ?? '';
  const off = draft.off ?? device.temperature_off ?? '';
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const save = async (event) => {
    event.preventDefault();
    if (on === '' || off === '' || Number(off) >= Number(on)) {
      setMessage('Nhập ngưỡng tắt thấp hơn ngưỡng bật.'); return;
    }
    setBusy(true); setMessage('Đang chờ ESP32 xác nhận...');
    try {
      await api.devices.sendCommand(device.id, 'CONFIG', {
        auto_enabled: enabled, temperature_on: Number(on), temperature_off: Number(off),
      });
      setMessage('ESP32 đã xác nhận cấu hình.');
      await onRefresh?.();
      setDraft({});
    } catch (error) { setMessage(error.message); }
    finally { setBusy(false); }
  };
  return <form onSubmit={save} className="bg-white border rounded-xl p-4 space-y-3">
    <h4 className="font-semibold">{device.name} · {device.room_name}</h4>
    <p className="text-xs text-gray-600">Hiện tại: {device.auto_enabled ? 'Tự động theo nhiệt độ' : 'Thủ công'}
      {device.manual_override ? ' · Đang ưu tiên lệnh thủ công (tối đa 5 phút)' : ''}</p>
    <label className="flex gap-2 text-sm"><input type="checkbox" checked={enabled} onChange={e => setDraft({ ...draft, enabled: e.target.checked })} />Tự bật quạt khi nóng</label>
    <div className="flex gap-3">
      <label className="text-xs">Bật khi ≥ (°C)<input aria-label={`Ngưỡng bật ${device.name}`} type="number" min="-40" max="80" step="0.5" required value={on} onChange={e => setDraft({ ...draft, on: e.target.value })} className="block border rounded px-2 py-1 w-28" /></label>
      <label className="text-xs">Tắt khi ≤ (°C)<input aria-label={`Ngưỡng tắt ${device.name}`} type="number" min="-40" max="80" step="0.5" required value={off} onChange={e => setDraft({ ...draft, off: e.target.value })} className="block border rounded px-2 py-1 w-28" /></label>
    </div>
    <p className="text-xs text-gray-500">Khoảng giữa hai ngưỡng giữ trạng thái quạt. Mất mạng hoặc lỗi nhiệt độ kéo dài: đầu ra tắt. Tắt AUTO cũng tắt đầu ra quạt.</p>
    <button disabled={busy || device.status !== 'ONLINE'} className="bg-emerald-600 text-white rounded px-3 py-2 text-xs disabled:opacity-50">{busy ? 'Đang chờ ACK...' : 'Gửi cấu hình tới ESP32'}</button>
    <p role="status" className="text-xs text-gray-700">{message}</p>
  </form>;
}
