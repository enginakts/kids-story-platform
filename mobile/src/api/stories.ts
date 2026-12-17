import { api } from './client';

export type StoryStatus = 'PENDING' | 'GENERATING' | 'COMPLETED' | 'FAILED';

/** Backend: StorySummaryResponse. saved=false ise masal expiresAt anında silinir. */
export type StorySummary = {
  id: number;
  title: string;
  status: StoryStatus;
  statusLabel: string;
  theme: string;
  childName: string | null;
  totalScenes: number;
  createdAt: string;
  audioReady: boolean;
  coverReady: boolean;
  saved: boolean;
  expiresAt: string | null;
};

export type MediaProgress = {
  status: 'NONE' | 'PREPARING' | 'READY' | 'PARTIAL' | 'FAILED';
  ready: number;
  total: number;
};

export type StoryScene = {
  sceneNumber: number;
  text: string;
  imageUrl: string | null;
  audioUrl: string | null;
  audioDurationSeconds: number | null;
};

export type StoryDetail = {
  story: StorySummary;
  narrationStyle: string;
  scenes: StoryScene[];
  audio: MediaProgress;
  images: MediaProgress;
};

export type Choice = { code: string; label: string };
export type StoryOptions = {
  themes: Choice[];
  narrationStyles: Choice[];
  lengths: Choice[];
};

/** images: yöneticinin örnek resimleri (ilki kapak); artUrl: türün hazır resmi. */
export type Character = {
  id: number;
  name: string;
  species: string;
  colorHex: string | null;
  images: string[];
  artUrl: string | null;
};

export type Location = {
  id: number;
  name: string;
  environmentType: string;
  images: string[];
};

export type StoryInput = {
  childId: number;
  primaryCharacterId: number;
  sideCharacterIds: number[];
  locationId: number;
  theme: string;
  narrationStyle: string;
  length: string;
  includeChild: boolean;
};

export const MAX_SIDE_CHARACTERS = 2;

export const listCharacters = () => api<Character[]>('/api/v1/characters');
export const listLocations = () => api<Location[]>('/api/v1/locations');
export const getStoryOptions = () =>
  api<StoryOptions>('/api/v1/stories/options');

/** 1 kredi harcar; masal arka planda hazırlanır, durumu getStory ile izlenir. */
export const createStory = (input: StoryInput) =>
  api<StorySummary>('/api/v1/stories', { method: 'POST', body: input });
export const getStory = (id: number) =>
  api<StoryDetail>(`/api/v1/stories/${id}`);
export const saveStory = (id: number, title?: string) =>
  api<StorySummary>(`/api/v1/stories/${id}/save`, {
    method: 'POST',
    body: { title: title ?? null },
  });

export const STORY_TITLE_MAX = 160;

/** Kaydedilmiş masallar, yeniden eskiye. */
export const listStories = () => api<StorySummary[]>('/api/v1/stories');
/** Kaydedilmemiş en yeni masal; yoksa undefined (204). */
export const getLatestUnsaved = () =>
  api<StorySummary | undefined>('/api/v1/stories/latest');
/** Kaydedilmemiş masalı kalıcı olarak siler. */
export const discardStory = (id: number) =>
  api<void>(`/api/v1/stories/${id}/discard`, { method: 'POST' });
/** Hazırlanamamış sahne seslerini / resimlerini yeniden kuyruğa koyar. */
export const requestAudio = (id: number) =>
  api<MediaProgress>(`/api/v1/stories/${id}/audio`, { method: 'POST' });
export const requestImages = (id: number) =>
  api<MediaProgress>(`/api/v1/stories/${id}/images`, { method: 'POST' });
/** Kapak, ilk sahnenin resmidir. */
export const coverPath = (id: number) => `/api/v1/stories/${id}/scenes/1/image`;
