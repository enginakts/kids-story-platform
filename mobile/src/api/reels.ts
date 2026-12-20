import { api } from './client';
import type { StoryRecipe } from './stories';

/** Backend: ReelResponse. Ebeveynin ve çocuğun kimliği yoktur; çocuğun adı "Minik" olarak gelir. */
export type Reel = {
  id: number;
  title: string;
  theme: string;
  heroName: string;
  heroSpecies: string;
  locationName: string;
  scenes: {
    sceneNumber: number;
    text: string;
    imageUrl: string | null;
    /** Çocuğun adını okuyan seslendirme paylaşılmaz; o zaman null. */
    audioUrl: string | null;
    audioDurationSeconds: number | null;
  }[];
  likes: number;
  liked: boolean;
  /** Masal izleyenin kendisine ait. */
  mine: boolean;
  publishedAt: string;
  /** childId her zaman null: "Ben de oluşturayım" izleyenin kendi çocuğunu seçtirir. */
  recipe: StoryRecipe;
};

export const REELS_PAGE_SIZE = 10;

export const listReels = (page: number) =>
  api<Reel[]>(`/api/v1/reels?page=${page}`);
export const setReelLiked = (id: number, on: boolean) =>
  api<{ liked: boolean; likes: number }>(`/api/v1/reels/${id}/like`, {
    method: on ? 'PUT' : 'DELETE',
  });
