import { useLanguage } from "@/shared/i18n/LanguageProvider";
import { useState, type FormEvent, type RefObject } from "react";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { api } from "@/shared/api";

type Props = {
  onClose: () => void;
  onChanged: () => void;
  triggerRef: RefObject<HTMLButtonElement | null>;
};

export function PasswordChangeDialog({ onClose, onChanged, triggerRef }: Props) {
  const { t } = useLanguage();
  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [confirmation, setConfirmation] = useState("");
  const [error, setError] = useState("");
  const [saving, setSaving] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (saving) return;
    if (newPassword !== confirmation) {
      setError("New passwords do not match.");
      return;
    }

    setSaving(true);
    setError("");
    try {
      await api("/api/auth/password", {
        method: "POST",
        body: JSON.stringify({ currentPassword, newPassword }),
      });
      onChanged();
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : "Unable to change your password.");
    } finally {
      setSaving(false);
    }
  }

  return (
    <Dialog
      open
      onOpenChange={(open) => {
        if (!open && !saving) onClose();
      }}
    >
      <DialogContent
        onCloseAutoFocus={(event) => {
          event.preventDefault();
          triggerRef.current?.focus();
        }}
      >
        <DialogHeader>
          <DialogTitle>{t("Change password")}</DialogTitle>
          <DialogDescription>
            {t(
              "After saving, sign in again with your new password. All current sessions will end.",
            )}
          </DialogDescription>
        </DialogHeader>
        <form className="grid gap-4" onSubmit={submit}>
          <label className="grid gap-1">
            {t("Current password")}
            <Input
              type="password"
              autoComplete="current-password"
              required
              maxLength={1024}
              value={currentPassword}
              onChange={(event) => setCurrentPassword(event.target.value)}
            />
          </label>
          <label className="grid gap-1">
            {t("New password (at least 12 characters)")}
            <Input
              type="password"
              autoComplete="new-password"
              required
              minLength={12}
              maxLength={128}
              value={newPassword}
              onChange={(event) => setNewPassword(event.target.value)}
            />
          </label>
          <label className="grid gap-1">
            {t("Confirm new password")}
            <Input
              type="password"
              autoComplete="new-password"
              required
              minLength={12}
              maxLength={128}
              value={confirmation}
              onChange={(event) => setConfirmation(event.target.value)}
            />
          </label>
          {error && (
            <p className="error" role="alert">
              {t(error)}
            </p>
          )}
          <div className="modal-actions">
            <Button type="button" variant="outline" disabled={saving} onClick={onClose}>
              {t("Cancel")}
            </Button>
            <Button type="submit" className="primary" disabled={saving}>
              {saving ? t("Saving…") : t("Change password")}
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}
