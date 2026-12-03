# Refresh tokens

## Objetivo

El ciclo de refresh tokens mantiene la sesión sin exponer el token de larga
duración al JavaScript del navegador.

- El **access token** es un JWT de una hora. Se devuelve en el cuerpo de login,
  Google y refresh, y el frontend lo guarda solo en memoria.
- El **refresh token** es un valor opaco de 64 bytes generado con `SecureRandom`.
  Viaja únicamente en la cookie `HttpOnly` `refreshToken` y en la base de datos
  solo se guarda su hash SHA-256.

El resumen de todos los endpoints de autenticación está en
[`backend-authentication-and-testing.md`](backend-authentication-and-testing.md#21-resumen-de-endpoints).

## Cookie `refreshToken`

| Atributo | Valor |
| --- | --- |
| `HttpOnly` | Siempre. El frontend no puede leerla. |
| `SameSite` | `Strict`. |
| `Path` | `/auth`. La reciben login, refresh, logout y revoke, pero no `/api/**`. |
| `Secure` | Según `AUTH_COOKIE_SECURE` (`app.auth.cookie-secure`). |
| `Max-Age` | 30 días con “Remember me”; sin él, no se envía y es una cookie de sesión. |

| Sesión | Cookie | Vigencia del refresh token |
| --- | --- | --- |
| Sin “Remember me” | De sesión (se borra al cerrar el navegador) | 24 horas |
| Con “Remember me” | Persistente, `Max-Age=30 días` | 30 días |

El indicador `remember_me` se guarda con cada refresh token y se hereda en cada
rotación, así que la duración elegida al iniciar sesión se conserva.

## Endpoints

### `POST /auth/login` y `POST /auth/google`

Autentican al usuario, crean y persisten un refresh token, devuelven el access
token y establecen la cookie.

### `POST /auth/refresh`

No requiere access token. El servidor:

1. Lee el refresh token de la cookie.
2. Calcula su hash y busca el registro con un bloqueo pesimista, para que dos
   refresh simultáneos no reutilicen el mismo token.
3. Rechaza tokens ausentes, inexistentes, expirados o revocados con `401`
   `SESSION_EXPIRED`.
4. Revoca el token usado.
5. Crea y persiste un nuevo refresh token con la misma opción “Remember me”.
6. Devuelve un access token nuevo y reemplaza la cookie.

La operación es transaccional: la revocación y la creación del reemplazo se
confirman juntas.

### `POST /auth/logout`

Revoca el refresh token de la cookie, si existe, y elimina la cookie. Es
idempotente y responde `200` con `LOGOUT_SUCCESS`.

### `POST /auth/revoke`

Revoca todos los refresh tokens del usuario asociado al token de la cookie,
elimina la cookie y responde `204 No Content`. No revela si el token recibido
existía, estaba expirado o ya había sido revocado.

### `POST /auth/password/reset`

Al restablecer la contraseña se revocan todos los refresh tokens del usuario y
se elimina la cookie del navegador que hizo la petición.

## Rotación y revocación

Cada refresh exitoso consume el token original; un token rotado nunca se
reactiva y, si vuelve a usarse, se rechaza como revocado. El valor en texto
plano nunca se persiste.

La entidad `RefreshToken` guarda el hash, el usuario, la fecha de creación, la
de expiración, `revoked` y `remember_me`.

Revocar refresh tokens no invalida los access tokens ya emitidos: siguen siendo
válidos hasta su expiración (una hora como máximo).

## Configuración

| Variable | Desarrollo | Producción |
| --- | --- | --- |
| `AUTH_COOKIE_SECURE` | `false`, para trabajar con `http://localhost` | `true`, con la aplicación servida por HTTPS |
| `JWT_SECRET` | Generado con `openssl rand -base64 32` | Secreto propio del entorno; rotarlo invalida los access tokens vigentes |

Como la cookie es `SameSite=Strict` y tiene `Path=/auth`, el frontend y `/auth`
deben compartir origen. En local lo resuelve el proxy de Vite y, en el perfil
`production`, Nginx (ver
[`docker-development-production.md`](docker-development-production.md)).

## Verificación manual

1. Iniciar sesión con un cliente que conserve cookies y comprobar los atributos
   de `refreshToken`.
2. Llamar `/auth/refresh` y comprobar que llega un access token nuevo y una
   cookie nueva.
3. Repetir `/auth/refresh` con la cookie anterior y comprobar `401`.
4. Llamar `/auth/logout` y comprobar `200` y que la cookie se elimina.
5. Iniciar sesión en dos clientes y llamar `/auth/revoke` desde uno; los refresh
   tokens de ambos deben dejar de funcionar.
6. Iniciar sesión con y sin “Remember me” y comprobar que `Max-Age` solo aparece
   en el primer caso, también después de varias rotaciones.
