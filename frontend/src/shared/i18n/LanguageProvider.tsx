import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { Direction } from "radix-ui";
import { arabic } from "./arabic";

type Language = "en" | "ar";
type Values = Record<string, string | number>;
type LanguageContextValue = {
  language: Language;
  setLanguage: (language: Language) => void;
  t: (message: string, values?: Values) => string;
};

const preferenceKey = "grapple-language";
const LanguageContext = createContext<LanguageContextValue | null>(null);

export function LanguageProvider({ children }: { children: ReactNode }) {
  const [language, setLanguage] = useState<Language>(() =>
    localStorage.getItem(preferenceKey) === "ar" ? "ar" : "en",
  );
  const direction = language === "ar" ? "rtl" : "ltr";

  useEffect(() => {
    document.documentElement.lang = language;
    document.documentElement.dir = direction;
    localStorage.setItem(preferenceKey, language);
  }, [direction, language]);

  const context = useMemo<LanguageContextValue>(
    () => ({
      language,
      setLanguage,
      t(message, values) {
        const translation =
          language === "ar" && Object.hasOwn(arabic, message) ? arabic[message] : message;
        if (!values) return translation;
        return translation.replace(/\{(\w+)\}/g, (placeholder, key: string) =>
          Object.hasOwn(values, key) ? String(values[key]) : placeholder,
        );
      },
    }),
    [language],
  );

  return (
    <LanguageContext.Provider value={context}>
      <Direction.Provider dir={direction}>{children}</Direction.Provider>
    </LanguageContext.Provider>
  );
}

export function useLanguage() {
  const context = useContext(LanguageContext);
  if (!context) throw new Error("LanguageProvider is required.");
  return context;
}
