import { useEffect, useState } from 'react';
import { openIotStream } from '../services/api';

// Coalesce bursts from a multi-metric sample; REST remains the authorization boundary.
export default function useIotStream(refresh, enabled = true) {
  const [connected, setConnected] = useState(false);
  useEffect(() => {
    if (!enabled) return;
    let stopped = false, socket, reconnect, debounce, busy = false;
    const reload = async () => {
      if (stopped || busy) return;
      busy = true;
      try { await refresh(); } finally { busy = false; }
    };
    const connect = async () => {
      try {
        const next = await openIotStream();
        if (stopped) { next.close(); return; }
        socket = next;
        socket.onopen = () => setConnected(true);
        socket.onmessage = () => {
          clearTimeout(debounce);
          debounce = setTimeout(reload, 150);
        };
        socket.onclose = () => {
          setConnected(false);
          if (!stopped) reconnect = setTimeout(connect, 5000);
        };
        socket.onerror = () => socket.close();
      } catch {
        if (!stopped) reconnect = setTimeout(connect, 5000);
      }
    };
    connect();
    // Fallback also updates data age when no new MQTT packets arrive.
    const polling = setInterval(reload, 5000);
    return () => {
      stopped = true; clearInterval(polling); clearTimeout(reconnect); clearTimeout(debounce);
      if (socket) { socket.onclose = null; socket.close(); }
    };
  }, [refresh, enabled]);
  return connected;
}
