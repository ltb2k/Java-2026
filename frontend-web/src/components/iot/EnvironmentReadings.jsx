export default function EnvironmentReadings({ environment }) {
  const metrics = [
    ['temperature', 'Nhiệt độ', '°C', 'bg-orange-50 border-orange-100'],
    ['humidity', environment?.humidity?.source === 'SUBSTRATE_PROBE' ? 'Độ ẩm giá thể' : 'Độ ẩm', '%', 'bg-sky-50 border-sky-100'],
    ['light', environment?.light?.source === 'LDR_RELATIVE' ? 'Mức sáng tương đối' : 'Ánh sáng', '', 'bg-purple-50 border-purple-100'],
  ];
  return <div className="grid grid-cols-1 md:grid-cols-3 gap-4 mb-5">
    {metrics.map(([key, label, unit, color]) => {
      const reading = environment?.[key];
      const stale = reading?.stale;
      return <div key={key} className={`rounded-lg border p-4 ${color}`}>
        <p className="text-xs font-medium text-gray-700">{label}</p>
        <p className="text-2xl font-bold text-gray-800 mt-1">
          {reading?.value != null ? `${reading.value} ${reading.unit || unit}` : 'Chưa có số đo'}
        </p>
        <p className="text-xs text-gray-500 mt-2">{reading?.recorded_at ? new Date(reading.recorded_at).toLocaleString('vi-VN') : 'Đang chờ thiết bị'}</p>
        {stale && <p className="text-xs text-red-700 mt-1">Dữ liệu cũ — kiểm tra cảm biến/kết nối</p>}
        {reading?.threshold_status === 'UNCONFIGURED' && <p className="text-xs text-amber-700 mt-1">Chưa có ngưỡng phù hợp đơn vị đo</p>}
      </div>;
    })}
  </div>;
}
