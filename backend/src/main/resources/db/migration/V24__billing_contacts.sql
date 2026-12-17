-- Ebeveynin ödeme ve fatura için verdiği telefon ve adres (isteğe bağlı; profilden eklenir, değiştirilir, silinir).
-- Kimlik numarası ve kart bilgisi istenmez ve saklanmaz. Hesap silinince bu satır da silinir.
CREATE TABLE billing_contacts (
    parent_id  BIGINT       PRIMARY KEY REFERENCES parents (id) ON DELETE CASCADE,
    phone      VARCHAR(13)  NOT NULL CHECK (phone ~ '^\+905[0-9]{9}$'),
    city       VARCHAR(50)  NOT NULL,
    address    VARCHAR(300) NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
