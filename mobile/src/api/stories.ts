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
  /** Favorilere eklenmiş (yalnızca kaydedilmiş masal). */
  favorite?: boolean;
  /** Reels paylaşımı: NONE, PENDING (onay bekliyor), PUBLISHED (akışta), REJECTED. */
  shareStatus?: ShareStatus;
};

export type ShareStatus = 'NONE' | 'PENDING' | 'PUBLISHED' | 'REJECTED';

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
  /** Sihirbaz seçimleri: "Aynı kahramanlarla yeni masal" bunlarla dolar. */
  recipe?: StoryRecipe;
};

/** childId: çocuk profili silinmişse null. */
export type StoryRecipe = Omit<StoryInput, 'childId' | 'length'> & {
  childId: number | null;
  length: string | null;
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
  /** Örnek resim yoksa gösterilecek hazır çizim (yoksa null). */
  artUrl?: string | null;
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
  /** Ebeveynin kendi masalı (isteğe bağlı); sunucu sıkı denetimden geçirir. */
  customStory?: string;
};

export const MAX_SIDE_CHARACTERS = 2;
export const CUSTOM_STORY_MAX = 2000;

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

/** Kaydedilmiş masallar, yeniden eskiye; childId verilirse yalnızca o çocuğunkiler. */
export const listStories = (childId?: number) =>
  api<StorySummary[]>(
    childId === undefined
      ? '/api/v1/stories'
      : `/api/v1/stories?childId=${childId}`,
  );
/** Kaydedilmiş masalın başlığını değiştirir. */
export const renameStory = (id: number, title: string) =>
  api<StorySummary>(`/api/v1/stories/${id}/title`, {
    method: 'PUT',
    body: { title },
  });
/** Reels'te paylaşma isteği (yönetici onayından sonra yayına girer) ya da paylaşımı kaldırma. */
export const setShared = (id: number, on: boolean) =>
  api<StorySummary>(`/api/v1/stories/${id}/share`, {
    method: on ? 'POST' : 'DELETE',
  });
/** Kaydedilmemiş en yeni masal; yoksa undefined (204). */
export const getLatestUnsaved = () =>
  api<StorySummary | undefined>('/api/v1/stories/latest');
/** Favorilere ekler / çıkarır (yalnızca kaydedilmiş masal). */
export const setFavorite = (id: number, on: boolean) =>
  api<StorySummary>(`/api/v1/stories/${id}/favorite`, {
    method: on ? 'PUT' : 'DELETE',
  });
/** Kaydedilmemiş masalı kalıcı olarak siler. */
export const discardStory = (id: number) =>
  api<void>(`/api/v1/stories/${id}/discard`, { method: 'POST' });
export type ReportReason = 'INAPPROPRIATE' | 'SCARY' | 'IMAGE' | 'OTHER';
export const REPORT_REASONS: readonly { value: ReportReason; label: string }[] =
  [
    { value: 'INAPPROPRIATE', label: 'Uygunsuz içerik' },
    { value: 'SCARY', label: 'Korkutucu' },
    { value: 'IMAGE', label: 'Resim uygunsuz' },
    { value: 'OTHER', label: 'Diğer' },
  ];
export const REPORT_NOTE_MAX = 500;
/** Masalı uygunsuz olarak bildirir; masal ekibin incelemesine düşer. */
export const reportStory = (id: number, reason: ReportReason, note?: string) =>
  api<void>(`/api/v1/stories/${id}/report`, {
    method: 'POST',
    body: { reason, note: note?.trim() || null },
  });
/** Hazırlanamamış sahne seslerini / resimlerini yeniden kuyruğa koyar. */
export const requestAudio = (id: number) =>
  api<MediaProgress>(`/api/v1/stories/${id}/audio`, { method: 'POST' });
export const requestImages = (id: number) =>
  api<MediaProgress>(`/api/v1/stories/${id}/images`, { method: 'POST' });
/** Kapak, ilk sahnenin resmidir. */
export const coverPath = (id: number) => `/api/v1/stories/${id}/scenes/1/image`;
