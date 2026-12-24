import { useState } from 'react';
import { ApiError, errorMessage } from '../../api/client';
import {
  deleteStory,
  discardStory,
  renameStory,
  REPORT_NOTE_MAX,
  REPORT_REASONS,
  reportStory,
  saveStory,
  shareStory,
  STORY_TITLE_MAX,
  unshareStory,
  type ReportReason,
  type StoryDetail,
  type StorySummary,
} from '../../api/stories';
import ChoiceChips from '../../components/ChoiceChips';
import ConfirmDialog from '../../components/ConfirmDialog';
import TextField from '../../components/TextField';

/* Okuyucunun pencereleri: kaydetme, silme, paylaşma ve bildirme. */

type SaveProps = {
  detail: StoryDetail;
  onClose: () => void;
  onSaved: () => void;
};

export function SaveDialog({ detail: { story }, onClose, onSaved }: SaveProps) {
  const [title, setTitle] = useState(story.title);
  const [busy, setBusy] = useState(false);
  const [titleError, setTitleError] = useState<string>();
  const [error, setError] = useState<string | null>(null);

  const save = async () => {
    if (!title.trim()) {
      setTitleError('Masalın adını yazın');
      return;
    }
    setBusy(true);
    setError(null);
    setTitleError(undefined);
    try {
      if (story.saved) await renameStory(story.id, title.trim());
      else await saveStory(story.id, title.trim());
      onSaved();
    } catch (e) {
      const field = e instanceof ApiError ? e.fieldErrors.title : undefined;
      if (field) setTitleError(field);
      else setError(errorMessage(e));
      setBusy(false);
    }
  };

  return (
    <ConfirmDialog
      visible
      variant="primary"
      title={story.saved ? 'Başlığı değiştir' : 'Masalı kaydet'}
      text={
        story.saved
          ? 'Masalın yeni adını yazın.'
          : 'İsterseniz masalın adını değiştirin.'
      }
      confirmLabel="Kaydet"
      loading={busy}
      error={error}
      onConfirm={save}
      onCancel={onClose}
    >
      <TextField
        label="Masalın adı"
        value={title}
        onChangeText={setTitle}
        maxLength={STORY_TITLE_MAX}
        error={titleError}
        returnKeyType="done"
      />
    </ConfirmDialog>
  );
}

type DiscardProps = {
  story: StorySummary;
  onClose: () => void;
  onDiscarded: () => void;
};

export function DiscardDialog({ story, onClose, onDiscarded }: DiscardProps) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const discard = async () => {
    setBusy(true);
    setError(null);
    try {
      if (story.saved) await deleteStory(story.id);
      else await discardStory(story.id);
      onDiscarded();
    } catch (e) {
      setError(errorMessage(e));
      setBusy(false);
    }
  };

  return (
    <ConfirmDialog
      visible
      title="Masal silinsin mi?"
      text={
        'Masal, resimleri ve sesiyle birlikte kalıcı olarak silinir; geri alınamaz. ' +
        (story.shareStatus === 'PUBLISHED' ? "Keşfet'ten de kalkar. " : '') +
        'Harcanan kredi iade edilmez.'
      }
      confirmLabel="Masalı sil"
      loading={busy}
      error={error}
      onConfirm={discard}
      onCancel={onClose}
    />
  );
}

type ShareProps = {
  story: StorySummary;
  /** Çocuğun adı masalda geçiyor: adın nasıl görüneceği sorulur. */
  namesChild: boolean;
  onClose: () => void;
  onDone: () => void;
};

const NAME_OPTIONS = [
  { value: 'hide', label: 'Adı gizle' },
  { value: 'show', label: 'Gerçek adla paylaş' },
] as const;

export function ShareDialog({
  story,
  namesChild,
  onClose,
  onDone,
}: ShareProps) {
  const [name, setName] = useState<'hide' | 'show'>('hide');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const share = async () => {
    setBusy(true);
    setError(null);
    try {
      // Kaydedilmemiş masal paylaşılamaz: önce mevcut adıyla kütüphaneye kaydedilir
      if (!story.saved) await saveStory(story.id, story.title);
      await shareStory(story.id, namesChild && name === 'show');
      onDone();
    } catch (e) {
      setError(errorMessage(e));
      setBusy(false);
    }
  };

  return (
    <ConfirmDialog
      visible
      variant="primary"
      title="Keşfet'te paylaşılsın mı?"
      text={
        (story.saved ? '' : 'Masal önce kütüphanenize kaydedilir. ') +
        "Masal, ekibimiz onayladıktan sonra Keşfet'te diğer ailelere görünür. Sizin adınız gösterilmez. Paylaşılırken masalın adı değiştirilemez; paylaşımı istediğiniz zaman kaldırabilirsiniz."
      }
      confirmLabel="Paylaş"
      loading={busy}
      error={error}
      onConfirm={share}
      onCancel={onClose}
    >
      {namesChild ? (
        <ChoiceChips
          label="Çocuğunuzun adı"
          hint={
            name === 'hide'
              ? 'Yazıda ve seste "Minik" olarak geçer.'
              : `${
                  story.childName ? `"${story.childName}" adını` : 'Adını'
                } bütün aileler görür ve duyar.`
          }
          options={NAME_OPTIONS}
          value={name}
          onChange={setName}
        />
      ) : null}
    </ConfirmDialog>
  );
}

export function UnshareDialog({
  story,
  namesChild,
  onClose,
  onDone,
}: ShareProps) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const published = story.shareStatus === 'PUBLISHED';

  const unshare = async () => {
    setBusy(true);
    setError(null);
    try {
      await unshareStory(story.id);
      onDone();
    } catch (e) {
      setError(errorMessage(e));
      setBusy(false);
    }
  };

  return (
    <ConfirmDialog
      visible
      title={
        published ? "Bu masal Keşfet'te yayında" : 'Paylaşım onay bekliyor'
      }
      text={
        (published
          ? "Diğer aileler bu masalı Keşfet'te okuyabiliyor. Paylaşımı kaldırırsanız masal Keşfet'ten hemen kalkar ve beğenileri silinir; sizin kütüphanenizde kalır."
          : "Ekibimiz onayladığında masal Keşfet'te diğer ailelere görünecek. İsterseniz paylaşım isteğini geri alabilirsiniz.") +
        (namesChild
          ? story.shareRealName
            ? ' Çocuğunuzun gerçek adı görünür.'
            : ' Çocuğunuzun adı gizlidir.'
          : '')
      }
      confirmLabel={published ? 'Paylaşımı kaldır' : 'Geri al'}
      loading={busy}
      error={error}
      onConfirm={unshare}
      onCancel={onClose}
    />
  );
}

/** Play politikası: yapay zekânın ürettiği içerik uygulama içinden bildirilebilmeli. */
export function ReportDialog({
  storyId,
  onClose,
}: {
  storyId: number;
  onClose: () => void;
}) {
  const [reason, setReason] = useState<ReportReason | null>(null);
  const [note, setNote] = useState('');
  const [reasonError, setReasonError] = useState<string>();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [sent, setSent] = useState(false);

  const send = async () => {
    if (!reason) {
      setReasonError('Lütfen bir neden seçin');
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await reportStory(storyId, reason, note);
      setSent(true);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };

  if (sent) {
    return (
      <ConfirmDialog
        visible
        variant="primary"
        title="Teşekkürler"
        text="Bildiriminiz ekibimize ulaştı. Masal incelenecek; uygun bulunmazsa kaldırılır."
        confirmLabel="Tamam"
        cancellable={false}
        onConfirm={onClose}
        onCancel={onClose}
      />
    );
  }

  return (
    <ConfirmDialog
      visible
      variant="primary"
      title="Bu masalı bildir"
      text="Masalda çocuğunuza uygun olmayan bir şey mi gördünüz? Ekibimiz inceler."
      confirmLabel="Bildir"
      loading={busy}
      error={error}
      onConfirm={send}
      onCancel={onClose}
    >
      <ChoiceChips
        label="Neden"
        options={REPORT_REASONS}
        value={reason}
        onChange={r => {
          setReason(r);
          setReasonError(undefined);
        }}
        error={reasonError}
      />
      <TextField
        label="Not (isteğe bağlı)"
        value={note}
        onChangeText={setNote}
        maxLength={REPORT_NOTE_MAX}
        multiline
      />
    </ConfirmDialog>
  );
}
