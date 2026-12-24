import { Text, TextInput } from 'react-native';
import ReactTestRenderer, {
  act,
  type ReactTestRenderer as Renderer,
} from 'react-test-renderer';
import type { Child } from '../src/api/children';
import ChildFormScreen from '../src/screens/children/ChildFormScreen';
import ChildrenScreen from '../src/screens/children/ChildrenScreen';
import ChildStoriesScreen from '../src/screens/children/ChildStoriesScreen';

const mockNavigate = jest.fn();
jest.mock('@react-navigation/native', () => ({
  useNavigation: () => ({ navigate: mockNavigate, goBack: jest.fn() }),
  useFocusEffect: (effect: () => void) =>
    require('react').useEffect(effect, [effect]),
}));

const ada: Child = {
  id: 7,
  name: 'Ada',
  age: 5,
  gender: 'F',
  favoriteAnimals: 'Kedi',
  favoriteColors: null,
  specialInterests: null,
  bedtimeHour: '20:15:00',
};

const reply = (status: number, body?: unknown) => ({
  ok: status < 400,
  status,
  json: async () => body,
  text: async () => (body === undefined ? '' : JSON.stringify(body)),
});
const fetchMock = jest.fn();

beforeEach(() => {
  jest.clearAllMocks();
  fetchMock.mockReset();
  globalThis.fetch = fetchMock as unknown as typeof fetch;
});

async function render(element: React.ReactElement) {
  let tree!: Renderer;
  await act(async () => {
    tree = ReactTestRenderer.create(element);
  });
  return tree;
}

const press = (tree: Renderer, label: string) =>
  act(async () => {
    tree.root
      .find(
        n =>
          n.props.accessibilityLabel === label &&
          typeof n.props.onPress === 'function',
      )
      .props.onPress();
  });
const type = (tree: Renderer, label: string, text: string) =>
  act(async () => {
    tree.root
      .findAllByType(TextInput)
      .find(n => n.props.accessibilityLabel === label)!
      .props.onChangeText(text);
  });
const shown = (tree: Renderer) =>
  tree.root
    .findAllByType(Text)
    .map(n => [n.props.children].flat().join(''))
    .join('\n');

function form(child?: Child) {
  const goBack = jest.fn();
  const replace = jest.fn();
  const props = {
    navigation: { goBack, replace },
    route: { params: child ? { child } : undefined },
  } as unknown as React.ComponentProps<typeof ChildFormScreen>;
  return { goBack, replace, element: <ChildFormScreen {...props} /> };
}

test('liste: profiller gelir, karta basınca çocuğun masalları açılır', async () => {
  fetchMock.mockResolvedValue(reply(200, [ada]));
  const tree = await render(<ChildrenScreen />);
  await press(tree, 'Ada, 5 yaş · Uyku saati 20:15');
  expect(mockNavigate).toHaveBeenCalledWith('ChildStories', { child: ada });
});

test('çocuk sayfası: yalnızca o çocuğun masalları listelenir; düzenleme ve masal oluşturma açılır', async () => {
  const story = {
    id: 3,
    childId: 7,
    title: 'Ada ve Ay Işığı',
    status: 'COMPLETED',
    statusLabel: 'Hazır',
    childName: 'Ada',
    theme: 'SHARING',
    narrationStyle: 'WARM',
    length: 'MEDIUM',
    totalScenes: 3,
    createdAt: '2026-12-01T10:00:00Z',
    completedAt: '2026-12-01T10:01:00Z',
    audioReady: false,
    coverReady: false,
    saved: true,
    expiresAt: null,
    favorite: false,
    shareStatus: 'PENDING',
  };
  fetchMock.mockImplementation(async (url: string) =>
    url.includes('/api/v1/children') ? reply(200, [ada]) : reply(200, [story]),
  );
  const navigate = jest.fn();
  const props = {
    navigation: { navigate, goBack: jest.fn() },
    route: { params: { child: ada } },
  } as unknown as React.ComponentProps<typeof ChildStoriesScreen>;
  const tree = await render(<ChildStoriesScreen {...props} />);
  expect(
    fetchMock.mock.calls.some(([u]) => u.endsWith('/api/v1/stories?childId=7')),
  ).toBe(true);
  expect(shown(tree)).toContain('Ada ve Ay Işığı');
  expect(shown(tree)).toContain('Onay bekliyor');
  await press(tree, 'Ada için masal oluştur');
  expect(navigate).toHaveBeenCalledWith('CreateStory', { childId: 7 });
  await press(tree, 'Profili düzenle');
  expect(navigate).toHaveBeenCalledWith('ChildForm', { child: ada });
});

test('liste: yüklenemezse hata, tekrar denenince boş durum görünür', async () => {
  fetchMock
    .mockRejectedValueOnce(new Error('ağ yok'))
    .mockResolvedValueOnce(reply(200, []));
  const tree = await render(<ChildrenScreen />);
  expect(shown(tree)).toContain('Sunucuya ulaşılamadı');
  await press(tree, 'Tekrar dene');
  expect(shown(tree)).toContain('Henüz çocuk eklemediniz');
});

test('ekleme: zorunlu alanlar denetlenir, geçerli form gönderilir', async () => {
  const { goBack, element } = form();
  const tree = await render(element);
  await press(tree, 'Ekle');
  expect(shown(tree)).toContain('Takma ad zorunludur');
  expect(shown(tree)).toContain('Yaş zorunludur');
  expect(fetchMock).not.toHaveBeenCalled();

  fetchMock.mockResolvedValue(reply(201, ada));
  await type(tree, 'Takma ad', ' Ada ');
  await press(tree, 'Yaş: 5');
  await press(tree, 'Ekle');
  const [url, init] = fetchMock.mock.calls[0];
  expect([url.endsWith('/api/v1/children'), init.method]).toEqual([
    true,
    'POST',
  ]);
  expect(JSON.parse(init.body)).toMatchObject({
    name: 'Ada',
    age: 5,
    favoriteAnimals: null,
    bedtimeHour: '20:30',
  });
  expect(goBack).toHaveBeenCalled();
});

test('ekleme: plan sınırı dolduysa krediler ekranı nedeniyle açılır', async () => {
  const { goBack, replace, element } = form();
  const tree = await render(element);
  fetchMock.mockResolvedValue(
    reply(409, { detail: 'Planınızda 2 çocuk var.', code: 'PLAN_LIMIT' }),
  );
  await type(tree, 'Takma ad', 'Ada');
  await press(tree, 'Yaş: 5');
  await press(tree, 'Ekle');
  expect(replace).toHaveBeenCalledWith('Credits', {
    notice: 'Planınızda 2 çocuk var.',
  });
  expect(goBack).not.toHaveBeenCalled();
});

test('düzenleme: sunucunun alan hatası gösterilir; cinsiyet ve özel saat korunur', async () => {
  const { goBack, element } = form(ada);
  const tree = await render(element);
  fetchMock.mockResolvedValue(
    reply(400, {
      detail: 'Geçersiz',
      errors: { favoriteAnimals: 'Uygun değil' },
    }),
  );
  await press(tree, 'Kaydet');
  const [url, init] = fetchMock.mock.calls[0];
  expect([url.endsWith('/api/v1/children/7'), init.method]).toEqual([
    true,
    'PUT',
  ]);
  expect(JSON.parse(init.body)).toMatchObject({
    gender: 'F',
    bedtimeHour: '20:15',
  });
  expect(shown(tree)).toContain('Uygun değil');
  expect(goBack).not.toHaveBeenCalled();
});

test('kaldırma: onaylanmadan istek gitmez', async () => {
  const { goBack, element } = form(ada);
  const tree = await render(element);
  await press(tree, 'Profili kaldır');
  expect(fetchMock).not.toHaveBeenCalled();
  fetchMock.mockResolvedValue(reply(204));
  const buttons = tree.root.findAll(
    n =>
      n.props.accessibilityLabel === 'Profili kaldır' &&
      typeof n.props.onPress === 'function',
  );
  await act(async () => buttons[buttons.length - 1].props.onPress());
  expect(fetchMock.mock.calls[0][1].method).toBe('DELETE');
  expect(goBack).toHaveBeenCalled();
});
