import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";
import { fileURLToPath } from "node:url";

const proxy = {
  "/api": {
    target: process.env.GRAPPLE_ESL_BACKEND_URL ?? "http://127.0.0.1:8080",
    changeOrigin: false,
  },
};
export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: { alias: { "@": fileURLToPath(new URL("./src", import.meta.url)) } },
  server: { proxy, strictPort: true },
  preview: { proxy, strictPort: true },
});
