# Cuentas: proveedores y API

## 1. Objetivo

Una cuenta agrupa los trades de un usuario en un broker o exchange concreto. Cada trade pertenece a una cuenta, y las pantallas `Journal`, `Dashboard` y `OpenTrades` muestran solo los datos de la cuenta seleccionada.

| Archivo | Responsabilidad |
| --- | --- |
| `Backend/src/main/java/com/portfolio/portfolio/entity/Account.java` | Entidad JPA de la cuenta. |
| `Backend/src/main/java/com/portfolio/portfolio/entity/AccountProvider.java` | Proveedores soportados (`SIMPLEFX`, `BITGET`) y su nombre visible. |
| `Backend/src/main/java/com/portfolio/portfolio/service/AccountService.java` | Validaciones, resumen (balance neto, win rate) y archivado. |
| `Backend/src/main/java/com/portfolio/portfolio/service/AccountProviderBackfill.java` | Asigna proveedor a cuentas heredadas al arrancar. |
| `Backend/src/main/java/com/portfolio/portfolio/controller/AccountController.java` | API HTTP protegida por JWT. |
| `Frontend/src/api/accounts.ts` | Cliente tipado y almacenamiento de la cuenta seleccionada. |
| `Frontend/src/page/journal/Accounts.tsx` | Alta, edición, archivado, selección e importación. |

## 2. Proveedor y etiqueta

- `provider` es la identidad estable del broker/exchange y decide qué reglas se aplican (trades manuales, adaptador de importación, moneda del P&L). Es obligatorio al crear una cuenta.
- `broker` es solo una etiqueta visible. Si se omite, toma el nombre del proveedor (`SimpleFX` o `Bitget`).

**Cuentas heredadas.** Las cuentas creadas antes de existir `provider` pueden no tenerlo. Al arrancar, `AccountProviderBackfill` asigna el proveedor a las cuentas cuyo `broker` sea `SimpleFX` o `Bitget` (sin distinguir mayúsculas). Las cuentas `Manual` o con etiquetas desconocidas quedan sin proveedor: sus trades siguen siendo legibles, pero no admiten trades nuevos ni importaciones hasta que se edite la cuenta y se le asigne uno. La asignación conserva el `id`, la etiqueta y los trades existentes.

La terminología está definida en [`GLOSSARY.md`](../GLOSSARY.md).

## 3. Reglas

| Campo | Regla |
| --- | --- |
| `name` | Obligatorio al crear. |
| `provider` | Obligatorio al crear (`SIMPLEFX` o `BITGET`). |
| `balance` | Balance inicial; no puede ser negativo. Por defecto `0.00`, redondeado a 2 decimales. |
| `currency` | Código de 3 letras o `USDT`; se normaliza a mayúsculas. Por defecto `USD`. |
| `state` | `ACTIVE`, `INACTIVE` o `ARCHIVED`. Por defecto `ACTIVE`. |

Para importar archivos, la moneda debe coincidir con la del proveedor: `USD` para SimpleFX y `USDT` para Bitget (ver [`trade-import.md`](trade-import.md)).

Cuando se crea un trade sin `accountId`, se usa la primera cuenta `ACTIVE` con proveedor, por orden de creación (ver [`trades.md`](trades.md)).

## 4. Endpoints

Todos requieren `Authorization: Bearer <token>`. Solo se ven y modifican cuentas del usuario autenticado que no estén eliminadas; cualquier otra responde `404`.

| Método y ruta | Respuesta | Descripción |
| --- | --- | --- |
| `GET /api/accounts` | `200` | Lista las cuentas del usuario con su resumen. |
| `GET /api/accounts/{id}` | `200` | Devuelve una cuenta. |
| `POST /api/accounts` | `201` + `Location` | Crea una cuenta. |
| `PUT /api/accounts/{id}` | `200` | Actualización parcial: solo cambia los campos enviados y no vacíos. |
| `DELETE /api/accounts/{id}` | `204` | Archivado lógico (`deletedAt` y `state=ARCHIVED`). |
| `POST /api/accounts/{id}/trade-imports` | `200` | Importa un archivo; ver [`trade-import.md`](trade-import.md). |

Ejemplo de alta:

```json
{
  "name": "Bitget futures",
  "provider": "BITGET",
  "balance": 1500,
  "currency": "USDT"
}
```

Respuesta:

```json
{
  "id": "01JACCOUNT...",
  "name": "Bitget futures",
  "broker": "Bitget",
  "provider": "BITGET",
  "balance": 1500.00,
  "netBalance": 1500.00,
  "currency": "USDT",
  "state": "ACTIVE",
  "trades": 0,
  "winRate": 0
}
```

Campos calculados (sobre los trades no eliminados de la cuenta):

- `netBalance`: `balance` + suma del P&L, redondeado a 2 decimales.
- `trades`: número de trades, abiertos y cerrados.
- `winRate`: porcentaje de trades no abiertos con P&L positivo, con 2 decimales; `0` si no hay ninguno cerrado.

Los errores usan el formato `{"message": "..."}` de `ApiExceptionHandler`.

## 5. Cuenta seleccionada en el frontend

`Frontend/src/api/accounts.ts` guarda el ID de la cuenta seleccionada en `localStorage` (`selected-account-id`) y emite `ACCOUNT_SELECTION_EVENT` al cambiarla. `Journal`, `Dashboard` y `OpenTrades` envían ese ID como `accountId` y recargan sus datos al recibir el evento. Si no hay selección o la guardada ya no existe, se selecciona la primera cuenta devuelta por `GET /api/accounts`.

Este valor es solo una preferencia de interfaz; el backend vuelve a comprobar en cada petición que la cuenta pertenece al usuario.

## 6. Pruebas

| Clase | Cobertura |
| --- | --- |
| `AccountServiceTest` | Alta con proveedor y etiqueta por defecto, rechazo sin proveedor, moneda `USDT` y asignación a cuentas heredadas sin cambiar `id` ni etiqueta. |
| `AccountProviderBackfillTest` | Backfill de etiquetas `SimpleFX` y `Bitget`. |
