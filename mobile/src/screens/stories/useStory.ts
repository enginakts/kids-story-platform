import { useCallback, useEffect, useState } from 'react';
import { ApiError, errorMessage } from '../../api/client';
import {
  getStory,
  type StoryDetail,
  type StorySummary,
} from '../../api/stories';

/** Web ile aynı yoklama aralığı: ilk dakika 4 sn, sonra 8 sn. */
const FAST_MS = 4000;
const SLOW_MS = 8000;

export const isPending = (story: StorySummary) =>
  story.status === 'PENDING' || story.status === 'GENERATING';

/**
 * Masalı getirir ve `unfinished` doğru olduğu sürece yoklar. Geçici bağlantı sorununda yoklama sürer;
 * masal bulunamazsa ya da oturum düştüyse durur (`gone`). `unfinished` bileşen dışında tanımlanmalıdır.
 */
export function useStory(
  storyId: number,
  unfinished: (detail: StoryDetail) => boolean,
) {
  const [detail, setDetail] = useState<StoryDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [gone, setGone] = useState<string | null>(null);
  const [round, setRound] = useState(0);

  useEffect(() => {
    let active = true;
    let timer: ReturnType<typeof setTimeout> | undefined;
    const started = Date.now();
    const poll = async () => {
      let again = true;
      try {
        const next = await getStory(storyId);
        if (!active) return;
        setDetail(next);
        setError(null);
        again = unfinished(next);
      } catch (e) {
        if (!active) return;
        if (e instanceof ApiError && (e.status === 404 || e.status === 401)) {
          setGone(e.message);
          again = false;
        } else {
          setError(errorMessage(e));
        }
      }
      if (again)
        timer = setTimeout(
          poll,
          Date.now() - started > 60_000 ? SLOW_MS : FAST_MS,
        );
    };
    poll();
    return () => {
      active = false;
      clearTimeout(timer);
    };
  }, [storyId, unfinished, round]);

  /** Hemen yeniden getirir; gerekiyorsa yoklama yeniden başlar. */
  const reload = useCallback(() => setRound(r => r + 1), []);
  return { detail, error, gone, reload };
}
