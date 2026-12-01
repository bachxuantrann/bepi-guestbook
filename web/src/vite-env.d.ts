/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** Realm Keycloak của OnlyBepi, mặc định http://localhost:8180/realms/onlybepi */
  readonly VITE_KEYCLOAK_URL?: string
  /** Guestbook API, mặc định http://127.0.0.1:8081 */
  readonly VITE_API_URL?: string
  /** Showcase của OnlyBepi, mặc định http://localhost:4321 */
  readonly VITE_SHOWCASE_URL?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
