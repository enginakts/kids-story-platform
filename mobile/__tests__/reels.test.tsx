import { Text, View } from 'react-native';
import ReactTestRenderer, {
  act,
  type ReactTestRenderer as Renderer,
} from 'react-test-renderer';
import type { Reel } from '../src/api/reels';
import ReelsScreen from '../src/screens/reels/ReelsScreen';

const mockNavigate = jest.fn();
jest.mock('@react-navigation/native', () => ({
  useNavigation: () => ({ navigate: mockNavigate }),
  useFocusEffect: (effect: () => void) =>
    require('react').useEffect(effect, [effect]),
}));

const reel: Reel = {
  id: 21,
  title: "Minik'in Paylaşma Günü",
  theme: 'Paylaşmak',
  heroName: 'Pamuk',
  heroSpecies: 'tavşan',
  locationName: 'Çiçekli Orman',
  scenes: [
    {
      sceneNumber: 1,
      text: 'Minik sepeti açtı.',
      imageUrl: null,
      audioUrl: null,
      audioDurationSeconds: null,
    },
    {
      sceneNumber: 2,
      text: 'Pamuk çilekleri paylaştı.',
      imageUrl: null,
      audioUrl: null,
      audioDurationSeconds: null,
    },
  ],
  likes: 2,
  liked: false,
  mine: false,
  publishedAt: '2026-12-19T10:00:00Z',
  recipe: {
    childId: null,
    primaryCharacterId: 1,
    sideCharacterIds: [],
    locationId: 4,
    theme: 'SHARING',
    narrationStyle: 'WARM',
    length: 'MEDIUM',
    includeChild: true,
  },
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

async function render() {
  let tree!: Renderer;
  await act(async () => {
    tree = ReactTestRenderer.create(<ReelsScreen />);
  });
  // Akış, yüksekliği ölçüldükten sonra çizilir
  await act(async () => {
    tree.root
      .findAllByType(View)
      .find(n => typeof n.props.onLayout === 'function')!
      .props.onLayout({ nativeEvent: { layout: { height: 700, width: 411 } } });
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
const shown = (tree: Renderer) =>
  tree.root
    .findAllByType(Text)
    .map(n => [n.props.children].flat().join(''))
    .join('\n');

test('akış: paylaşılan masal sahne sahne gezilir', async () => {
  fetchMock.mockResolvedValue(reply(200, [reel]));
  const tree = await render();
  expect(fetchMock.mock.calls[0][0]).toContain('/api/v1/reels?page=0');
  expect(shown(tree)).toContain("Minik'in Paylaşma Günü");
  expect(shown(tree)).toContain('Minik sepeti açtı.');
  await press(tree, 'Sonraki sahne');
  expect(shown(tree)).toContain('Pamuk çilekleri paylaştı.');
  // Seslendirmesi paylaşılmayan masalda dinle düğmesi yok
  expect(
    tree.root.findAll(n => n.props.accessibilityLabel === 'Bu sahneyi dinle'),
  ).toHaveLength(0);
});

test('beğeni hemen sayılır, sunucunun sayısıyla düzeltilir; hata olursa geri alınır', async () => {
  fetchMock
    .mockResolvedValueOnce(reply(200, [reel]))
    .mockResolvedValueOnce(reply(200, { liked: true, likes: 5 }))
    .mockRejectedValueOnce(new Error('ağ yok'));
  const tree = await render();
  await press(tree, 'Beğen');
  const [url, init] = fetchMock.mock.calls[1];
  expect([url.endsWith('/api/v1/reels/21/like'), init.method]).toEqual([
    true,
    'PUT',
  ]);
  expect(shown(tree)).toContain('5');
  await press(tree, 'Beğeniyi geri al');
  expect(
    tree.root.findAll(n => n.props.accessibilityLabel === 'Beğeniyi geri al')
      .length,
  ).toBeGreaterThan(0);
});

test('"Ben de oluşturayım" sihirbazı aynı tarifle açar', async () => {
  fetchMock.mockResolvedValue(reply(200, [reel]));
  const tree = await render();
  await press(tree, 'Ben de oluşturayım');
  expect(mockNavigate).toHaveBeenCalledWith('CreateStory', {
    recipe: reel.recipe,
  });
});

test('boş akışta paylaşmanın nasıl yapılacağı anlatılır', async () => {
  fetchMock.mockResolvedValue(reply(200, []));
  const tree = await render();
  expect(shown(tree)).toContain('Henüz paylaşılan masal yok');
});

test('paket yoksa akış yerine kilit ekranı çıkar ve paketlere götürür', async () => {
  const detail = 'Keşfet için bir kredi paketi seçmeniz gerekir.';
  fetchMock.mockResolvedValue(reply(409, { detail, code: 'PLAN_REQUIRED' }));
  const tree = await render();
  expect(shown(tree)).toContain('Keşfet, paket alan ailelere açık');
  expect(shown(tree)).toContain(detail);
  expect(shown(tree)).not.toContain(reel.title);
  await press(tree, 'Paketleri gör');
  expect(mockNavigate).toHaveBeenCalledWith('Credits');
});
