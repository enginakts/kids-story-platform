import { ScrollView, Text, TextInput } from 'react-native';
import Video from 'react-native-video';
import ReactTestRenderer, {
  act,
  type ReactTestRenderer as Renderer,
} from 'react-test-renderer';
import StoriesScreen from '../src/screens/stories/StoriesScreen';
import { timeLeft } from '../src/screens/stories/StoryCards';
import StoryReaderScreen from '../src/screens/stories/StoryReaderScreen';
import { wordAt } from '../src/screens/stories/reading';

const mockNavigate = jest.fn();
jest.mock('@react-navigation/native', () => ({
  useNavigation: () => ({ navigate: mockNavigate }),
  useFocusEffect: (effect: () => void) =>
    require('react').useEffect(effect, [effect]),
}));

const story = {
  id: 42,
  title: 'Çilek Sepeti',
  status: 'COMPLETED',
  statusLabel: 'Hazır',
  theme: 'Paylaşma',
  childName: 'Ada',
  audioReady: true,
  coverReady: false,
  saved: false,
  expiresAt: new Date(Date.now() + 5.5 * 3_600_000).toISOString(),
};
const scene = (n: number, audio = true) => ({
  sceneNumber: n,
  text: `Bir varmış, ${n} yokmuş.`,
  imageUrl: null,
  audioUrl: audio ? `/api/v1/stories/42/scenes/${n}/audio` : null,
  audioDurationSeconds: 4,
});
const ready = { status: 'READY', ready: 2, total: 2 };
const detail = {
  story,
  narrationStyle: 'WARM',
  scenes: [scene(1), scene(2)],
  audio: ready,
  images: ready,
};

const reply = (status: number, body?: unknown) => ({
  ok: status < 400,
  status,
  json: async () => body,
  text: async () => (body === undefined ? '' : JSON.stringify(body)),
});
/** "YÖNTEM yol" → yanıt; istekler `calls` içinde toplanır. */
let routes: Record<string, () => unknown>;
let calls: { key: string; body: unknown }[];
let tree: Renderer;
const navigation = { goBack: jest.fn(), replace: jest.fn() };

beforeEach(() => {
  jest.clearAllMocks();
  jest.useFakeTimers();
  calls = [];
  routes = { 'GET /42': () => reply(200, detail) };
  globalThis.fetch = jest.fn(
    async (url: string, init: { method: string; body?: string }) => {
      const key = `${init.method} ${url.split('/api/v1/stories')[1]}`;
      calls.push({ key, body: init.body ? JSON.parse(init.body) : undefined });
      return routes[key]?.() ?? reply(404, { detail: 'Masal bulunamadı' });
    },
  ) as unknown as typeof fetch;
});
afterEach(async () => {
  await act(async () => tree?.unmount());
  jest.useRealTimers();
});

async function render(element: React.ReactElement) {
  await act(async () => {
    tree = ReactTestRenderer.create(element);
  });
}
const reader = () =>
  render(
    <StoryReaderScreen
      {...({
        navigation,
        route: { params: { storyId: 42 } },
      } as unknown as React.ComponentProps<typeof StoryReaderScreen>)}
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
const video = () => tree.root.findAllByType(Video)[0];
const emit = (event: 'onLoad' | 'onProgress' | 'onEnd', data?: unknown) =>
  act(async () => {
    (video().props as Record<string, (d: unknown) => void>)[event](data);
  });
const tick = (ms: number) =>
  act(async () => {
    await jest.advanceTimersByTimeAsync(ms);
  });

describe('okuyucu', () => {
  test('ses çalar, sahne bitince sonrakine geçer, masalın sonunda durur', async () => {
    await reader();
    expect(shown()).toContain('Sahne 1 / 2');
    expect(video()).toBeUndefined(); // dinlenmeden ses indirilmez
    await press('Bu sahneyi dinle');
    expect(video().props.source).toMatchObject({
      uri: expect.stringContaining('/scenes/1/audio'),
    });
    expect(video().props.paused).toBe(false);
    await press('Duraklat');
    expect(video().props.paused).toBe(true);
    await press('Bu sahneyi dinle');
    await emit('onEnd');
    await tick(700);
    expect(shown()).toContain('Sahne 2 / 2');
    expect(video().props.source.uri).toContain('/scenes/2/audio');
    await emit('onEnd');
    await tick(700);
    expect(shown()).toContain('Masalın sonu');
    expect(video()).toBeUndefined();
  });

  test('kendiliğinden çevirme kapalıysa sahnede kalır ve baştan dinlenebilir', async () => {
    await reader();
    const box = tree.root.find(
      n =>
        n.props.accessibilityRole === 'checkbox' &&
        typeof n.props.onPress === 'function',
    );
    await act(async () => box.props.onPress());
    await press('Bu sahneyi dinle');
    await emit('onEnd');
    await tick(5000);
    expect(shown()).toContain('Sahne 1 / 2');
    await press('Bu sahneyi dinle');
    expect(video().props.paused).toBe(false);
  });

  test('kaydırınca sahne değişir, çalan ses yeni sahneden sürer', async () => {
    await reader();
    await press('Bu sahneyi dinle');
    const { width } = require('react-native').Dimensions.get('window');
    await act(async () => {
      tree.root.findAllByType(ScrollView)[0].props.onScroll({
        nativeEvent: { contentOffset: { x: width, y: 0 } },
      });
    });
    expect(shown()).toContain('Sahne 2 / 2');
    expect(video().props.source.uri).toContain('/scenes/2/audio');
  });

  test('okunan kelime vurgulanır', async () => {
    await reader();
    await press('Bu sahneyi dinle');
    await emit('onLoad', { duration: 4 });
    await emit('onProgress', { currentTime: 0.1 });
    expect(tree.root.findAllByType(Text).map(n => n.props.children)).toContain(
      'Bir',
    );
  });

  test('ses hazırlanamadıysa yeniden istenir; hazırlanırken yoklanır', async () => {
    let audio = { status: 'FAILED', ready: 0, total: 2 };
    routes['GET /42'] = () =>
      reply(200, {
        ...detail,
        audio,
        scenes: [scene(1, false), scene(2, false)],
      });
    routes['POST /42/audio'] = () => {
      audio = { status: 'PREPARING', ready: 0, total: 2 };
      return reply(202, audio);
    };
    await reader();
    expect(find('Bu sahnenin sesi henüz hazır değil').props.disabled).toBe(
      true,
    );
    await press('Sesi yeniden hazırla');
    expect(shown()).toContain('Masal seslendiriliyor: 0 / 2');
    audio = ready;
    await tick(4000);
    expect(shown()).not.toContain('seslendiriliyor');
    const count = calls.length;
    await tick(20_000);
    expect(calls.length).toBe(count); // yoklama durdu
  });

  test('yeni adla kaydedilir; sunucunun başlık hatası alanda görünür', async () => {
    await reader();
    await press('Masalı kaydet');
    routes['POST /42/save'] = () =>
      reply(400, { detail: 'Geçersiz', errors: { title: 'Uygun değil' } });
    await act(async () =>
      tree.root.findByType(TextInput).props.onChangeText(' Yeni ad '),
    );
    await press('Kaydet');
    expect(shown()).toContain('Uygun değil');
    routes['POST /42/save'] = () => reply(200, { ...story, saved: true });
    routes['GET /42'] = () =>
      reply(200, { ...detail, story: { ...story, saved: true } });
    await press('Kaydet');
    expect(calls.filter(c => c.key === 'POST /42/save')[1].body).toEqual({
      title: 'Yeni ad',
    });
    expect(shown()).toContain('Yeni bir masal');
  });

  test('"Kaydetme" onaydan sonra siler ve kapatır', async () => {
    routes['POST /42/discard'] = () => reply(204);
    await reader();
    await press('Kaydetme');
    expect(calls.some(c => c.key === 'POST /42/discard')).toBe(false);
    await press('Masalı sil');
    expect(calls.some(c => c.key === 'POST /42/discard')).toBe(true);
    expect(navigation.goBack).toHaveBeenCalled();
  });

  test('hazırlanan masal bekleme ekranına gider, bulunamayan hata gösterir', async () => {
    routes['GET /42'] = () =>
      reply(200, { ...detail, story: { ...story, status: 'GENERATING' } });
    await reader();
    expect(navigation.replace).toHaveBeenCalledWith('StoryProgress', {
      storyId: 42,
    });
    await act(async () => tree.unmount());
    routes = {};
    await reader();
    expect(shown()).toContain('Masal bulunamadı');
  });
});

describe('Masallarım', () => {
  test('kayıtlı masallar ve son üretilen; dokununca okuyucu açılır', async () => {
    routes = {
      'GET ': () =>
        reply(200, [{ ...story, id: 7, title: 'Eski Masal', saved: true }]),
      'GET /latest': () => reply(200, story),
    };
    await render(<StoriesScreen />);
    expect(shown()).toContain('6 saat içinde silinir');
    await press('Aç ve kaydet');
    expect(mockNavigate).toHaveBeenCalledWith('StoryReader', { storyId: 42 });
    await press('Eski Masal, Ada için · Paylaşma, Hazır, Sesli');
    expect(mockNavigate).toHaveBeenCalledWith('StoryReader', { storyId: 7 });
  });

  test('masal yoksa boş durum, yüklenemezse hata', async () => {
    routes = {
      'GET ': () => reply(200, []),
      'GET /latest': () => reply(204),
    };
    await render(<StoriesScreen />);
    expect(shown()).toContain('Henüz kayıtlı masalınız yok');
    await act(async () => tree.unmount());
    routes = { 'GET ': () => reply(500, { detail: 'Sunucu hatası' }) };
    await render(<StoriesScreen />);
    expect(shown()).toContain('Masallar yüklenemedi');
  });
});

test('kelime tahmini baştan sona ilerler; kalan süre en az 1 saat', () => {
  const text = 'Bir varmış, bir yokmuş.';
  const word = (ratio: number) => {
    const w = wordAt(text, ratio);
    return w && text.slice(w.start, w.end);
  };
  expect([word(0), word(0.3), word(0.99), word(1)]).toEqual([
    'Bir',
    'varmış,',
    'yokmuş.',
    null,
  ]);
  expect(
    timeLeft('2026-01-01T00:10:00Z', Date.parse('2026-01-01T00:00:00Z')),
  ).toContain('1 saat');
});
