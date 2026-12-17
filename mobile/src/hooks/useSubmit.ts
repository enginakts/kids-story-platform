import { useCallback, useState } from 'react';
import { ApiError, errorMessage } from '../api/client';

export type FieldErrors = Record<string, string | undefined>;

/**
 * Form gönderimi: yükleniyor durumu, alan hataları ve genel hata tek yerde.
 * `check` istemci denetimidir; hata dönerse istek atılmaz.
 */
export function useSubmit() {
  const [loading, setLoading] = useState(false);
  const [errors, setErrors] = useState<FieldErrors>({});
  const [formError, setFormError] = useState<string | null>(null);

  const submit = useCallback(
    async (check: FieldErrors, action: () => Promise<void>) => {
      setErrors(check);
      setFormError(null);
      if (Object.values(check).some(Boolean)) return;
      setLoading(true);
      try {
        await action();
      } catch (e) {
        const fields = e instanceof ApiError ? e.fieldErrors : {};
        setErrors(fields);
        if (!Object.keys(fields).length) setFormError(errorMessage(e));
      } finally {
        setLoading(false);
      }
    },
    [],
  );

  return { loading, errors, formError, submit };
}
