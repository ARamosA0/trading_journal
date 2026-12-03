# Plan de despliegue: Vercel, Render y Neon

**Estado:** plan acordado, pendiente de implementación  
**Objetivo:** desplegar una prueba económica del journal con el frontend en Vercel, la API Spring Boot en Render y PostgreSQL en Neon.

## Arquitectura y decisiones

| Componente | Configuración prevista |
| --- | --- |
| Frontend | Vercel, proyecto con raíz `Frontend`, dominio `*.vercel.app` |
| Backend | Render Web Service construido con `Backend/Dockerfile` |
| Base de datos | Proyecto PostgreSQL vacío de Neon, región `aws-us-east-1` |
| Región del backend | Virginia, para mantener Render y Neon en la misma región |
| Despliegues | Rama `main`; sin despliegues Preview ni entornos separados |
| Dominio propio | No se configura en esta primera etapa |
| Autenticación opcional | Google Sign-In y envío de correo se dejan para después |

La aplicación conserva sus rutas actuales. Vercel servirá el frontend y hará proxy de `/api/*` y `/auth/*` a Render, de modo que el navegador use un único origen y la cookie de refresh siga siendo same-origin. Los rewrites externos de Vercel mantienen la URL del navegador. [Documentación de rewrites de Vercel](https://vercel.com/docs/routing/rewrites)

## Cambios previstos en el repositorio

### Render y backend

- Añadir `render.yaml` en la raíz para definir el servicio Docker, la rama `main`, la región Virginia, el Dockerfile `Backend/Dockerfile`, el contexto `Backend` y filtros de build para cambios del backend y del propio Blueprint. Render admite Dockerfiles y configuración de monorepos mediante `dockerfilePath`, `dockerContext` y filtros. [Docker en Render](https://render.com/docs/docker), [soporte de monorepos](https://render.com/docs/monorepo-support)
- Hacer que Spring Boot escuche en `PORT` con `server.port=${PORT:8080}`. Render espera que los servicios web escuchen en `0.0.0.0` y usa `PORT` (por defecto `10000`). [Web Services de Render](https://render.com/docs/web-services)
- Ajustar el máximo de heap de Java al plan gratuito de 512 MB; el Dockerfile actual configura `MaxRAMPercentage=75`, que deja poco margen para memoria nativa.
- Añadir `GET /health`, accesible sin JWT. Debe comprobar la conexión a PostgreSQL, responder `2xx` si está saludable y `5xx` si falla, sin incluir datos internos en la respuesta. Render usará `/health` como health check HTTP. [Health checks de Render](https://render.com/docs/health-checks)
- Configurar CORS con el origen exacto de producción de Vercel y los orígenes locales existentes; no usar `*` con credenciales.

### Neon y persistencia

- Crear un proyecto Neon vacío en `aws-us-east-1`; no importar datos de desarrollo.
- Guardar en Render la URL JDBC con SSL (`sslmode=require`), el usuario y la contraseña de Neon como variables protegidas.
- Para esta prueba, conservar `spring.jpa.hibernate.ddl-auto=update`; Hibernate creará/actualizará el esquema en el primer arranque. No se incorpora un sistema de migraciones en esta etapa.

### Vercel y enrutamiento

- Crear el proyecto Vercel con raíz `Frontend`, preset Vite, instalación `npm ci`, build `npm run build` y salida `dist`.
- Añadir `Frontend/vercel.json` con:
  1. Rewrites de `/api/:path*` y `/auth/:path*` a la URL pública de Render.
  2. Fallback de rutas SPA a `/index.html`, después de las reglas de API y autenticación. [Vite en Vercel](https://vercel.com/docs/frameworks/frontend/vite)
  3. Despliegues Git habilitados para `main` y deshabilitados para las demás ramas.
- Definir en Vercel `VITE_API_URL=/api` y `VITE_AUTH_URL=/auth`. No configurar `VITE_PROXY_TARGET`, que solo se usa para el proxy local de Vite.

## Variables y secretos

Configurar desde los paneles de los proveedores; no guardar valores secretos en el repositorio.

**Render:**

- `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` y `SPRING_DATASOURCE_PASSWORD` con los datos JDBC de Neon.
- `JWT_SECRET` con un secreto aleatorio fuerte y exclusivo para producción.
- `AUTH_COOKIE_SECURE=true`.
- `AUTH_EMAIL_ENABLED=false`.
- `GOOGLE_CLIENT_ID` vacío o sin configurar.
- Origen de producción de Vercel en la configuración de CORS.

**Vercel:**

- `VITE_API_URL=/api`.
- `VITE_AUTH_URL=/auth`.
- No definir `VITE_GOOGLE_CLIENT_ID` mientras Google Sign-In esté deshabilitado.

## Orden de despliegue

1. Preparar los cambios del backend y el Blueprint; ejecutar las verificaciones locales indicadas abajo.
2. Crear Neon en `aws-us-east-1` y obtener la URL JDBC y credenciales.
3. Crear/sincronizar el servicio Render desde `render.yaml`, añadir las variables protegidas y desplegar `main` en Virginia. Confirmar `/health` y guardar la URL `onrender.com`.
4. Configurar esa URL como destino de los rewrites en `Frontend/vercel.json`, crear el proyecto Vercel con raíz `Frontend`, establecer sus variables y desplegar `main`.
5. Una vez conocida la URL final de Vercel, confirmar que está en la allowlist CORS de Render y comprobar el flujo completo por el dominio Vercel.

## Verificación y aceptación

- Backend: ejecutar `cd Backend && ./mvnw test`; el empaquetado Docker y el arranque en Render deben completar correctamente.
- Frontend: ejecutar `cd Frontend && npm run build`; Vercel debe publicar los archivos desde `dist`.
- Comprobar `GET /health` en Render: responde saludable con Neon disponible y falla como no saludable cuando la conexión a la base no está disponible.
- Abrir la página principal y una ruta interna directamente desde el dominio Vercel; ambas deben cargar.
- Desde Vercel, registrar/iniciar sesión, refrescar la sesión y cerrar sesión. Verificar que la cookie de refresh tenga `HttpOnly`, `Secure`, `SameSite=Strict` y `Path=/auth`.
- Confirmar que las llamadas a `/api/*` llegan al backend, crear una cuenta y un trade de prueba e importar un archivo pequeño. Los datos deben seguir disponibles después de reiniciar el servicio backend.
- Revisar los logs de Render y el consumo mensual y almacenamiento de Neon.

## Límites y evolución

- Render Free duerme un servicio tras 15 minutos sin tráfico y el siguiente arranque suele tardar alrededor de un minuto. Render indica que su nivel gratuito está destinado a pruebas y proyectos personales, no a producción. [Límites de Render Free](https://render.com/docs/free)
- Neon Free incluye actualmente 100 CU-horas mensuales y 1 GB de almacenamiento por proyecto. [Precios de Neon](https://neon.com/pricing)
- Vercel Hobby se limita a uso personal y no comercial. Para un uso comercial, pasar a Vercel Pro; para disponibilidad continua del backend, usar un plan Render de pago. [Plan Hobby de Vercel](https://vercel.com/docs/plans/hobby)
- Con email desactivado, la recuperación de contraseña no enviará mensajes. Además, Render Free bloquea SMTP saliente en los puertos 25, 465 y 587; al habilitar email se deberá usar una API de correo por HTTPS o un plan de Render compatible. [Límites de Render Free](https://render.com/docs/free)
- Antes de aceptar datos importantes de usuarios, añadir migraciones de esquema, definir copias de seguridad y revisar el plan de disponibilidad. El esquema actual usa `ddl-auto=update` y no ofrece rollback de cambios de base de datos.
- Google Sign-In queda para una fase posterior: requerirá configurar `GOOGLE_CLIENT_ID` en Render y `VITE_GOOGLE_CLIENT_ID` en Vercel, además de autorizar el origen de Vercel en Google.
