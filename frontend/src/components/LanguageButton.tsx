import { Languages } from "lucide-react";
import { Button } from "@/components/ui/button";
import { useLanguage } from "@/shared/i18n/LanguageProvider";

export function LanguageButton() {
  const { language, setLanguage, t } = useLanguage();
  const nextLanguage = language === "en" ? "ar" : "en";
  const label = t(nextLanguage === "ar" ? "Switch to Arabic" : "Switch to English");

  return (
    <Button
      type="button"
      variant="outline"
      className="secondary language-toggle"
      aria-label={label}
      title={label}
      onClick={() => setLanguage(nextLanguage)}
    >
      <Languages size={17} aria-hidden="true" />
      <span lang={nextLanguage}>{nextLanguage === "ar" ? "العربية" : "English"}</span>
    </Button>
  );
}
