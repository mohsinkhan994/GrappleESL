import { createRoot } from "react-dom/client";
import Portal from "./features/portal/Portal";
import { LanguageProvider } from "./shared/i18n/LanguageProvider";
import "@fontsource-variable/geist";
import "./styles.css";

createRoot(document.getElementById("root")!).render(
  <LanguageProvider>
    <Portal />
  </LanguageProvider>,
);
