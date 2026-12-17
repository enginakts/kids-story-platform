import { Share } from 'react-native';

/** Android paylaşım penceresi çok büyük metinde uygulamayı kapatır; sınırın güvenle altında kalınır. */
const MAX_LENGTH = 200_000;

/**
 * Metni telefonun paylaşım penceresine verir (Drive, e-posta, notlar…). Çok büyükse false döner.
 * Web önizlemesinin karşılığı exportText.web.ts dosya indirir.
 */
export async function exportText(
  fileName: string,
  text: string,
): Promise<boolean> {
  if (text.length > MAX_LENGTH) return false;
  await Share.share(
    { title: fileName, message: text },
    { dialogTitle: fileName, subject: fileName },
  );
  return true;
}
