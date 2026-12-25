import { useLanguage } from "@/shared/i18n/LanguageProvider";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
  SheetDescription,
} from "@/components/ui/sheet";
import type { Product } from "@/shared/types";
import { getField, itemCodeColumn } from "@/shared/csv";

type Props = {
  edit: Product;
  setEdit: (product: Product | null) => void;
  busy: boolean;
  configured: boolean;
  blocked?: string;
  submit: (product: Product) => void;
};
export function ProductEditDialog({ edit, setEdit, busy, configured, blocked, submit }: Props) {
  const { t } = useLanguage();
  const headers = Object.keys(edit.data),
    creating = !edit.code,
    code = getField(edit.data, itemCodeColumn);
  function publish() {
    submit(edit);
  }
  return (
    <Sheet
      open
      onOpenChange={(open) => {
        if (!open) setEdit(null);
      }}
    >
      <SheetContent className="sheet-panel">
        <SheetHeader>
          <SheetTitle>{creating ? t("Create product") : t("Edit product")}</SheetTitle>
          <SheetDescription>
            {creating ? t("New item") : t("Item {code}", { code: edit.code })} · {edit.store}
          </SheetDescription>
        </SheetHeader>
        <form
          className="sheet-content-body"
          onSubmit={(e) => {
            e.preventDefault();
            publish();
          }}
        >
          <div className="edit-grid">
            {headers.map((header) => (
              <label
                key={header}
                className={header === "Allergens" || header === "Gluten Free" ? "full" : ""}
              >
                {t(header)}
                <Input
                  required={header === itemCodeColumn}
                  disabled={!creating && header === itemCodeColumn}
                  value={getField(edit.data, header)}
                  onChange={(e) =>
                    setEdit({ ...edit, data: { ...edit.data, [header]: e.target.value } })
                  }
                />
              </label>
            ))}
          </div>
          {!configured && (
            <p className="error">
              {t(
                "The company must be active and the store must have an API URL before publishing.",
              )}
            </p>
          )}
          {blocked && <p className="error">{t(blocked)}</p>}
          <div className="modal-actions">
            <Button
              type="button"
              variant="outline"
              className="secondary"
              onClick={() => setEdit(null)}
            >
              {t("Cancel")}
            </Button>
            <Button className="primary" disabled={busy || !configured || !code.trim() || !!blocked}>
              {busy ? t("Publishing...") : t("Publish to Vusion")}
            </Button>
          </div>
        </form>
      </SheetContent>
    </Sheet>
  );
}
