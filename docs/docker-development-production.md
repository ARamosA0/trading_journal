# Docker: desarrollo y producción local

El proyecto ofrece dos perfiles en `docker-compose.yaml`. Ambos usan el mismo
servicio PostgreSQL (`db`, sin perfil) y no están pensados para arrancar a la vez:
los dos publican el frontend en el puerto `3000`.

| Servicio | Perfil | Puerto en el host |
| --- | --- | --- |
| `db` (PostgreSQL 15) | ninguno: arranca con cualquier perfil | `127.0.0.1:5432` (`POSTGRES_PORT`) |
| `backend` | `development` | `8080` |
| `frontend` (Vite) | `development` | `3000` → `5173` del contenedor |
| `backend-production` | `production` | no publicado |
| `frontend-production` (Nginx) | `production` | `3000` → `8080` del contenedor |

## Preparar variables

Desde la raíz:

```bash
cp .env.example .env
```

Completa `POSTGRES_USER`, `POSTGRES_PASSWORD` y `JWT_SECRET` (generado con
`openssl rand -base64 32`); Compose se niega a arrancar si falta alguno. Google y
SMTP son opcionales. `.env` no se copia al contexto de ninguna imagen: los
`.dockerignore` lo excluyen.

| Variable | Uso |
| --- | --- |
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_PORT` | Base de datos y credenciales que recibe el backend. |
| `JWT_SECRET` | Firma HS256 de los access tokens (Base64, al menos 256 bits). |
| `GOOGLE_CLIENT_ID` | Opcional. Se pasa al backend y, como `VITE_GOOGLE_CLIENT_ID`, al frontend. |
| `AUTH_EMAIL_ENABLED`, `SMTP_*` | Opcional. Envío de correos de recuperación. |
| `AUTH_COOKIE_SECURE` | `true` solo cuando se sirve por HTTPS. |
| `PASSWORD_RESET_URL` | Página del frontend que recibe el token de recuperación. |
| `ALERTS_MARKET_DATA_ENABLED` | `true` por defecto: el backend consulta precios públicos de Bitget para las alertas. `false` para trabajar sin conexión. |

## Desarrollo

```bash
docker compose --profile development up --build
```

- Frontend Vite: `http://localhost:3000`.
- Backend Spring Boot: `http://localhost:8080`.
- PostgreSQL: `localhost:5432` (solo loopback).
- Frontend y backend montan el código fuente. Vite recarga los cambios; Maven
  ejecuta `spring-boot:run` con devtools.
- Vite reenvía `/api` y `/auth` a `http://backend:8080`, de modo que el
  navegador ve un solo origen y la cookie de refresh funciona.
- Las dependencias Maven y Node se guardan en volúmenes nombrados. `npm ci` corre
  al arrancar el frontend para que el volumen `node_modules` coincida con el lock.
- El backend corre como UID/GID 1000 para que `Backend/target` no quede propiedad
  de root en el host.

Pruebas backend:

```bash
docker compose --profile development exec -T backend mvn test
```

### Desarrollo sin Docker para backend o frontend

Se puede levantar solo la base de datos y ejecutar el resto en el host:

```bash
docker compose up -d db
```

- **Backend** (desde `Backend/`): la URL por defecto es
  `jdbc:postgresql://localhost:5432/app_db`. Exportar
  `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` y `JWT_SECRET` con
  los valores de `.env` y ejecutar `./mvnw spring-boot:run`.
- **Frontend** (desde `Frontend/`): copiar `.env.example` a `.env`, ejecutar
  `npm ci` y `npm run dev`. Vite sirve en `http://localhost:5173` y reenvía
  `/api` y `/auth` a `VITE_PROXY_TARGET` (por defecto `http://127.0.0.1:8080`).

## Imagen de producción local

```bash
docker compose --profile production up --build
```

Esta configuración construye el JAR con Maven y lo ejecuta en una imagen JRE
como usuario no root. Vite construye los assets y Nginx no privilegiado los
sirve en `http://localhost:3000`, aplica el fallback de SPA para React Router y
reenvía `/api/*` y `/auth/*` al backend interno. El backend no publica el puerto
8080 al host en este perfil.

En `/api/` Nginx desactiva el buffering y permite lecturas de hasta una hora,
para que funcione el stream SSE de alertas de precio. También acepta cuerpos de
hasta 11 MB (`client_max_body_size`), para que las importaciones de 10 MB lleguen
al backend y sea este quien responda `413` con su mensaje JSON.

`VITE_API_URL`, `VITE_AUTH_URL` y `VITE_GOOGLE_CLIENT_ID` se inyectan como build
args y quedan incorporados en el bundle; si cambian, hay que volver a construir
la imagen del frontend. Las credenciales del backend se leen del entorno en
tiempo de ejecución.

El perfil `production` permite comprobar localmente la imagen de runtime; no es
la topología de despliegue real (ver [`deployment-plan.md`](deployment-plan.md)).
En un despliegue real, configura HTTPS y `AUTH_COOKIE_SECURE=true` en el backend.

## Comandos útiles

```bash
docker compose --profile development logs -f backend   # seguir los logs del backend
docker compose --profile development down              # parar sin borrar datos
docker compose --profile development down -v           # parar y BORRAR la base y las cachés
```

Si otro proyecto ya ocupa el puerto `5432` del host, `db` no arranca (`port is
already allocated`). Define otro puerto en `.env`, por ejemplo `POSTGRES_PORT=55432`;
dentro de Compose el backend sigue usando `db:5432`.

Cambiar `POSTGRES_USER` o `POSTGRES_PASSWORD` en `.env` no modifica una base ya
inicializada en el volumen `postgres_data`: hay que cambiar la credencial dentro
de PostgreSQL o recrear el volumen.

## Contextos de build

`Backend/.dockerignore` y `Frontend/.dockerignore` excluyen dependencias,
outputs, archivos de IDE, documentación y `.env` de sus contextos. El build de
producción usa etapas separadas: Maven/JDK y Node solo están en las etapas de
build; el runtime contiene un JRE o Nginx no privilegiado.
