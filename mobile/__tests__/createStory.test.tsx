import { Text, TextInput } from 'react-native';
import ReactTestRenderer, {
  act,
  type ReactTestRenderer as Renderer,
} from 'react-test-renderer';
import CreateStoryScreen from '../src/screens/create/CreateStoryScreen';
import StoryProgressScreen from '../src/screens/create/StoryProgressScreen';

const child = (id: number, name: string) => ({ id, name, age: 5 });
const character = (id: number, name: string) => ({
  id,
  name,
  species: 'Tavşan',
  colorHex: null,
  images: [],
  artUrl: null,
});
const account = { email: 'a@b.c', emailVerified: true, storyCredits: 3 };
const base: Record<string, unknown> = {
  '/api/v1/children': [child(1, 'Ada'), child(2, 'Can')],
  '/api/v1/characters': ['Pamuk', 'Leo', 'Fikri', 'Mavi'].map((n, i) =>
    character(i + 10, n),
  ),
  '/api/v1/locations': [
    { id: 20, name: 'Çiçekli Orman', environmentType: 'Orman', images: [] },
  ],
  '/api/v1/stories/options': {
    themes: [{ code: 'SHARING', label: 'Paylaşma' }],
    narrationStyles: [{ code: 'WARM', label: 'Sıcak ve sakin' }],
    lengths: [{ code: 'MEDIUM', label: 'Orta (5 sahne)' }],
  },
  '/api/v1/account': account,
};

const reply = (status: number, body: unknown) => ({
  ok: status < 400,
  status,
  json: async () => body,
  text: async () => JSON.stringify(body),
});
const posts: unknown[] = [];

function serve(
  routes: Record<string, unknown>,
  onPost: () => unknown = () => reply(202, { id: 42 }),
) {
  posts.length = 0;
  globalThis.fetch = jest.fn(
    async (url: string, init: { method: string; body?: string }) => {
      if (init.method === 'POST') {
        posts.push(JSON.parse(init.body ?? 'null'));
        return onPost();
      }
      const path = Object.keys(routes).find(p => url.endsWith(p));
      return path
        ? reply(200, routes[path])
        : reply(404, { detail: 'Masal bulunamadı' });
    },
  ) as unknown as typeof fetch;
}

const navigation = {
  isFocused: () => true,
  addListener: jest.fn((_: string, _run: () => void) => () => {}),
  goBack: jest.fn(),
  navigate: jest.fn(),
  replace: jest.fn(),
  popToTop: jest.fn(),
};
let tree: Renderer;

async function render(element: React.ReactElement) {
  await act(async () => {
    tree = ReactTestRenderer.create(element);
  });
}
const wizard = (params?: object) =>
  render(
    <CreateStoryScreen
      {...({ navigation, route: { params } } as unknown as React.ComponentProps<
        typeof CreateStoryScreen
      >)}
    />,
  );
const find = (label: string) =>
  tree.root.find(
    n =>
      n.props.accessibilityLabel === label &&
      typeof n.props.onPress === 'function',
  );
const press = (label: string) =>
  act(async () => {
    find(label).props.onPress();
  });
const shown = () =>
  tree.root
    .findAllByType(Text)
    .map(n => [n.props.children].flat().join(''))
    .join('\n');

/** Özet ekranına kadar ilerler. */
async function toSummary() {
  await press('Ada, 5 yaş');
  await press('Devam');
  await press('Pamuk, Tavşan');
  await press('Devam');
  await press('Leo, Tavşan');
  await press('Fikri, Tavşan');
  await press('Devam');
  await press('Çiçekli Orman, Orman');
  for (let i = 0; i < 5; i++) await press('Devam');
}

beforeEach(() => jest.clearAllMocks());
afterEach(async () => {
  await act(async () => tree.unmount());
  jest.useRealTimers();
});

test('seçim yapılmadan ilerlenmez; geri dönünce seçimler korunur', async () => {
  serve(base);
  await wizard();
  await press('Devam');
  expect(shown()).toContain('Lütfen bir çocuk seçin');
  await press('Ada, 5 yaş');
  await press('Devam');
  expect(shown()).toContain('Masalın kahramanı kim?');
  await press('Önceki adım');
  expect(find('Ada, 5 yaş').props.accessibilityState.checked).toBe(true);
});

test('en fazla iki yan karakter; ana karakter yan karakter olamaz', async () => {
  serve(base);
  await wizard();
  await toSummary();
  await press('Yan karakterler: Leo, Fikri');
  expect(find('Mavi, Tavşan').props.disabled).toBe(true);
  expect(shown()).not.toContain('Pamuk');
  await press('Özete dön');
  // Yan karakter ana karakter yapılınca yanlardan çıkar
  await press('Ana karakter: Pamuk');
  await press('Leo, Tavşan');
  await press('Özete dön');
  expect(find('Yan karakterler: Fikri')).toBeTruthy();
});

test('masal bir kez gönderilir ve bekleme ekranı açılır', async () => {
  serve(base);
  await wizard();
  await toSummary();
  const submit = find('Masalı oluştur (1 kredi)').props.onPress;
  await act(async () => {
    submit();
    submit(); // çift dokunuş
  });
  expect(posts).toEqual([
    {
      requestId: expect.any(String),
      childId: 1,
      includeChild: true,
      primaryCharacterId: 10,
      sideCharacterIds: [11, 12],
      locationId: 20,
      theme: 'SHARING',
      narrationStyle: 'WARM',
      length: 'MEDIUM',
    },
  ]);
  expect(navigation.replace).toHaveBeenCalledWith('StoryProgress', {
    storyId: 42,
  });
});

test('bağlantı kopunca yeniden gönderim aynı anahtarı taşır; seçim değişirse yenilenir', async () => {
  serve(base, () => {
    throw new TypeError('Network request failed');
  });
  await wizard();
  await toSummary();
  await press('Masalı oluştur (1 kredi)');
  await press('Masalı oluştur (1 kredi)');
  await press('Yan karakterler: Leo, Fikri');
  await press('Leo, Tavşan');
  await press('Özete dön');
  await press('Masalı oluştur (1 kredi)');
  const ids = posts.map(p => (p as { requestId: string }).requestId);
  expect(ids).toHaveLength(3);
  expect(ids[1]).toBe(ids[0]);
  expect(ids[2]).not.toBe(ids[0]);
});

test('kredi bitmişse krediler ekranı nedeniyle açılır', async () => {
  serve(base, () =>
    reply(409, { detail: 'Masal krediniz kalmadı.', code: 'NO_CREDITS' }),
  );
  await wizard();
  await toSummary();
  await press('Masalı oluştur (1 kredi)');
  expect(navigation.navigate).toHaveBeenCalledWith('Credits', {
    notice: 'Masal krediniz kalmadı.',
  });
});

test('sunucunun alan hatası ilgili adımda gösterilir', async () => {
  serve(base, () =>
    reply(400, {
      detail: 'Geçersiz',
      errors: { locationId: 'Mekân bulunamadı' },
    }),
  );
  await wizard();
  await toSummary();
  await press('Masalı oluştur (1 kredi)');
  expect(shown()).toContain('Masal nerede geçsin?');
  expect(shown()).toContain('Mekân bulunamadı');
});

test('kendi masalı gönderilir; denetime takılırsa o adımda gösterilir', async () => {
  serve(base, () =>
    reply(400, {
      detail: 'Geçersiz',
      errors: { customStory: '"kavga" ifadesi çocuk masalı için uygun değil.' },
    }),
  );
  await wizard();
  await toSummary();
  await press('Önceki adım');
  expect(shown()).toContain('Kendi masalınızı yazmak ister misiniz?');
  await act(async () =>
    tree.root
      .findByType(TextInput)
      .props.onChangeText('Pamuk yavru kuşa yuvasını bulmasında yardım eder.'),
  );
  await press('Devam');
  await press('Masalı oluştur (1 kredi)');
  expect(posts[0]).toMatchObject({
    customStory: 'Pamuk yavru kuşa yuvasını bulmasında yardım eder.',
  });
  expect(shown()).toContain('Kendi masalınızı yazmak ister misiniz?');
  expect(shown()).toContain('"kavga" ifadesi çocuk masalı için uygun değil.');
});

test.each([
  [{ ...account, storyCredits: 0 }, 'Masal krediniz kalmadı'],
  [{ ...account, emailVerified: false }, 'Önce e-posta adresinizi doğrulayın'],
])(
  'engel varsa düğme kapalı ve nedeni yazılı (%#)',
  async (blocked, reason) => {
    serve({ ...base, '/api/v1/account': blocked });
    await wizard();
    expect(shown()).toContain(reason);
    await toSummary();
    expect(shown()).toContain(reason);
    expect(find('Masalı oluştur (1 kredi)').props.disabled).toBe(true);
  },
);

test('çocuk kısayolundan gelince o çocuk seçili başlar', async () => {
  serve(base);
  await wizard({ childId: 2 });
  expect(find('Can, 5 yaş').props.accessibilityState.checked).toBe(true);
});

test('çocuk yoksa profil eklemeye yönlendirir', async () => {
  serve({ ...base, '/api/v1/children': [] });
  await wizard();
  await press('Çocuk ekle');
  expect(navigation.replace).toHaveBeenCalledWith('ChildForm');
});

describe('bekleme ekranı', () => {
  const story = {
    id: 42,
    title: 'Yeni masal',
    status: 'PENDING',
    theme: 'Paylaşma',
    childName: 'Ada',
    saved: false,
  };
  const progress = () =>
    render(
      <StoryProgressScreen
        {...({
          navigation,
          route: { params: { storyId: 42 } },
        } as unknown as React.ComponentProps<typeof StoryProgressScreen>)}
      />,
    );
  const tick = () => act(async () => jest.advanceTimersByTimeAsync(4000));

  test('hazır olana kadar yoklar, sonra okuyucuyu açar', async () => {
    jest.useFakeTimers();
    const detail = { story };
    serve({ '/stories/42': detail });
    await progress();
    expect(shown()).toContain('Masalınız hazırlanıyor');
    detail.story = { ...story, status: 'COMPLETED' };
    await tick();
    expect(navigation.replace).toHaveBeenCalledWith('StoryReader', {
      storyId: 42,
    });
    const calls = (globalThis.fetch as jest.Mock).mock.calls.length;
    await tick();
    expect((globalThis.fetch as jest.Mock).mock.calls.length).toBe(calls); // yoklama durdu
  });

  test('başarısız masalda iade bilgisi ve yeniden deneme', async () => {
    serve({ '/stories/42': { story: { ...story, status: 'FAILED' } } });
    await progress();
    expect(shown()).toContain('iade edildi');
    await press('Yeniden dene');
    expect(navigation.replace).toHaveBeenCalledWith('CreateStory');
  });

  test('bulunamayan masalda durur', async () => {
    serve({});
    await progress();
    expect(shown()).toContain('Masal bulunamadı');
  });
});

test('"aynı kahramanlarla yeni masal": seçimler dolu gelir, özetten gönderilir', async () => {
  serve(base);
  await wizard({
    recipe: {
      childId: 2,
      primaryCharacterId: 11,
      sideCharacterIds: [12, 99], // 99 artık yayında değil: atlanır
      locationId: 20,
      theme: 'SHARING',
      narrationStyle: 'WARM',
      length: 'LONG', // seçeneklerde yok: varsayılan kullanılır
      includeChild: false,
    },
  });
  expect(shown()).toContain('Her şey hazır mı?');
  await press('Masalı oluştur (1 kredi)');
  expect(posts).toEqual([
    {
      requestId: expect.any(String),
      childId: 2,
      includeChild: false,
      primaryCharacterId: 11,
      sideCharacterIds: [12],
      locationId: 20,
      theme: 'SHARING',
      narrationStyle: 'WARM',
      length: 'MEDIUM',
    },
  ]);
});

test('tarifteki mekân kaldırıldıysa sihirbaz mekân adımında açılır', async () => {
  serve(base);
  await wizard({
    recipe: {
      childId: 1,
      primaryCharacterId: 10,
      sideCharacterIds: [],
      locationId: 77,
      theme: 'SHARING',
      narrationStyle: 'WARM',
      length: 'MEDIUM',
      includeChild: true,
    },
  });
  expect(shown()).toContain('Masal nerede geçsin?');
});
