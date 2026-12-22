import { createRoot } from "react-dom/client";
import Portal from "./features/portal/Portal";
import "@fontsource-variable/geist";
import "./styles.css";

createRoot(document.getElementById("root")!).render(<Portal />);
