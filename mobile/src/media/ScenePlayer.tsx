import { useEffect, useRef } from 'react';
import { StyleSheet } from 'react-native';
import Video from 'react-native-video';
import { useMediaSource } from './useMediaSource';

export type ScenePlayerProps = {
  /** Sahnenin ses adresi (/api/v1/stories/{id}/scenes/{n}/audio). */
  path: string;
  paused: boolean;
  /** 0-1 arası ilerleme. */
  onProgress: (ratio: number) => void;
  onEnd: () => void;
  onError: () => void;
};

/**
 * Tek sahnenin sesini çalan görünmez oynatıcı. Yeni sahne ya da baştan çalma için `key` değiştirilir.
 * Uygulama arka plana geçince ses durur. Web önizlemesinin karşılığı ScenePlayer.web.tsx.
 */
export default function ScenePlayer({
  path,
  paused,
  onProgress,
  onEnd,
  onError,
}: ScenePlayerProps) {
  const { source, failed } = useMediaSource(path);
  const duration = useRef(0);
  useEffect(() => {
    if (failed) onError();
  }, [failed, onError]);
  if (!source) return null;
  return (
    <Video
      source={source}
      paused={paused}
      ignoreSilentSwitch="ignore" // iPhone sessizdeyken de masal duyulsun
      progressUpdateInterval={150}
      onLoad={e => {
        duration.current = e.duration;
      }}
      onProgress={e => {
        if (duration.current > 0)
          onProgress(Math.min(1, e.currentTime / duration.current));
      }}
      onEnd={onEnd}
      onError={onError}
      style={styles.hidden}
    />
  );
}

const styles = StyleSheet.create({
  hidden: { position: 'absolute', width: 1, height: 1, opacity: 0 },
});
