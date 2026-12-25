import { useLanguage } from "@/shared/i18n/LanguageProvider";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { api } from "@/shared/api";

export function RegisterForm({ back }: { back: () => void }) {
  const { t } = useLanguage();
  const [values, setValues] = useState({
    name: "",
    tradeNameArabic: "",
    commercialRegistrationNumber: "",
    registeredAddress: "",
    contactPhone: "",
    adminName: "",
    adminEmail: "",
    password: "",
    confirm: "",
  });
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [submitted, setSubmitted] = useState(false);
  function update(key: keyof typeof values, value: string) {
    setValues((current) => ({ ...current, [key]: value }));
  }
  async function submit(event: React.FormEvent) {
    event.preventDefault();
    if (values.password !== values.confirm) {
      setError("Passwords do not match.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      const { adminName, adminEmail, password, confirm, ...company } = values;
      await api("/api/auth/register", {
        method: "POST",
        body: JSON.stringify({
          company: { ...company, contactEmail: adminEmail },
          adminName,
          adminEmail,
          password,
        }),
      });
      setSubmitted(true);
    } catch (error) {
      setError(error instanceof Error ? error.message : "Registration failed.");
    } finally {
      setBusy(false);
    }
  }
  if (submitted)
    return (
      <div className="space-y-4">
        <h2>{t("Registration submitted")}</h2>
        <p>
          {t(
            "Your company application is awaiting approval. Sign in using your account once the Super Admin approves it.",
          )}
        </p>
        <Button className="primary wide" onClick={back}>
          {t("Back to sign in")}
        </Button>
      </div>
    );
  return (
    <>
      <h2>{t("Register your company")}</h2>
      <p>{t("Submit your company details and create your administrator account.")}</p>
      {error && (
        <div className="error" role="alert">
          {t(error)}
        </div>
      )}
      <form className="login-form" onSubmit={submit}>
        <label htmlFor="register-company">{t("Company trade name")}</label>
        <Input
          id="register-company"
          required
          maxLength={200}
          value={values.name}
          onChange={(e) => update("name", e.target.value)}
        />
        <label htmlFor="register-arabic">{t("Arabic trade name (optional)")}</label>
        <Input
          id="register-arabic"
          dir="auto"
          maxLength={200}
          value={values.tradeNameArabic}
          onChange={(e) => update("tradeNameArabic", e.target.value)}
        />
        <label htmlFor="register-cr">{t("Commercial registration number")}</label>
        <Input
          id="register-cr"
          required
          maxLength={50}
          value={values.commercialRegistrationNumber}
          onChange={(e) => update("commercialRegistrationNumber", e.target.value)}
        />
        <label htmlFor="register-address">{t("Registered address")}</label>
        <Textarea
          id="register-address"
          required
          maxLength={500}
          value={values.registeredAddress}
          onChange={(e) => update("registeredAddress", e.target.value)}
        />
        <label htmlFor="register-phone">{t("Company contact number")}</label>
        <Input
          id="register-phone"
          type="tel"
          required
          maxLength={40}
          value={values.contactPhone}
          onChange={(e) => update("contactPhone", e.target.value)}
        />
        <label htmlFor="register-name">{t("Administrator name")}</label>
        <Input
          id="register-name"
          autoComplete="name"
          required
          maxLength={200}
          value={values.adminName}
          onChange={(e) => update("adminName", e.target.value)}
        />
        <label htmlFor="register-email">{t("Administrator email")}</label>
        <Input
          id="register-email"
          type="email"
          autoComplete="email"
          required
          maxLength={254}
          value={values.adminEmail}
          onChange={(e) => update("adminEmail", e.target.value)}
        />
        <label htmlFor="register-password">{t("Password (at least 12 characters)")}</label>
        <Input
          id="register-password"
          type="password"
          autoComplete="new-password"
          required
          minLength={12}
          maxLength={128}
          value={values.password}
          onChange={(e) => update("password", e.target.value)}
        />
        <label htmlFor="register-confirm">{t("Confirm password")}</label>
        <Input
          id="register-confirm"
          type="password"
          autoComplete="new-password"
          required
          value={values.confirm}
          onChange={(e) => update("confirm", e.target.value)}
        />
        <Button className="primary wide login-submit" disabled={busy}>
          {busy ? t("Submitting…") : t("Submit for approval")}
        </Button>
        <Button type="button" variant="ghost" onClick={back}>
          {t("Back to sign in")}
        </Button>
      </form>
    </>
  );
}
