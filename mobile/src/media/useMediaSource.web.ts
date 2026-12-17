import { useEffect, useState } from 'react';
import { authHeaders } from '../api/client';
import { API_BASE_URL } from '../config';
import type { MediaState } from './useMediaSource';

/** Web önizlemesi: dosya oturum başlığıyla indirilir, bellekteki adresi kullanılır. */
export function useMediaSource(path: string): MediaState {
  const [state, setState] = useState<MediaState & { path: string }>({
    path,
    source: null,
    failed: false,
  });
  useEffect(() => {
    let active = true;
    let url: string | null = null;
    (async () => {
      try {
        const res = await fetch(API_BASE_URL + path, {
          headers: await authHeaders(),
        });
        if (!res.ok) throw new Error(String(res.status));
        const blob = await res.blob();
        if (!active) return;
        url = URL.createObjectURL(blob);
        setState({ path, source: { uri: url }, failed: false });
      } catch {
        if (active) setState({ path, source: null, failed: true });
      }
    })();
    return () => {
      active = false;
      if (url) URL.revokeObjectURL(url);
    };
  }, [path]);
  return state.path === path ? state : { source: null, failed: false };
}
