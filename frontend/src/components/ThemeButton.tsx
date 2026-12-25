import { useLanguage } from "@/shared/i18n/LanguageProvider";
import { Moon, Sun } from "lucide-react";
import { Button } from "@/components/ui/button";

export type Theme = "dark" | "light";
export function ThemeButton({
  theme,
  toggle,
  className = "",
}: {
  theme: Theme;
  toggle: () => void;
  className?: string;
}) {
  const { t } = useLanguage();
  const label = t(theme === "dark" ? "Switch to light mode" : "Switch to dark mode");
  return (
    <Button
      variant="ghost"
      size="icon"
      className={`theme-toggle ${className}`}
      title={label}
      aria-label={label}
      onClick={toggle}
    >
      {theme === "dark" ? <Sun size={18} /> : <Moon size={18} />}
    </Button>
  );
}
