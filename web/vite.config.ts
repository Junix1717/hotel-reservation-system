import react from "@vitejs/plugin-react";
import { defineConfig } from "vitest/config";

const gateway = "http://localhost:8080";

export default defineConfig({
  plugins: [react()],
  server: {
    // En desarrollo, la API es la que ya sirve el gateway de Docker.
    proxy: { "/auth": gateway, "/habitaciones": gateway, "/reservas": gateway },
  },
  test: { environment: "jsdom", setupFiles: "./src/pruebas.ts" },
});
