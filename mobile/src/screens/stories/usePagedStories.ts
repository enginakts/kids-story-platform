import { useCallback, useRef, useState } from 'react';
import { errorMessage } from '../../api/client';
import {
  listStories,
  STORY_PAGE_SIZE,
  type StorySummary,
} from '../../api/stories';

/** Kaydırdıkça 20'şer gelen kayıtlı masal listesi. childId verilirse yalnızca o çocuğunkiler. */
export function usePagedStories(childId?: number) {
  const [stories, setStories] = useState<StorySummary[] | null>(null);
  const [favorites, setFavorites] = useState(false);
  const [hasMore, setHasMore] = useState(false);
  const [loadingMore, setLoadingMore] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const pages = useRef(1);
  const turn = useRef(0); // eski isteğin yanıtı yenisinin üstüne yazmasın

  /** Açılmış sayfaların hepsini tazeler: okuyucudan dönünce liste aynı yerde kalır. */
  const load = useCallback(async () => {
    const mine = ++turn.current;
    try {
      const lists = await Promise.all(
        Array.from({ length: pages.current }, (_, page) =>
          listStories({ childId, favorites, page }),
        ),
      );
      if (mine !== turn.current) return;
      if (favorites && lists[0].length === 0) {
        setFavorites(false); // son favori de çıkarıldı: bütün masallara dönülür
        return;
      }
      setStories(unique(lists.flat()));
      setHasMore(lists[lists.length - 1].length === STORY_PAGE_SIZE);
      setError(null);
    } catch (e) {
      if (mine === turn.current) setError(errorMessage(e));
    }
  }, [childId, favorites]);

  const loadMore = async () => {
    if (!hasMore || loadingMore) return;
    const mine = ++turn.current;
    setLoadingMore(true);
    try {
      const next = await listStories({
        childId,
        favorites,
        page: pages.current,
      });
      if (mine !== turn.current) return;
      pages.current += 1;
      setStories(old => unique([...(old ?? []), ...next]));
      setHasMore(next.length === STORY_PAGE_SIZE);
      setError(null);
    } catch (e) {
      if (mine === turn.current) setError(errorMessage(e));
    } finally {
      setLoadingMore(false);
    }
  };

  const showFavorites = (on: boolean) => {
    pages.current = 1;
    setFavorites(on);
  };

  return {
    stories,
    favorites,
    showFavorites,
    hasMore,
    loadingMore,
    error,
    load,
    loadMore,
  };
}

/** Arada yeni masal eklendiyse sayfalar kayar ve aynı masal iki sayfada gelebilir. */
const unique = (list: StorySummary[]) => [
  ...new Map(list.map(s => [s.id, s])).values(),
];
