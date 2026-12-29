import { useCallback, useEffect, useRef, useState } from 'react';

export function usePolling(callback, intervalMs = 10000, enabled = true) {
  const [lastUpdated, setLastUpdated] = useState(null);
  const savedCallback = useRef(callback);

  useEffect(() => {
    savedCallback.current = callback;
  }, [callback]);

  const run = useCallback(async () => {
    await savedCallback.current();
    setLastUpdated(new Date());
  }, []);

  useEffect(() => {
    if (!enabled) return;
    let timer = null;

    const tick = () => {
      if (document.visibilityState === 'visible') {
        run();
      }
    };

    run();
    timer = window.setInterval(tick, intervalMs);

    const onVisibility = () => {
      if (document.visibilityState === 'visible') {
        run();
      }
    };
    document.addEventListener('visibilitychange', onVisibility);

    return () => {
      if (timer) window.clearInterval(timer);
      document.removeEventListener('visibilitychange', onVisibility);
    };
  }, [enabled, intervalMs, run]);

  return { lastUpdated, refresh: run };
}
