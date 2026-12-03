# Protección del diario y autorización por rol

## Objetivo

Las rutas del diario requieren una sesión válida en el frontend, y las peticiones
al backend incluyen el access token JWT. La cookie de refresh token es `HttpOnly`
y nada de la sesión se guarda en `localStorage`.

La protección visual del frontend no reemplaza la seguridad del backend: Spring
Security es la autoridad final para permitir o rechazar cada petición.

Este documento cubre el lado del frontend. Las reglas del backend están en
[`backend-authentication-and-testing.md`](backend-authentication-and-testing.md)
y el ciclo de la cookie en [`refresh-tokens.md`](refresh-tokens.md).

## Rutas

| Ruta | Acceso | Pantalla |
| --- | --- | --- |
| `/` | Pública | Landing |
| `/login`, `/signup` | Pública | Login y registro |
| `/forgot-password`, `/reset-password` | Pública | Recuperación de contraseña |
| `/journal` | Sesión | Historial de trades |
| `/dashboard` | Sesión | Métricas y gráficos |
| `/opentrades` | Sesión | Posiciones abiertas |
| `/accounts` | Sesión | Cuentas e importación |
| `/tools` | Sesión | Herramientas (alertas de precio) |
| `/profile` | Sesión | Perfil |

Las rutas están definidas en `Frontend/src/router/AppRouter.tsx`.

## Estado de sesión

`AuthContext` mantiene en memoria:

- `token`: access token usado en la cabecera `Authorization`.
- `user`: nombre, email y rol del usuario.
- `isLoading`: indica que todavía se está intentando recuperar la sesión.

Cuando la aplicación arranca, `AuthProvider` llama `POST /auth/refresh`. El
navegador envía la cookie `refreshToken` automáticamente gracias a
`withCredentials: true`. Si el refresh es válido, el nuevo access token se guarda
en memoria; si falla, se limpia la sesión y `RequireAuth` redirige a `/login`.

**Remember me** no guarda credenciales ni el access token en el navegador. Solo
cambia la duración de la cookie: persistente durante 30 días si está marcado y
cookie de sesión (refresh de 24 horas) si no.

## Guard de autenticación

`Frontend/src/router/RequireAuth.tsx` usa `Outlet` para renderizar las rutas
hijas solo cuando `isAuthenticated` es verdadero:

```tsx
<Route element={<RequireAuth />}>
    <Route element={<JournalLayout />}>
        <Route path="/journal" element={<Journal />} />
        <Route path="/dashboard" element={<Dashboard />} />
        {/* …resto de rutas del diario */}
    </Route>
</Route>
```

Durante `isLoading` se muestra un estado temporal y no se redirige, para no
enviar al usuario al login mientras todavía se comprueba la cookie.

## Guard por rol

`Frontend/src/router/RequireRole.tsx` restringe un grupo de rutas:

```tsx
<Route element={<RequireAuth />}>
    <Route element={<RequireRole roles={["ADMIN"]} />}>
        <Route path="/admin/users" element={<Users />} />
    </Route>
</Route>
```

Si el usuario está autenticado pero no tiene el rol requerido, se redirige a
`/journal`. Hoy no hay rutas administrativas, así que `RequireRole` no se usa en
`AppRouter`.

## Interceptores Axios

El cliente `api` (`Frontend/src/api/api.ts`) agrega a cada petición:

```http
Authorization: Bearer <access-token>
Accept-Language: <idioma del navegador>
```

Cuando una petición devuelve `401`, el interceptor ejecuta un refresh y reintenta
la petición original una sola vez. Las llamadas concurrentes reutilizan la misma
promesa de refresh para no rotar varias veces la misma sesión.

Si el refresh falla, se elimina el access token y se emite el evento interno
`auth:expired`, que limpia el estado de `AuthContext`.

El stream de alertas (`streamAlerts`) usa `fetch` en lugar de Axios, porque
necesita leer el cuerpo como stream; añade el mismo header `Authorization` pero
no pasa por este interceptor (ver [`price-alerts.md`](price-alerts.md)).

## Login

La respuesta de login, Google y refresh tiene esta forma:

```json
{
  "token": "...",
  "id": "...",
  "email": "user@email.com",
  "userName": "usuario",
  "rol": "USER",
  "code": "LOGIN_SUCCESS",
  "message": "Login successful",
  "type": "SUCCESS"
}
```

El frontend convierte `rol` en `role` y lo normaliza a mayúsculas antes de
guardarlo. Después del login se redirige a la ruta solicitada originalmente o, si
no existe, a `/journal`. Las decisiones deben tomarse con `code`, no comparando
el texto de `message`.

## Registro

`/signup` llama `POST /auth/register` y, si tiene éxito, muestra el mensaje y pide
iniciar sesión. El registro no crea cookie de refresh, así que no deja una sesión
abierta.

## Google Sign-In

Login y Signup muestran el botón de Google Identity Services cuando se configura
`VITE_GOOGLE_CLIENT_ID`. El navegador envía el ID token a `POST /auth/google` y el
backend lo valida y crea la sesión propia. `GOOGLE_CLIENT_ID` (backend) y
`VITE_GOOGLE_CLIENT_ID` (frontend) deben ser el mismo Client ID, y el origen del
frontend debe estar autorizado en Google Cloud Console. Detalle de la validación:
[`backend-authentication-and-testing.md`](backend-authentication-and-testing.md#51-inicio-de-sesión-con-google).

## Recuperación de contraseña

- `/forgot-password` llama `POST /auth/password/forgot`. La respuesta es siempre
  la misma, exista o no la cuenta, para no revelar qué correos están registrados.
- El correo contiene un enlace a `PASSWORD_RESET_URL` (por defecto
  `http://localhost:3000/reset-password`) con un token de un solo uso válido
  durante 15 minutos.
- `/reset-password` envía el token y la nueva contraseña a
  `POST /auth/password/reset`. Tras el cambio se cierran todas las sesiones de
  refresh del usuario.
- SMTP está deshabilitado por defecto (`AUTH_EMAIL_ENABLED=false`): el flujo
  responde con normalidad pero no envía correo.

Detalle del backend:
[`backend-authentication-and-testing.md`](backend-authentication-and-testing.md#52-recuperación-de-contraseña).

## Autorización en backend

`SecurityConfig` deja públicos `/auth/**` y las peticiones `OPTIONS`; todo lo
demás requiere JWT:

```java
.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
.requestMatchers("/auth/**").permitAll()
.anyRequest().authenticated()
```

Los endpoints que necesiten un rol usan `@PreAuthorize`:

```java
@PreAuthorize("hasRole('ADMIN')")
```

El filtro JWT convierte `ADMIN` en la autoridad `ROLE_ADMIN`, por lo que
`hasRole('ADMIN')` es la expresión correcta.

El guard de React solo evita mostrar pantallas no autorizadas. Cualquiera puede
ignorar el frontend y llamar directamente a la API, por lo que cada operación
sensible debe validar sesión, rol y propiedad de los datos en el backend.

## Respuestas de seguridad

- `401 Unauthorized`: no hay una sesión válida o el JWT expiró.
- `403 Forbidden`: la sesión es válida, pero el rol no tiene permisos.

## Verificación manual

1. Abrir `/journal` sin iniciar sesión y comprobar la redirección a `/login`.
2. Iniciar sesión y comprobar la redirección a `/journal`.
3. Recargar la página y comprobar que la sesión se recupera mediante
   `/auth/refresh`.
4. Esperar o simular la expiración del access token y comprobar que una petición
   protegida se reintenta después del refresh.
5. Llamar `GET /api/usuarios?param=x` con un usuario `USER` y comprobar que el
   backend responde `403`.
6. Marcar y desmarcar “Remember me”; comprobar que la cookie solo tiene
   `Max-Age` al marcarlo y que la duración sobrevive a cada rotación.
7. Iniciar sesión con Google con el Client ID correcto y comprobar que el backend
   rechaza credenciales con otra audiencia o con correo no verificado.
8. Solicitar dos restablecimientos para la misma cuenta; comprobar que solo el
   enlace más reciente funciona y que no se puede reutilizar.
