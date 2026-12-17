import { useEffect, useRef } from 'react';
import type { ScenePlayerProps } from './ScenePlayer';
import { useMediaSource } from './useMediaSource';

/** Tarayıcının ses öğesinin kullandığımız kısmı (React Native tiplerinde DOM yoktur). */
type WebAudio = {
  currentTime: number;
  duration: number;
  play: () => Promise<void>;
  pause: () => void;
  onended: (() => void) | null;
  onerror: (() => void) | null;
};
declare const Audio: new (url: string) => WebAudio;

/** Web önizlemesi için oynatıcı. */
export default function ScenePlayer({
  path,
  paused,
  onProgress,
  onEnd,
  onError,
}: ScenePlayerProps) {
  const { source, failed } = useMediaSource(path);
  const uri = source?.uri;
  const audio = useRef<WebAudio | null>(null);
  const handlers = useRef({ onProgress, onEnd, onError });
  useEffect(() => {
    handlers.current = { onProgress, onEnd, onError };
  });

  useEffect(() => {
    if (failed) handlers.current.onError();
  }, [failed]);

  useEffect(() => {
    if (!uri) return;
    const player = new Audio(uri);
    player.onended = () => handlers.current.onEnd();
    player.onerror = () => handlers.current.onError();
    audio.current = player;
    return () => {
      player.onended = null;
      player.onerror = null;
      player.pause();
      audio.current = null;
    };
  }, [uri]);

  useEffect(() => {
    const player = audio.current;
    if (!player || paused) return;
    let active = true;
    player.play().catch(() => {
      if (active) handlers.current.onError();
    });
    const timer = setInterval(() => {
      if (player.duration > 0)
        handlers.current.onProgress(
          Math.min(1, player.currentTime / player.duration),
        );
    }, 150);
    return () => {
      active = false;
      clearInterval(timer);
      player.pause();
    };
  }, [uri, paused]);

  return null;
}
