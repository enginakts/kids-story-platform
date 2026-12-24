import type { Child } from '../../api/children';
import {
  MAX_SIDE_CHARACTERS,
  type Character,
  type Choice,
  type Location,
  type StoryOptions,
  type StoryRecipe,
} from '../../api/stories';

/* Sihirbazın seçimleri ve adımları. */

/** Sihirbazda seçilebilenler. */
export type Data = {
  children: Child[];
  characters: Character[];
  locations: Location[];
  options: StoryOptions;
};

export type Draft = {
  childId: number | null;
  includeChild: boolean;
  primaryCharacterId: number | null;
  sideCharacterIds: number[];
  locationId: number | null;
  theme: string;
  narrationStyle: string;
  length: string;
  customStory: string;
};

/** Web sihirbazıyla aynı ön seçimler. */
export const INITIAL: Draft = {
  childId: null,
  includeChild: true,
  primaryCharacterId: null,
  sideCharacterIds: [],
  locationId: null,
  theme: 'SHARING',
  narrationStyle: 'WARM',
  length: 'MEDIUM',
  customStory: '',
};

/** Adımların sırası. field: sunucudaki alan adı; alan hatası gelirse o adıma dönülür. */
export const STEPS = [
  {
    field: 'childId',
    name: 'Çocuk',
    title: 'Masal kimin için?',
    subtitle: undefined,
  },
  {
    field: 'primaryCharacterId',
    name: 'Ana karakter',
    title: 'Masalın kahramanı kim?',
    subtitle: undefined,
  },
  {
    field: 'sideCharacterIds',
    name: 'Yan karakterler',
    title: 'Yanında kimler olsun?',
    subtitle: `İsteğe bağlı, en fazla ${MAX_SIDE_CHARACTERS} karakter.`,
  },
  {
    field: 'locationId',
    name: 'Mekân',
    title: 'Masal nerede geçsin?',
    subtitle: undefined,
  },
  {
    field: 'theme',
    name: 'Tema',
    title: 'Masal ne hakkında olsun?',
    subtitle: undefined,
  },
  {
    field: 'narrationStyle',
    name: 'Anlatım',
    title: 'Nasıl anlatılsın?',
    subtitle: undefined,
  },
  {
    field: 'length',
    name: 'Uzunluk',
    title: 'Ne kadar uzun olsun?',
    subtitle: undefined,
  },
  {
    field: 'customStory',
    name: 'Kendi masalınız',
    title: 'Kendi masalınızı yazmak ister misiniz?',
    subtitle:
      'İsteğe bağlı. Boş bırakırsanız masal seçimlerinize göre yazılır.',
  },
] as const;
export const SUMMARY = STEPS.length;
export const TOTAL = STEPS.length + 1;

export function draftFromRecipe(
  recipe: StoryRecipe,
  { children, characters, locations, options }: Data,
  fallbackChild: number | null,
): Draft {
  // "Aynı kahramanlarla yeni masal": artık yayında olmayan seçimler boş kalır, sihirbaz o adımdan açılır
  const has = <T extends { id: number }>(list: T[], id: number | null) =>
    id !== null && list.some(x => x.id === id);
  const valid = (choices: Choice[], code: string | null) =>
    code !== null && choices.some(c => c.code === code);
  return {
    childId: has(children, recipe.childId) ? recipe.childId : fallbackChild,
    includeChild: recipe.includeChild,
    primaryCharacterId: has(characters, recipe.primaryCharacterId)
      ? recipe.primaryCharacterId
      : null,
    sideCharacterIds: recipe.sideCharacterIds.filter(id => has(characters, id)),
    locationId: has(locations, recipe.locationId) ? recipe.locationId : null,
    theme: valid(options.themes, recipe.theme) ? recipe.theme : INITIAL.theme,
    narrationStyle: valid(options.narrationStyles, recipe.narrationStyle)
      ? recipe.narrationStyle
      : INITIAL.narrationStyle,
    length: valid(options.lengths, recipe.length)
      ? (recipe.length as string)
      : INITIAL.length,
    customStory: '',
  };
}

/** Boş kalan ilk zorunlu adım; hepsi doluysa özet. */
export function firstGap(draft: Draft) {
  if (draft.childId === null) return 0;
  if (draft.primaryCharacterId === null) return 1;
  return draft.locationId === null ? 3 : SUMMARY;
}
