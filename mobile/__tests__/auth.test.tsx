import type { ComponentType } from 'react';
import { Linking, Platform, Text, TextInput } from 'react-native';
import ReactTestRenderer, {
  act,
  type ReactTestRenderer as Renderer,
} from 'react-test-renderer';
import { endSession } from '../src/api/client';
import { AuthProvider, useAuth } from '../src/auth/AuthContext';
import ForgotPasswordScreen from '../src/screens/auth/ForgotPasswordScreen';
import LoginScreen from '../src/screens/auth/LoginScreen';
import RegisterScreen from '../src/screens/auth/RegisterScreen';

const reply = (status: number, body?: unknown) => ({
  ok: status < 400,
  status,
  text: async () => (body === undefined ? '' : JSON.stringify(body)),
});
const tokens = {
  accessToken: 'a',
  refreshToken: 'r',
  tokenType: 'Bearer',
  expiresIn: 900,
};
const navigation = {
  navigate: jest.fn(),
  goBack: jest.fn(),
  canGoBack: () => true,
};
let calls: { path: string; body: unknown }[];
let answer: () => unknown;
let tree: Renderer;

beforeEach(() => {
  jest.clearAllMocks();
  calls = [];
  answer = () => reply(200, tokens);
  globalThis.fetch = jest.fn(async (url: string, init: { body?: string }) => {
    calls.push({
      path: url.split('/api/v1')[1],
      body: init.body ? JSON.parse(init.body) : undefined,
    });
    return answer();
  }) as unknown as typeof fetch;
});
afterEach(async () => {
  await act(async () => tree.unmount());
  await endSession();
});

function Status() {
  return <Text>{`durum: ${useAuth().status}`}</Text>;
}

async function render(Screen: ComponentType<any>) {
  await act(async () => {
    tree = ReactTestRenderer.create(
      <AuthProvider>
        <Screen navigation={navigation} route={{ params: undefined }} />
        <Status />
      </AuthProvider>,
    );
  });
}
const shown = () =>
  tree.root
    .findAllByType(Text)
    .map(n => [n.props.children].flat().join(''))
    .join('\n');
const type = (label: string, value: string) =>
  act(async () => {
    tree.root
      .findAllByType(TextInput)
      .find(n => n.props.accessibilityLabel?.startsWith(label))!
      .props.onChangeText(value);
  });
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

describe('giriş', () => {
  test('boş form gönderilmez; doğru bilgilerle oturum açılır', async () => {
    await render(LoginScreen);
    await press('Giriş yap');
    expect(shown()).toContain('E-posta zorunludur');
    expect(shown()).toContain('Parola zorunludur');
    expect(calls).toHaveLength(0);

    await type('E-posta', 'ada@example.com');
    await type('Parola', 'Parola123!');
    await press('Giriş yap');
    expect(calls[0]).toEqual({
      path: '/auth/login',
      body: { email: 'ada@example.com', password: 'Parola123!' },
    });
    expect(shown()).toContain('durum: signedIn');
  });

  test('sunucunun hatası gösterilir ve oturum açılmaz', async () => {
    answer = () => reply(401, { detail: 'E-posta veya parola hatalı' });
    await render(LoginScreen);
    await type('E-posta', 'ada@example.com');
    await type('Parola', 'yanlis-parola');
    await press('Giriş yap');
    expect(shown()).toContain('E-posta veya parola hatalı');
    expect(shown()).toContain('durum: signedOut');
    await press('Parolamı unuttum');
    expect(navigation.navigate).toHaveBeenCalledWith('ForgotPassword');
  });
});

describe('kayıt', () => {
  const fill = async (password: string) => {
    await type('Ad', 'Ayşe');
    await type('Soyad', 'Yılmaz');
    await type('E-posta', 'ayse@example.com');
    await type('Parola', password);
  };
  const consent = () =>
    act(async () =>
      tree.root
        .find(
          n =>
            n.props.accessibilityRole === 'checkbox' &&
            typeof n.props.onPress === 'function',
        )
        .props.onPress(),
    );

  test('kısa parola ve onaysız form gönderilmez', async () => {
    await render(RegisterScreen);
    await fill('kisa');
    await press('Hesap oluştur');
    expect(shown()).toContain('Parola 8-72 karakter olmalıdır');
    expect(shown()).toContain('ebeveyn onayı gereklidir');
    expect(calls).toHaveLength(0);
  });

  test('geçerli formla hesap ve oturum açılır; sunucunun alan hatası gösterilir', async () => {
    answer = () =>
      reply(400, {
        detail: 'Geçersiz',
        errors: { email: 'Bu adres uygun değil' },
      });
    await render(RegisterScreen);
    await fill('Parola123!');
    await consent();
    await press('Hesap oluştur');
    expect(shown()).toContain('Bu adres uygun değil');
    expect(shown()).toContain('durum: signedOut');

    answer = () => reply(201, tokens);
    await press('Hesap oluştur');
    expect(calls[1]).toEqual({
      path: '/auth/register',
      body: {
        firstName: 'Ayşe',
        lastName: 'Yılmaz',
        email: 'ayse@example.com',
        password: 'Parola123!',
        consent: true,
      },
    });
    expect(shown()).toContain('durum: signedIn');
  });
});

describe('Google ile giriş', () => {
  let back: (event: { url: string }) => Promise<void>;
  let open: jest.SpyInstance;
  beforeEach(() => {
    Platform.OS = 'android';
    open = jest.spyOn(Linking, 'openURL').mockResolvedValue(undefined as never);
    jest.spyOn(Linking, 'addEventListener').mockImplementation(((
      _: string,
      listener: typeof back,
    ) => {
      back = listener;
      return { remove: jest.fn() };
    }) as never);
  });
  afterEach(() => {
    Platform.OS = 'ios';
    jest.restoreAllMocks();
  });

  test('sunucuda henüz açık değilse basınca bunu söyler', async () => {
    await render(LoginScreen);
    answer = () => reply(409, { detail: 'Google ile giriş henüz açılmadı.' });
    await press('Google ile giriş yap');
    expect(open).not.toHaveBeenCalled();
    expect(shown()).toContain('Google ile giriş henüz açılmadı.');
  });

  test('tarayıcıda açılır, dönen kod ve gizli değerle oturum açılır', async () => {
    await render(LoginScreen);
    answer = () => reply(200, { url: 'http://site/auth/google', secret: 's1' });
    await press('Google ile giriş yap');
    expect(open).toHaveBeenCalledWith('http://site/auth/google');

    // Vazgeçilip dönülürse ya da ödeme bağlantısı gelirse bir şey olmaz
    await act(async () => back({ url: 'masaldunyasi://giris' }));
    await act(async () => back({ url: 'masaldunyasi://odeme' }));
    expect(calls).toHaveLength(1);

    answer = () => reply(200, tokens);
    await act(async () => back({ url: 'masaldunyasi://giris?code=k-1_a' }));
    expect(calls[1]).toEqual({
      path: '/auth/google/finish',
      body: { code: 'k-1_a', secret: 's1' },
    });
    expect(shown()).toContain('durum: signedIn');
  });

  test('istenmeden gelen kod kullanılmaz; sunucunun hatası gösterilir', async () => {
    await render(RegisterScreen);
    await act(async () => back({ url: 'masaldunyasi://giris?code=yabanci' }));
    expect(calls).toHaveLength(0);
    answer = () => reply(200, { url: 'http://site/auth/google', secret: 's1' });
    await press('Google ile devam et');
    answer = () => reply(400, { detail: 'Bağlantı geçersiz' });
    await act(async () => back({ url: 'masaldunyasi://giris?code=eski' }));
    expect(shown()).toContain('Bağlantı geçersiz');
    expect(shown()).toContain('durum: signedOut');
  });
});

test('parolamı unuttum: adres boşsa gönderilmez, gönderilince bilgi verir', async () => {
  answer = () => reply(202);
  await render(ForgotPasswordScreen);
  const send = tree.root
    .findAll(n => typeof n.props.onPress === 'function')
    .map(n => n.props.accessibilityLabel)
    .find((l: unknown) => typeof l === 'string' && /gönder/i.test(l)) as string;
  await press(send);
  expect(shown()).toContain('E-posta zorunludur');
  expect(calls).toHaveLength(0);
  await type('E-posta', ' ada@example.com ');
  await press(send);
  expect(calls[0]).toEqual({
    path: '/auth/password/forgot',
    body: { email: 'ada@example.com' },
  });
  expect(shown()).toContain('sıfırlama bağlantısı içeren');
});
