import { api } from './client';

/** Çocuk profili (backend: ChildProfileResponse). bedtimeHour "SS:DD:ss" biçimindedir. */
export type Child = {
  id: number;
  name: string;
  age: number;
  gender: string | null;
  favoriteAnimals: string | null;
  favoriteColors: string | null;
  specialInterests: string | null;
  bedtimeHour: string | null;
};

export type ChildInput = Omit<Child, 'id'>;

/** Backend ile aynı sınırlar (CreateChildRequest). */
export const CHILD_AGES = [3, 4, 5, 6, 7] as const;
export const CHILD_NAME_MAX = 100;
export const CHILD_INTEREST_MAX = 60;

export const listChildren = () => api<Child[]>('/api/v1/children');

/** id yoksa yeni profil ekler, varsa günceller. */
export const saveChild = (input: ChildInput, id?: number) =>
  api<Child>(id === undefined ? '/api/v1/children' : `/api/v1/children/${id}`, {
    method: id === undefined ? 'POST' : 'PUT',
    body: input,
  });

/** Profil silinmez, pasife alınır: listeden çıkar, kaydedilmiş masallar kalır. */
export const removeChild = (id: number) =>
  api<void>(`/api/v1/children/${id}`, { method: 'DELETE' });
