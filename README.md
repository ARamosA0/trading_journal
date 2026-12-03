# TradeVault — Trading Journal

Diario de trading web para registrar operaciones, cerrarlas total o parcialmente, importar el historial de SimpleFX y Bitget, analizar resultados por cuenta y recibir alertas de precio.

| Capa | Tecnología |
| --- | --- |
| Backend | Spring Boot 4 (Java 17), Spring Security, JWT, Spring Data JPA |
| Base de datos | PostgreSQL 15 |
| Frontend | React 19, TypeScript, Vite, Tailwind CSS, ECharts |
| Entorno local | Docker Compose (perfiles `development` y `production`) |

## Arranque rápido

Requisitos: Docker con Compose v2 y `openssl`.

```bash
cp .env.example .env
# Completar POSTGRES_USER y POSTGRES_PASSWORD, y generar el secreto:
openssl rand -base64 32   # pegar el resultado en JWT_SECRET
docker compose --profile development up --build
```

| Servicio | URL |
| --- | --- |
| Frontend | http://localhost:3000 |
| Backend | http://localhost:8080 |
| PostgreSQL | `localhost:5432` |

Primeros pasos en la aplicación:

1. Registrarse en `/signup` e iniciar sesión.
2. Crear una cuenta en **Accounts** eligiendo el proveedor (SimpleFX o Bitget). Sin una cuenta con proveedor no se pueden crear ni importar trades.
3. Registrar trades desde **Journal** o importar un export con **Import trades**.

Opciones adicionales (Google Sign-In, SMTP, imagen de producción local, ejecución sin Docker): [`docs/docker-development-production.md`](docs/docker-development-production.md).

## Verificación

```bash
# Backend: suite completa (requiere el perfil development levantado)
docker compose --profile development exec -T backend mvn test

# Frontend
cd Frontend && npm run lint && npm run build
```

## Estructura

```text
.
├── Backend/            API Spring Boot (controller, service, repository, entity, dto, security, config)
├── Frontend/           Aplicación React + Vite
├── docs/               Documentación funcional y técnica
├── docker-compose.yaml Perfiles development y production
├── schema.sql          Referencia del esquema (el backend usa ddl-auto=update)
├── GLOSSARY.md         Términos de dominio
└── AGENTS.md           Reglas del repositorio para contribuidores y agentes
```

## Documentación

**Funcionalidad**

| Documento | Contenido |
| --- | --- |
| [`docs/accounts.md`](docs/accounts.md) | Cuentas, proveedores, cuentas heredadas y API. |
| [`docs/trades.md`](docs/trades.md) | Ciclo de vida de un trade, cierres parciales y API. |
| [`docs/trade-import.md`](docs/trade-import.md) | Formatos de SimpleFX y Bitget, reglas, archivos repetidos y límites. |
| [`docs/price-alerts.md`](docs/price-alerts.md) | Alertas de precio y stream SSE. |
| [`GLOSSARY.md`](GLOSSARY.md) | Proveedor, cuenta heredada, moneda de importación y lote de importación. |

**Autenticación**

| Documento | Contenido |
| --- | --- |
| [`docs/backend-authentication-and-testing.md`](docs/backend-authentication-and-testing.md) | Registro, login, Google, recuperación de contraseña, catálogo de mensajes e inventario de pruebas. |
| [`docs/refresh-tokens.md`](docs/refresh-tokens.md) | Cookie de refresh, rotación, “Remember me” y revocación. |
| [`docs/auth-guards.md`](docs/auth-guards.md) | Rutas protegidas, sesión en memoria e interceptores en el frontend. |

**Desarrollo y operación**

| Documento | Contenido |
| --- | --- |
| [`docs/docker-development-production.md`](docs/docker-development-production.md) | Perfiles de Compose, variables y desarrollo sin Docker. |
| [`docs/TEST_BACKEND.md`](docs/TEST_BACKEND.md) | Cómo escribir y ejecutar pruebas backend. |
| [`docs/TEST_FRONTEND.md`](docs/TEST_FRONTEND.md) | Propuesta de pruebas frontend (Vitest, Testing Library, Playwright). |
| [`docs/deployment-plan.md`](docs/deployment-plan.md) | Plan de despliegue en Vercel, Render y Neon (pendiente). |
| [`Frontend/README.md`](Frontend/README.md) | Scripts, variables y estructura del frontend. |
| [`Frontend/brand-spec.md`](Frontend/brand-spec.md) | Identidad visual. |

## Estado y pendientes

- No hay migraciones de esquema: Hibernate usa `ddl-auto=update`.
- El frontend todavía no tiene pruebas automáticas; el backend no tiene pruebas de controller ni de integración con PostgreSQL más allá del arranque del contexto.
- Las alertas de precio solo reciben precios automáticos (Bitget) para cripto en USDT; los pares forex no se actualizan solos.
- CORS solo admite orígenes `localhost`; hay que añadir el de producción antes de desplegar.

La lista completa de pendientes está en [`AGENTS.md`](AGENTS.md#known-follow-ups).
