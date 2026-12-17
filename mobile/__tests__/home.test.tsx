import { Share, Text, TextInput } from 'react-native';
import ReactTestRenderer, {
  act,
  type ReactTestRenderer as Renderer,
} from 'react-test-renderer';
import HomeScreen, { greeting } from '../src/screens/home/HomeScreen';
import ChangePasswordScreen from '../src/screens/profile/ChangePasswordScreen';
import DeleteAccountScreen from '../src/screens/profile/DeleteAccountScreen';
import EditNameScreen from '../src/screens/profile/EditNameScreen';
import ProfileScreen from '../src/screens/profile/ProfileScreen';
import { authHeaders, startSession } from '../src/api/client';

const mockNavigate = jest.fn();
const mockLogout = jest.fn(async () => {});
jest.mock('@react-navigation/native', () => ({
  useNavigation: () => ({ navigate: mockNavigate }),
  useFocusEffect: (effect: () => void) =>
    require('react').useEffect(effect, [effect]),
}));
jest.mock('../src/auth/AuthContext', () => ({
  useAuth: () => ({ logout: mockLogout }),
}));

const account = {
  firstName: 'Elif',
  lastName: 'Kaya',
  email: 'a@b.c',
  emailVerified: true,
  memberSince: '2026-01-05T10:00:00Z',
  children: 1,
  stories: 4,
  storyCredits: 3,
  interactiveCredits: 1,
};
const story = (id: number) => ({
  id,
  title: `Masal ${id}`,
  status: 'COMPLETED',
  statusLabel: 'Hazır',
  theme: 'Paylaşma',
  childName: 'Ada',
  audioReady: false,
  coverReady: false,
  saved: true,
  expiresAt: null,
});
const reply = (status: number, body?: unknown) => ({
  ok: status < 400,
  status,
  json: async () => body,
  text: async () => (body === undefined ? '' : JSON.stringify(body)),
});

let routes: Record<string, () => unknown>;
let calls: { key: string; body: unknown }[];
let tree: Renderer;
const navigation = { goBack: jest.fn() };

beforeEach(() => {
  jest.clearAllMocks();
  calls = [];
  routes = {
    'GET /account': () => reply(200, account),
    'GET /children': () => reply(200, [{ id: 7, name: 'Ada', age: 5 }]),
    'GET /stories': () => reply(200, [1, 2, 3, 4].map(story)),
    'GET /stories/latest': () => reply(204),
  };
  globalThis.fetch = jest.fn(
    async (url: string, init: { method: string; body?: string }) => {
      const key = `${init.method} ${url.split('/api/v1')[1]}`;
      calls.push({ key, body: init.body ? JSON.parse(init.body) : undefined });
      return routes[key]?.() ?? reply(500, { detail: 'Sunucu hatası' });
    },
  ) as unknown as typeof fetch;
});
afterEach(() => act(async () => tree.unmount()));

async function render(element: React.ReactElement) {
  await act(async () => {
    tree = ReactTestRenderer.create(element);
  });
}
/** Yığın ekranını gezinme özellikleriyle açar. */
const screen = (Component: React.ComponentType<any>, params?: object) =>
  render(<Component navigation={navigation} route={{ params }} />);
const press = (label: string) =>
  act(async () => {
    tree.root
      .find(
        n =>
          n.props.accessibilityLabel === label &&
          typeof n.props.onPress === 'function',
      )
      .props.onPress();
  });
const type = (label: string, text: string) =>
  act(async () => {
    tree.root
      .findAllByType(TextInput)
      .find(n => n.props.accessibilityLabel === label)!
      .props.onChangeText(text);
  });
const shown = () =>
  tree.root
    .findAllByType(Text)
    .map(n => [n.props.children].flat().join(''))
    .join('\n');
const sent = (key: string) => calls.filter(c => c.key === key);

describe('ana sayfa', () => {
  test('ad, kredi, çocuk kısayolu ve son üç masal', async () => {
    await render(<HomeScreen />);
    expect(shown()).toContain(', Elif');
    expect(shown()).toContain('Kalan masal krediniz: 3');
    expect(shown()).toContain('Masal 3');
    expect(shown()).not.toContain('Masal 4');
    expect(shown()).not.toContain('Nasıl çalışır');
    await press('Ada için masal oluştur');
    expect(mockNavigate).toHaveBeenCalledWith('CreateStory', { childId: 7 });
    await press('Bütün masallar (4)');
    expect(mockNavigate).toHaveBeenCalledWith('Tabs', { screen: 'Stories' });
  });

  test('masal yoksa nasıl çalıştığı, kredi yoksa nedeni görünür', async () => {
    routes['GET /stories'] = () => reply(200, []);
    routes['GET /account'] = () => reply(200, { ...account, storyCredits: 0 });
    await render(<HomeScreen />);
    expect(shown()).toContain('Nasıl çalışır');
    expect(shown()).toContain('Masal krediniz kalmadı');
  });

  test('yüklenemezse hata verir, tekrar denenir', async () => {
    const ok = routes['GET /account'];
    delete routes['GET /account'];
    await render(<HomeScreen />);
    expect(shown()).toContain('Sunucu hatası');
    routes['GET /account'] = ok;
    await press('Tekrar dene');
    expect(shown()).toContain(', Elif');
    expect(shown()).not.toContain('Sunucu hatası');
  });

  test('selamlama saate göre', () => {
    expect([6, 12, 18, 23, 2].map(h => greeting(h).hello)).toEqual([
      'Günaydın',
      'İyi günler',
      'İyi akşamlar',
      'İyi geceler',
      'İyi geceler',
    ]);
  });
});

describe('profil', () => {
  test('hesap özeti, dışa aktarma ve çıkış', async () => {
    const share = jest
      .spyOn(Share, 'share')
      .mockResolvedValue({ action: 'sharedAction' } as never);
    routes['GET /account/export'] = () => reply(200, { hesap: { ad: 'Elif' } });
    await render(<ProfileScreen />);
    expect(shown()).toContain('a@b.c');
    expect(shown()).toContain('5 Ocak 2026');
    await press('Verilerimi dışa aktar');
    expect((share.mock.calls[0][0] as { message: string }).message).toContain(
      '"ad": "Elif"',
    );
    routes['GET /account/export'] = () => reply(200, 'x'.repeat(200_001));
    await press('Verilerimi dışa aktar');
    expect(share).toHaveBeenCalledTimes(1);
    expect(shown()).toContain('paylaşılamayacak kadar büyük');
    await press('Çıkış yap');
    expect(mockLogout).toHaveBeenCalled();
  });

  test('hesap yüklenemese de çıkış yapılabilir', async () => {
    routes = {};
    await render(<ProfileScreen />);
    expect(shown()).toContain('Hesap bilgileri yüklenemedi');
    await press('Çıkış yap');
    expect(mockLogout).toHaveBeenCalled();
  });

  test('ad: boş olamaz, kaydedilince geri döner', async () => {
    routes['PUT /account/name'] = () => reply(200, account);
    await screen(EditNameScreen, { account });
    await type('Ad', ' ');
    await press('Kaydet');
    expect(shown()).toContain('Ad zorunludur');
    expect(calls).toHaveLength(0);
    await type('Ad', ' Ece ');
    await press('Kaydet');
    expect(sent('PUT /account/name')[0].body).toEqual({
      firstName: 'Ece',
      lastName: 'Kaya',
    });
    expect(navigation.goBack).toHaveBeenCalled();
  });

  test('parola: yanlışsa alan hatası, değişince yeni oturum kullanılır', async () => {
    await startSession({
      accessToken: 'eski',
      refreshToken: 'r1',
      tokenType: 'Bearer',
      expiresIn: 900,
    });
    routes['POST /account/password'] = () =>
      reply(400, {
        detail: 'Geçersiz',
        errors: { currentPassword: 'Mevcut parola yanlış' },
      });
    await screen(ChangePasswordScreen);
    await type('Mevcut parola', 'yanlis');
    await type('Yeni parola', 'YeniParola1');
    await press('Parolayı değiştir');
    expect(shown()).toContain('Mevcut parola yanlış');
    routes['POST /account/password'] = () =>
      reply(200, {
        accessToken: 'yeni',
        refreshToken: 'r2',
        tokenType: 'Bearer',
        expiresIn: 900,
      });
    await press('Parolayı değiştir');
    expect(shown()).toContain('Parolanız değişti');
    expect(await authHeaders()).toEqual({ Authorization: 'Bearer yeni' });
  });

  test('hesap silme: onay ve parola ister, silinince oturum kapanır', async () => {
    await screen(DeleteAccountScreen);
    await press('Kalıcı olarak sil');
    expect(calls).toHaveLength(0);
    expect(shown()).toContain('Parolanızı yazın');
    await type('Onaylamak için SİL yazın', 'SİL');
    await type('Parolanız', 'yanlis');
    routes['POST /account/delete'] = () =>
      reply(400, { detail: 'Geçersiz', errors: { password: 'Parola yanlış' } });
    await press('Kalıcı olarak sil');
    expect(shown()).toContain('Parola yanlış');
    expect(mockLogout).not.toHaveBeenCalled();
    routes['POST /account/delete'] = () => reply(204);
    await press('Kalıcı olarak sil');
    expect(sent('POST /account/delete')[1].body).toEqual({
      confirmWord: 'SİL',
      password: 'yanlis',
    });
    expect(mockLogout).toHaveBeenCalled();
  });
});
