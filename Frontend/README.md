# TradeVault — Frontend

Aplicación React 19 + TypeScript construida con Vite. Contiene la landing pública, las pantallas de autenticación y el diario de trading.

Visión general del proyecto: [`../README.md`](../README.md).

## Arranque

Con Docker, desde la raíz del repositorio (recomendado):

```bash
docker compose --profile development up --build
```

Sin Docker, con el backend escuchando en `http://127.0.0.1:8080`:

```bash
cp .env.example .env
npm ci
npm run dev        # http://localhost:5173
```

## Scripts

| Comando | Uso |
| --- | --- |
| `npm run dev` | Servidor de desarrollo con HMR y proxy a la API. |
| `npm run lint` | ESLint. |
| `npm run build` | Comprobación de tipos (`tsc -b`) y build de producción en `dist/`. |
| `npm run preview` | Sirve `dist/` localmente. |

Todavía no hay runner de pruebas; ver [`../docs/TEST_FRONTEND.md`](../docs/TEST_FRONTEND.md).

## Variables de entorno

| Variable | Valor por defecto | Uso |
| --- | --- | --- |
| `VITE_API_URL` | `/api` | Base del cliente `api`. |
| `VITE_AUTH_URL` | `/auth` | Base del cliente `auth`. |
| `VITE_GOOGLE_CLIENT_ID` | vacío | Activa Google Sign-In si tiene valor. |
| `VITE_PROXY_TARGET` | `http://127.0.0.1:8080` | Destino del proxy de Vite para `/api` y `/auth`. Solo en desarrollo; Compose usa `http://backend:8080`. |

Las variables `VITE_*` se incrustan en el bundle durante el build: no deben contener secretos.

`/api` y `/auth` deben servirse desde el mismo origen que el frontend: la cookie de refresh es `SameSite=Strict` con `Path=/auth`. En desarrollo lo hace el proxy de Vite y, en la imagen de producción, Nginx (`nginx.conf`).

## Estructura

| Carpeta | Contenido |
| --- | --- |
| `src/api` | Clientes Axios (`api`, `auth`), interceptores de token y clientes por dominio (`accounts`, `trades`, `alerts`). |
| `src/authContext` | Estado de sesión en memoria y recuperación con `/auth/refresh`. |
| `src/router` | `AppRouter`, `RequireAuth` y `RequireRole`. |
| `src/page` | Landing, login, registro y recuperación de contraseña. |
| `src/page/journal` | `Dashboard`, `Journal`, `OpenTrades`, `Accounts`, `Profile` y `Tools`. |
| `src/layouts` | `JournalLayout` y `JournalHeader`. |
| `src/component` | UI reutilizable, gráficos, `Sidebar` y diálogos del diario (`component/journal`). |
| `src/hook` | Hooks propios (cabecera de página). |
| `src/assets` | Imágenes e iconos. |

## Convenciones

- El access token vive solo en memoria. No usar `localStorage` ni `sessionStorage` para tokens.
- Los errores de la API se muestran con `apiErrorMessage`, que lee `{"message": "..."}`.
- Diario: fondo carbón, superficies planas con borde, cian para acciones primarias, verde/rojo solo para resultados financieros y tipografía monoespaciada para precios y P&L. Ver [`brand-spec.md`](brand-spec.md).
- Las tablas necesitan `caption`, desplazamiento horizontal en pantallas pequeñas y estado expresado con texto además de color.
- Los diálogos usan `role="dialog"`, `aria-modal`, etiqueta accesible, overlay, botón de cierre explícito y cierre con Escape.

Más detalle sobre sesión y guards: [`../docs/auth-guards.md`](../docs/auth-guards.md).
