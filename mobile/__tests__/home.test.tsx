import { AppState, Linking, Share, Text, TextInput } from 'react-native';
import ReactTestRenderer, {
  act,
  type ReactTestRenderer as Renderer,
} from 'react-test-renderer';
import HomeScreen, { greeting } from '../src/screens/home/HomeScreen';
import BillingContactScreen from '../src/screens/profile/BillingContactScreen';
import CreditsScreen from '../src/screens/profile/CreditsScreen';
import ChangePasswordScreen from '../src/screens/profile/ChangePasswordScreen';
import DeleteAccountScreen from '../src/screens/profile/DeleteAccountScreen';
import EditNameScreen from '../src/screens/profile/EditNameScreen';
import ProfileScreen from '../src/screens/profile/ProfileScreen';
import { startSession } from '../src/api/client';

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
  purchasesAvailable: false,
  packagesVisible: false,
  planUntil: null,
  planNotice: null,
  discoverAds: true,
  hasPassword: true,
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
const navigation = { goBack: jest.fn(), navigate: jest.fn() };

beforeEach(() => {
  jest.clearAllMocks();
  calls = [];
  routes = {
    'GET /account': () => reply(200, account),
    'GET /children': () => reply(200, [{ id: 7, name: 'Ada', age: 5 }]),
    'GET /stories': () => reply(200, [1, 2, 3, 4].map(story)),
    'GET /stories/latest': () => reply(204),
    'GET /stories/counts': () => reply(200, { saved: 4, favorites: 0 }),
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
    expect(shown()).not.toContain('Kredi al');
    act(() => tree.unmount());

    routes['GET /account'] = () =>
      reply(200, {
        ...account,
        storyCredits: 0,
        purchasesAvailable: true,
        packagesVisible: true,
      });
    await render(<HomeScreen />);
    await press('Kredi al');
    expect(mockNavigate).toHaveBeenCalledWith('Credits');
  });

  test('plan bitmek üzereyse uyarır ve paketlere götürür', async () => {
    const planNotice = 'Planınız 2 Ocak 2027 günü bitiyor.';
    routes['GET /account'] = () => reply(200, { ...account, planNotice });
    await render(<HomeScreen />);
    expect(shown()).toContain(planNotice);
    await press('Paketleri gör');
    expect(mockNavigate).toHaveBeenCalledWith('Credits');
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

  test('telefon ve adres: eklenir, sunucu hatası alanda görünür', async () => {
    const path = '/account/billing-contact';
    routes[`GET ${path}`] = () => reply(204);
    routes[`PUT ${path}`] = () =>
      reply(400, {
        detail: 'x',
        errors: { phone: 'Geçerli bir numara girin' },
      });
    await screen(BillingContactScreen);
    expect(shown()).not.toContain('Telefon ve adresi sil');
    await press('Kaydet');
    expect(shown()).toContain('Telefon zorunludur');
    expect(sent(`PUT ${path}`)).toHaveLength(0);

    await type('Cep telefonu', ' 0555 ');
    await type('İl', 'İzmir');
    await type('Adres', 'Çiçek Mah. No:3');
    await press('Kaydet');
    expect(shown()).toContain('Geçerli bir numara girin');
    expect(navigation.goBack).not.toHaveBeenCalled();

    routes[`PUT ${path}`] = () => reply(200, {});
    await press('Kaydet');
    expect(sent(`PUT ${path}`)[1].body).toEqual({
      phone: '0555',
      city: 'İzmir',
      address: 'Çiçek Mah. No:3',
    });
    expect(navigation.goBack).toHaveBeenCalled();
  });

  test('telefon ve adres: kayıtlıysa dolu gelir ve onayla silinir', async () => {
    const path = '/account/billing-contact';
    routes = {};
    await screen(BillingContactScreen);
    expect(shown()).toContain('Bilgiler yüklenemedi');
    routes[`GET ${path}`] = () =>
      reply(200, {
        phone: '0555 123 45 67',
        city: 'İzmir',
        address: 'Çiçek Mah.',
      });
    routes[`DELETE ${path}`] = () => reply(204);
    await press('Tekrar dene');
    expect(tree.root.findAllByType(TextInput).map(i => i.props.value)).toEqual([
      '0555 123 45 67',
      'İzmir',
      'Çiçek Mah.',
    ]);
    await press('Telefon ve adresi sil');
    expect(sent(`DELETE ${path}`)).toHaveLength(0);
    await press('Sil');
    expect(sent(`DELETE ${path}`)).toHaveLength(1);
    expect(navigation.goBack).toHaveBeenCalled();
  });

  test('parola: yanlışsa alan hatası, değişince yeniden giriş istenir', async () => {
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
    await screen(ChangePasswordScreen, { hasPassword: true });
    await type('Mevcut parola', 'yanlis');
    await type('Yeni parola', 'YeniParola1');
    await press('Parolayı değiştir');
    expect(shown()).toContain('Mevcut parola yanlış');
    routes['POST /account/password'] = () => reply(204);
    await press('Parolayı değiştir');
    expect(shown()).toContain('Parolanız değişti');
    await press('Giriş yap'); // sunucu bütün oturumları kapattı
    expect(mockLogout).toHaveBeenCalled();
  });

  test('hesap silme: onay ve parola ister, silinince oturum kapanır', async () => {
    await screen(DeleteAccountScreen, { hasPassword: true });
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

  test('Google ile açılan hesapta parola sorulmaz; yeniden giriş gerekiyorsa söylenir', async () => {
    await screen(DeleteAccountScreen, { hasPassword: false });
    await type('Onaylamak için SİL yazın', 'SİL');
    routes['POST /account/delete'] = () =>
      reply(400, {
        detail: 'Geçersiz',
        errors: { password: 'Google ile yeniden giriş yapın' },
      });
    await press('Kalıcı olarak sil');
    expect(shown()).toContain('Google ile yeniden giriş yapın');

    routes['POST /account/password'] = () => reply(204);
    await screen(ChangePasswordScreen, { hasPassword: false });
    expect(shown()).not.toContain('Mevcut parola');
    await type('Yeni parola', 'YeniParola1');
    await press('Parolayı kaydet');
    expect(shown()).toContain('Parolanız kaydedildi');
  });
});

describe('krediler', () => {
  const pack = {
    code: 'ECONOMY',
    name: 'Ekonomik Paket',
    storyCredits: 30,
    price: '255 TL',
    pricePerCredit: '8,50 TL',
    savings: '45 TL',
    listPrice: null,
    badge: 'En Avantajlı',
    validityMonths: 6,
    adFree: false,
  };
  const order = (status: string) => ({
    orderNo: 'MD-1',
    status,
    statusLabel: status === 'PAID' ? 'Ödendi' : 'Bekliyor',
    packageName: pack.name,
    storyCredits: 30,
    amount: pack.price,
    createdAt: '2026-12-17T10:00:00Z',
  });
  let open: jest.SpyInstance;
  let resume: (state: string) => void;

  beforeEach(() => {
    open = jest.spyOn(Linking, 'openURL').mockResolvedValue(undefined as never);
    jest
      .spyOn(AppState, 'addEventListener')
      .mockImplementation((_, handler) => {
        resume = handler as typeof resume;
        return { remove: jest.fn() } as never;
      });
    routes['GET /payments/packages'] = () =>
      reply(200, { available: true, packages: [pack] });
    routes['GET /payments/orders'] = () => reply(200, []);
    routes['GET /account/billing-contact'] = () =>
      reply(200, { phone: '0555 123 45 67', city: 'İzmir', address: 'x' });
    routes['POST /payments/orders'] = () =>
      reply(201, { orderNo: 'MD-1', paymentPageUrl: 'https://odeme' });
  });
  afterEach(() => jest.restoreAllMocks());

  const buy = 'Ekonomik Paket: satın al';
  const back = () => act(async () => resume('active'));

  test('tarayıcıda ödenir, dönüşte sonuç sunucudan sorulur', async () => {
    await screen(CreditsScreen);
    expect(shown()).toContain('Masal başına 8,50 TL · 45 TL tasarruf');
    await press(buy);
    expect(sent('POST /payments/orders')[0].body).toEqual({
      packageCode: 'ECONOMY',
    });
    expect(open).toHaveBeenCalledWith('https://odeme');

    routes['GET /payments/orders/MD-1'] = () => reply(200, order('PENDING'));
    await back();
    expect(shown()).toContain('Ödemeniz bekleniyor');
    expect(shown()).not.toContain('Ödeme alındı');

    routes['GET /payments/orders/MD-1'] = () => reply(200, order('PAID'));
    routes['GET /payments/orders'] = () => reply(200, [order('PAID')]);
    await back();
    expect(shown()).toContain('+30 masal kredisi hesabınıza eklendi.');
    expect(shown()).toContain('Sipariş no: MD-1');
  });

  test('ödeme başarısızsa söylenir ve yeniden denenebilir', async () => {
    await screen(CreditsScreen);
    await press(buy);
    routes['GET /payments/orders/MD-1'] = () => reply(200, order('FAILED'));
    await back();
    expect(shown()).toContain('Ödeme tamamlanmadı');
    routes['POST /payments/orders'] = () => reply(503, { detail: 'Açılamadı' });
    await press(buy);
    expect(shown()).toContain('Açılamadı');
    expect(open).toHaveBeenCalledTimes(1);
  });

  test('telefon ve adres yoksa satın alınamaz', async () => {
    routes['GET /account/billing-contact'] = () => reply(204);
    await screen(CreditsScreen);
    const button = tree.root.find(
      n => n.props.accessibilityLabel === buy && n.props.accessibilityState,
    );
    expect(button.props.accessibilityState.disabled).toBe(true);
    await press('Telefon ve adres ekle');
    expect(navigation.navigate).toHaveBeenCalledWith('BillingContact');
  });

  test('satış açılana kadar paketler fiyatıyla görünür ama alınamaz', async () => {
    routes['GET /account'] = () =>
      reply(200, { ...account, storyCredits: 0, packagesVisible: true });
    await render(<HomeScreen />);
    await press('Paketleri gör');
    expect(mockNavigate).toHaveBeenCalledWith('Credits');
    act(() => tree.unmount());
    await render(<ProfileScreen />);
    expect(shown()).toContain('Kredi paketleri');
    act(() => tree.unmount());
    routes['GET /account/billing-contact'] = () => reply(204);
    routes['GET /payments/packages'] = () =>
      reply(200, { available: false, packages: [pack] });
    await screen(CreditsScreen);
    expect(shown()).toContain('Satış yakında');
    expect(shown()).toContain(pack.price);
    expect(shown()).toContain('6 ay geçerli · Keşfet reklamlı');
    expect(shown()).not.toContain(buy);
    expect(shown()).not.toContain('Telefon ve adres ekle');
    const soon = tree.root.find(
      n =>
        n.props.accessibilityLabel === 'Yakında' && n.props.accessibilityState,
    );
    expect(soon.props.accessibilityState.disabled).toBe(true);
  });

  test('satın alma kapalıysa uygulamada paket ve giriş görünmez', async () => {
    await render(<ProfileScreen />);
    expect(shown()).not.toContain('Kredi paketleri');
    act(() => tree.unmount());
    routes['GET /payments/packages'] = () =>
      reply(200, { available: false, packages: [] });
    await screen(CreditsScreen);
    expect(shown()).toContain('Satın alma bu uygulamada kapalı.');
  });
});
