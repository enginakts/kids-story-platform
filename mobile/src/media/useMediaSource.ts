import { useEffect, useState } from 'react';
import { authHeaders } from '../api/client';
import { API_BASE_URL } from '../config';

export type MediaSource = { uri: string; headers?: Record<string, string> };
export type MediaState = { source: MediaSource | null; failed: boolean };

/**
 * Yalnızca sahibinin indirebildiği sahne resmi/sesi için kaynak: adres ve oturum başlığı.
 * Web önizlemesinin karşılığı useMediaSource.web.ts (tarayıcı resim ve sese başlık ekleyemez).
 */
export function useMediaSource(path: string): MediaState {
  const [ready, setReady] = useState<{
    path: string;
    source: MediaSource;
  } | null>(null);
  useEffect(() => {
    let active = true;
    authHeaders().then(headers => {
      if (active)
        setReady({ path, source: { uri: API_BASE_URL + path, headers } });
    });
    return () => {
      active = false;
    };
  }, [path]);
  return { source: ready?.path === path ? ready.source : null, failed: false };
}
