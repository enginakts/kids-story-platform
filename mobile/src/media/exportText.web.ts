type Anchor = { href: string; download: string; click: () => void };
declare const document: { createElement: (tag: 'a') => Anchor };

/** Web önizlemesi: metni dosya olarak indirir. */
export async function exportText(
  fileName: string,
  text: string,
): Promise<boolean> {
  const url = URL.createObjectURL(new Blob([text]));
  const link = document.createElement('a');
  link.href = url;
  link.download = fileName;
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
  return true;
}
