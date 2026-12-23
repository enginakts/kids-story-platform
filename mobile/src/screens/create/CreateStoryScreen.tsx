import {
  useCallback,
  useEffect,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import {
  ActivityIndicator,
  BackHandler,
  Platform,
  Pressable,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import {
  ArrowLeft,
  CloudOff,
  Sparkles,
  UsersRound,
  X,
} from 'lucide-react-native';
import { getAccount, type Account } from '../../api/account';
import { listChildren, type Child } from '../../api/children';
import { ApiError, errorMessage } from '../../api/client';
import {
  createStory,
  getStoryOptions,
  listCharacters,
  listLocations,
  MAX_SIDE_CHARACTERS,
  type Character,
  type Choice,
  type Location,
  type StoryOptions,
  CUSTOM_STORY_MAX,
} from '../../api/stories';
import Button from '../../components/Button';
import Checkbox from '../../components/Checkbox';
import ChildAvatar from '../../components/ChildAvatar';
import ChoiceCard, { ChoiceList } from '../../components/ChoiceCard';
import ConfirmDialog from '../../components/ConfirmDialog';
import EmptyState from '../../components/EmptyState';
import FormError from '../../components/FormError';
import Screen from '../../components/Screen';
import ScreenHeader from '../../components/ScreenHeader';
import { useReducedMotion } from '../../hooks/useReducedMotion';
import type { RootStackParamList } from '../../navigation/types';
import { colors, radius, spacing, touch, type } from '../../theme';
import AccountGate, { isBlocked } from './AccountGate';
import StepIn from './StepIn';
import TextField from '../../components/TextField';

type Props = NativeStackScreenProps<RootStackParamList, 'CreateStory'>;

type Data = {
  children: Child[];
  characters: Character[];
  locations: Location[];
  options: StoryOptions;
};

type Draft = {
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
const INITIAL: Draft = {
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
const STEPS = [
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
const SUMMARY = STEPS.length;
const TOTAL = STEPS.length + 1;

const labelOf = (choices: Choice[], code: string) =>
  choices.find(c => c.code === code)?.label ?? '';

export default function CreateStoryScreen({ navigation, route }: Props) {
  const presetChild = route.params?.childId;
  const recipe = route.params?.recipe;
  const [data, setData] = useState<Data | null>(null);
  const [account, setAccount] = useState<Account | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [draft, setDraft] = useState<Draft>(INITIAL);
  const [step, setStep] = useState(0);
  const [moved, setMoved] = useState(false); // ilk adım ekranla birlikte gelir, ayrıca canlanmaz
  const reducedMotion = useReducedMotion();
  const [editing, setEditing] = useState(false); // özetten "Değiştir" ile gelindi
  const [error, setError] = useState<string | null>(null);
  const [leaving, setLeaving] = useState(false);
  const [sending, setSending] = useState(false);
  const sent = useRef(false); // çift dokunuş iki kredi harcamasın

  const load = useCallback(async () => {
    setLoading(true);
    setLoadError(null);
    try {
      const [children, characters, locations, options, acc] = await Promise.all(
        [
          listChildren(),
          listCharacters(),
          listLocations(),
          getStoryOptions(),
          getAccount(),
        ],
      );
      setData({ children, characters, locations, options });
      setAccount(acc);
      // Ana sayfadaki çocuk kısayolundan gelindiyse o çocuk, tek çocuk varsa o seçili başlar
      const chosen =
        children.find(c => c.id === presetChild) ??
        (children.length === 1 ? children[0] : undefined);
      if (recipe) {
        // "Aynı kahramanlarla yeni masal": artık yayında olmayan seçimler boş kalır, sihirbaz o adımdan açılır
        const has = <T extends { id: number }>(list: T[], id: number | null) =>
          id !== null && list.some(x => x.id === id);
        const valid = (choices: Choice[], code: string | null) =>
          code !== null && choices.some(c => c.code === code);
        const next: Draft = {
          childId: has(children, recipe.childId)
            ? recipe.childId
            : chosen?.id ?? null,
          includeChild: recipe.includeChild,
          primaryCharacterId: has(characters, recipe.primaryCharacterId)
            ? recipe.primaryCharacterId
            : null,
          sideCharacterIds: recipe.sideCharacterIds.filter(id =>
            has(characters, id),
          ),
          locationId: has(locations, recipe.locationId)
            ? recipe.locationId
            : null,
          theme: valid(options.themes, recipe.theme)
            ? recipe.theme
            : INITIAL.theme,
          narrationStyle: valid(options.narrationStyles, recipe.narrationStyle)
            ? recipe.narrationStyle
            : INITIAL.narrationStyle,
          length: valid(options.lengths, recipe.length)
            ? (recipe.length as string)
            : INITIAL.length,
          customStory: '',
        };
        setDraft(next);
        const gap =
          next.childId === null
            ? 0
            : next.primaryCharacterId === null
            ? 1
            : next.locationId === null
            ? 3
            : SUMMARY;
        setStep(gap);
      } else if (chosen) setDraft(d => ({ ...d, childId: chosen.id }));
    } catch (e) {
      setLoadError(errorMessage(e));
    } finally {
      setLoading(false);
    }
  }, [presetChild, recipe]);

  useEffect(() => {
    load();
  }, [load]);

  const patch = (changes: Partial<Draft>) => {
    setDraft(d => ({ ...d, ...changes }));
    setError(null);
  };

  const goTo = (target: number, fromSummary = false) => {
    setStep(target);
    setMoved(true);
    setEditing(fromSummary);
    setError(null);
  };

  const close = () => (step === 0 ? navigation.goBack() : setLeaving(true));

  const back = useCallback(() => {
    if (sent.current) return;
    if (step === 0) {
      navigation.goBack();
      return;
    }
    setStep(editing ? SUMMARY : step - 1);
    setMoved(true);
    setEditing(false);
    setError(null);
  }, [editing, navigation, step]);

  // Android geri tuşu sihirbazı kapatmak yerine bir önceki adıma döner.
  useEffect(() => {
    if (Platform.OS !== 'android') return;
    const sub = BackHandler.addEventListener('hardwareBackPress', () => {
      if (!navigation.isFocused()) return false; // üstte krediler ekranı var
      back();
      return true;
    });
    return () => sub.remove();
  }, [back, navigation]);

  // Krediler ekranından dönülünce bakiye yenilenir; alınamazsa eskisi kalır.
  useEffect(
    () =>
      navigation.addListener('focus', () => {
        getAccount().then(setAccount, () => {});
      }),
    [navigation],
  );

  const missing = () => {
    if (step === 0 && draft.childId === null) return 'Lütfen bir çocuk seçin';
    if (step === 1 && draft.primaryCharacterId === null)
      return 'Lütfen bir ana karakter seçin';
    if (step === 3 && draft.locationId === null)
      return 'Lütfen bir mekân seçin';
    return null;
  };

  const next = () => {
    const problem = missing();
    if (problem) setError(problem);
    else goTo(editing ? SUMMARY : step + 1);
  };

  const submit = async () => {
    const { childId, primaryCharacterId, locationId } = draft;
    if (
      sent.current ||
      childId === null ||
      primaryCharacterId === null ||
      locationId === null
    )
      return;
    sent.current = true;
    setSending(true);
    setError(null);
    try {
      const story = await createStory({
        ...draft,
        childId,
        primaryCharacterId,
        locationId,
        customStory: draft.customStory.trim() || undefined,
      });
      navigation.replace('StoryProgress', { storyId: story.id });
    } catch (e) {
      sent.current = false;
      setSending(false);
      const fields = e instanceof ApiError ? e.fieldErrors : {};
      const bad = STEPS.findIndex(s => fields[s.field]);
      if (bad >= 0) {
        goTo(bad, true);
        setError(fields[STEPS[bad].field]);
        return;
      }
      setError(errorMessage(e));
      // Kredi ya da doğrulama durumu değişmiş olabilir
      getAccount()
        .then(setAccount)
        .catch(() => {});
    }
  };

  if (!data || !account) {
    return (
      <Screen>
        <TopBar onClose={() => navigation.goBack()} />
        {loadError ? (
          <EmptyState
            icon={<CloudOff size={28} color={colors.ink} />}
            title="Seçenekler yüklenemedi"
            text={loadError}
            action={
              <Button title="Tekrar dene" loading={loading} onPress={load} />
            }
          />
        ) : (
          <ActivityIndicator
            size="large"
            color={colors.accent}
            accessibilityLabel="Yükleniyor"
            style={styles.loading}
          />
        )}
      </Screen>
    );
  }

  if (data.children.length === 0) {
    return (
      <Screen>
        <TopBar onClose={() => navigation.goBack()} />
        <ScreenHeader title="Hikaye oluştur" />
        <EmptyState
          icon={<UsersRound size={28} color={colors.ink} />}
          title="Önce bir çocuk profili ekleyin"
          text="Masallar çocuğunuzun yaşına ve ilgi alanlarına göre hazırlanır."
          action={
            <Button
              title="Çocuk ekle"
              onPress={() => navigation.replace('ChildForm')}
            />
          }
        />
      </Screen>
    );
  }

  const recheck = async () => setAccount(await getAccount());
  const gate = (
    <AccountGate
      account={account}
      onRecheck={recheck}
      onBuy={() => navigation.navigate('Credits')}
    />
  );
  const child = data.children.find(c => c.id === draft.childId);
  const primary = data.characters.find(c => c.id === draft.primaryCharacterId);
  const sides = data.characters.filter(c =>
    draft.sideCharacterIds.includes(c.id),
  );
  const place = data.locations.find(l => l.id === draft.locationId);

  const characterCard = (
    c: Character,
    selected: boolean,
    onPress: () => void,
    multiple = false,
    disabled = false,
  ) => (
    <ChoiceCard
      key={c.id}
      title={c.name}
      subtitle={c.species}
      picture={{
        path: c.images[0] ?? c.artUrl,
        cover: c.images.length > 0,
      }}
      selected={selected}
      multiple={multiple}
      disabled={disabled}
      onPress={onPress}
    />
  );

  const choices = (
    label: string,
    list: Choice[],
    key: 'theme' | 'narrationStyle' | 'length',
  ) => (
    <ChoiceList label={label}>
      {list.map(o => (
        <ChoiceCard
          key={o.code}
          title={o.label}
          selected={draft[key] === o.code}
          onPress={() => patch({ [key]: o.code })}
        />
      ))}
    </ChoiceList>
  );

  const content: ReactNode[] = [
    <View key="child" style={styles.section}>
      {gate}
      <ChoiceList label="Çocuk">
        {data.children.map(c => (
          <ChoiceCard
            key={c.id}
            title={c.name}
            subtitle={`${c.age} yaş`}
            leading={<ChildAvatar id={c.id} name={c.name} />}
            selected={draft.childId === c.id}
            onPress={() => patch({ childId: c.id })}
          />
        ))}
      </ChoiceList>
      <Checkbox
        checked={draft.includeChild}
        onChange={includeChild => patch({ includeChild })}
      >
        Çocuğum da masalda yer alsın. Adı masalı yazan yapay zekâya gönderilmez,
        metin hazırlandıktan sonra eklenir.
      </Checkbox>
    </View>,
    <ChoiceList key="primary" label="Ana karakter" tiles>
      {data.characters.map(c =>
        characterCard(c, c.id === draft.primaryCharacterId, () =>
          patch({
            primaryCharacterId: c.id,
            sideCharacterIds: draft.sideCharacterIds.filter(id => id !== c.id),
          }),
        ),
      )}
    </ChoiceList>,
    <ChoiceList key="sides" label="Yan karakterler" tiles>
      {data.characters
        .filter(c => c.id !== draft.primaryCharacterId)
        .map(c => {
          const selected = draft.sideCharacterIds.includes(c.id);
          return characterCard(
            c,
            selected,
            () =>
              patch({
                sideCharacterIds: selected
                  ? draft.sideCharacterIds.filter(id => id !== c.id)
                  : [...draft.sideCharacterIds, c.id],
              }),
            true,
            !selected && draft.sideCharacterIds.length >= MAX_SIDE_CHARACTERS,
          );
        })}
    </ChoiceList>,
    <ChoiceList key="location" label="Mekân" tiles>
      {data.locations.map(l => (
        <ChoiceCard
          key={l.id}
          title={l.name}
          subtitle={l.environmentType}
          picture={{ path: l.images[0] ?? l.artUrl ?? null, cover: true }}
          selected={draft.locationId === l.id}
          onPress={() => patch({ locationId: l.id })}
        />
      ))}
    </ChoiceList>,
    choices('Tema', data.options.themes, 'theme'),
    choices('Anlatım', data.options.narrationStyles, 'narrationStyle'),
    choices('Uzunluk', data.options.lengths, 'length'),
    <View key="custom" style={styles.section}>
      <TextField
        label="Masalınız ya da masal fikriniz"
        value={draft.customStory}
        onChangeText={customStory => patch({ customStory })}
        multiline
        maxLength={CUSTOM_STORY_MAX}
        textAlignVertical="top"
        style={styles.customInput}
        placeholder="Örnek: Pamuk, yuvasını kaybeden bir yavru kuşa yardım eder. Yolda Leo ile tanışırlar…"
        hint={`${draft.customStory.length} / ${CUSTOM_STORY_MAX} karakter`}
      />
      <Text style={styles.note}>
        Masal, yazdığınız olaylara göre, seçtiğiniz kahramanlarla ve klasik
        masal üslubunda anlatılır. Metniniz gönderilmeden önce sıkı biçimde
        incelenir: şiddet, korku, kırıcı ifade, tehlikeli davranış ya da kişisel
        bilgi içeren metinler kabul edilmez. Çocuğunuzun adını yazmayın; bunun
        için ilk adımdaki "Çocuğum da masalda yer alsın" seçeneğini kullanın.
      </Text>
    </View>,
  ];

  const summary = [
    child
      ? `${child.name}${draft.includeChild ? ' (masalda yer alacak)' : ''}`
      : '',
    primary?.name ?? '',
    sides.map(c => c.name).join(', ') || 'Yok',
    place?.name ?? '',
    labelOf(data.options.themes, draft.theme),
    labelOf(data.options.narrationStyles, draft.narrationStyle),
    labelOf(data.options.lengths, draft.length),
    draft.customStory.trim()
      ? draft.customStory.trim().length > 60
        ? `${draft.customStory.trim().slice(0, 60)}…`
        : draft.customStory.trim()
      : 'Yok',
  ];

  const onSummary = step === SUMMARY;
  const emptyLibrary =
    (step === 1 && data.characters.length === 0) ||
    (step === 3 && data.locations.length === 0)
      ? 'Şu anda seçilebilecek bir seçenek yok. Lütfen daha sonra tekrar deneyin.'
      : null;

  return (
    <Screen
      key={step} // her adım en üstten başlar
      footer={
        <View style={styles.footer}>
          <FormError message={error ?? emptyLibrary} />
          {onSummary ? (
            <Button
              title="Masalı oluştur (1 kredi)"
              icon={<Sparkles size={20} color={colors.onAccent} />}
              loading={sending}
              disabled={isBlocked(account)}
              onPress={submit}
            />
          ) : (
            <Button title={editing ? 'Özete dön' : 'Devam'} onPress={next} />
          )}
        </View>
      }
    >
      <TopBar
        step={step}
        onBack={step > 0 ? back : undefined}
        onClose={close}
        disabled={sending}
      />
      <StepIn animate={moved && !reducedMotion}>
        <ScreenHeader
          title={onSummary ? 'Her şey hazır mı?' : STEPS[step].title}
          subtitle={
            onSummary ? 'Seçimlerinizi gözden geçirin.' : STEPS[step].subtitle
          }
        />
        {onSummary ? (
          <View style={styles.section}>
            <View style={styles.summary}>
              {STEPS.map((s, i) => (
                <Pressable
                  key={s.field}
                  accessibilityRole="button"
                  accessibilityLabel={`${s.name}: ${summary[i]}`}
                  accessibilityHint="Bu seçimi değiştirir"
                  disabled={sending}
                  onPress={() => goTo(i, true)}
                  style={({ pressed }) => [
                    styles.summaryRow,
                    i > 0 && styles.summaryLine,
                    pressed && styles.pressed,
                  ]}
                >
                  <View style={styles.summaryText}>
                    <Text style={styles.summaryName}>{s.name}</Text>
                    <Text style={styles.summaryValue}>{summary[i]}</Text>
                  </View>
                  <Text style={styles.change}>Değiştir</Text>
                </Pressable>
              ))}
            </View>
            {gate}
            <Text style={styles.note}>
              Masal oluşturulamazsa krediniz otomatik iade edilir.
            </Text>
          </View>
        ) : (
          content[step]
        )}
      </StepIn>
      <ConfirmDialog
        visible={leaving}
        title="Sihirbazdan çıkılsın mı?"
        text="Yaptığınız seçimler silinir. Krediniz harcanmaz."
        confirmLabel="Çık"
        onConfirm={() => {
          setLeaving(false);
          navigation.goBack();
        }}
        onCancel={() => setLeaving(false)}
      />
    </Screen>
  );
}

type TopBarProps = {
  step?: number;
  onBack?: () => void;
  onClose: () => void;
  disabled?: boolean;
};

function TopBar({ step, onBack, onClose, disabled = false }: TopBarProps) {
  return (
    <View style={styles.top}>
      <View style={styles.topRow}>
        {onBack ? (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Önceki adım"
            disabled={disabled}
            onPress={onBack}
            style={({ pressed }) => [
              styles.topButton,
              styles.topLeft,
              pressed && styles.faded,
            ]}
          >
            <ArrowLeft size={24} color={colors.ink} />
          </Pressable>
        ) : (
          <View style={styles.topButton} />
        )}
        {step === undefined ? null : (
          <Text style={styles.stepText}>
            Adım {step + 1} / {TOTAL}
          </Text>
        )}
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Kapat"
          disabled={disabled}
          onPress={onClose}
          style={({ pressed }) => [
            styles.topButton,
            styles.topRight,
            pressed && styles.faded,
          ]}
        >
          <X size={24} color={colors.ink} />
        </Pressable>
      </View>
      {step === undefined ? null : (
        <View
          style={styles.track}
          importantForAccessibility="no-hide-descendants"
          accessibilityElementsHidden
        >
          <View
            style={[styles.fill, { width: `${((step + 1) / TOTAL) * 100}%` }]}
          />
        </View>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  loading: { marginTop: spacing.xxl },
  section: { gap: spacing.md },
  customInput: { minHeight: 180, paddingTop: spacing.sm },
  top: { gap: spacing.xs, marginBottom: spacing.lg },
  topRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  topButton: {
    width: touch.min,
    height: touch.min,
    alignItems: 'center',
    justifyContent: 'center',
  },
  topLeft: { marginLeft: -spacing.sm },
  topRight: { marginRight: -spacing.sm },
  faded: { opacity: 0.6 },
  stepText: { ...type.label, color: colors.inkMuted },
  track: {
    height: 6,
    borderRadius: 3,
    backgroundColor: colors.surfaceMuted,
    overflow: 'hidden',
  },
  fill: { height: '100%', borderRadius: 3, backgroundColor: colors.accent },
  footer: { gap: spacing.sm },
  summary: {
    borderRadius: radius.lg,
    borderWidth: 1,
    borderColor: colors.hairline,
    backgroundColor: colors.surface,
    overflow: 'hidden',
  },
  summaryRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    minHeight: 60,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
  },
  summaryLine: { borderTopWidth: 1, borderTopColor: colors.hairline },
  pressed: { backgroundColor: colors.surfaceMuted },
  summaryText: { flex: 1 },
  summaryName: { ...type.caption, color: colors.inkMuted },
  summaryValue: { ...type.bodyStrong, color: colors.ink },
  change: { ...type.label, color: colors.ink, textDecorationLine: 'underline' },
  note: {
    ...type.caption,
    fontSize: 14,
    lineHeight: 20,
    color: colors.inkMuted,
  },
});
