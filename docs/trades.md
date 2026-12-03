# Trades: funcionamiento y API

## 1. Objetivo

La funcionalidad de trades permite registrar, consultar, editar, cerrar y eliminar lógicamente las operaciones de un usuario. Cada trade pertenece a una cuenta, y ningún usuario puede consultar ni modificar trades de otro.

La implementación está dividida entre:

- Backend Spring Boot: entidad, repositorio, servicio, DTOs y controller.
- Frontend React: cliente Axios, formulario de alta, diálogo de detalle y diálogo de cierre.

Documentos relacionados: [`accounts.md`](accounts.md) (cuentas y proveedores) y [`trade-import.md`](trade-import.md) (importación desde SimpleFX y Bitget).

## 2. Modelo de estado

Un trade nuevo siempre se crea con estado `OPEN`.

| Estado | Significado |
| --- | --- |
| `OPEN` | La posición sigue activa. Se mantiene en este estado después de un cierre parcial. |
| `CLOSE` | La cantidad restante se cerró completamente. Los trades importados se crean directamente en este estado. |
| `BREAKE_EVEN` | Reservado para una futura clasificación del resultado. Ningún flujo lo asigna hoy. |
| `STOP_PROFIT` | Reservado para una futura clasificación del resultado. Ningún flujo lo asigna hoy. |

El estado no se recibe en la creación ni en la edición. Solo el cierre completo lo cambia a `CLOSE`, y un trade que no está `OPEN` no se puede volver a cerrar.

## 3. Persistencia y seguridad

| Archivo | Responsabilidad |
| --- | --- |
| `Backend/src/main/java/com/portfolio/portfolio/entity/Trade.java` | Entidad JPA del trade. |
| `Backend/src/main/java/com/portfolio/portfolio/repository/TradeRepository.java` | Consultas filtradas por usuario/cuenta y borrado lógico. |
| `Backend/src/main/java/com/portfolio/portfolio/service/TradeService.java` | Validaciones y reglas de negocio. |
| `Backend/src/main/java/com/portfolio/portfolio/controller/TradeController.java` | API HTTP protegida por JWT. |
| `Frontend/src/api/trades.ts` | Cliente tipado de la API. |

El usuario se obtiene del principal autenticado, cuyo nombre es el correo incluido en el JWT. Las consultas filtran por `trade.account.user.id`, así que un trade de otro usuario responde `404` igual que uno inexistente.

**Regla de cuenta.** Todo trade nuevo debe pertenecer a una cuenta con un proveedor soportado (`SIMPLEFX` o `BITGET`):

- Con `accountId`: la cuenta debe ser del usuario, no estar eliminada y tener proveedor.
- Sin `accountId`: se usa la primera cuenta `ACTIVE` con proveedor, por fecha de creación. Si no hay ninguna, la API responde `400`; nunca crea cuentas automáticamente.
- Las cuentas heredadas sin proveedor conservan sus trades, pero no admiten trades nuevos hasta asignarles uno (ver [`accounts.md`](accounts.md#2-proveedor-y-etiqueta)).

Los errores devuelven `{"message": "..."}` mediante `ApiExceptionHandler`; el frontend lo lee con `apiErrorMessage`.

## 4. Endpoints

Todos requieren `Authorization: Bearer <token>`.

| Método y ruta | Respuesta | Descripción |
| --- | --- | --- |
| `GET /api/trades?accountId=…` | `200` | Trades no eliminados de la cuenta, del más reciente al más antiguo. |
| `GET /api/trades/open?accountId=…` | `200` | Solo los trades `OPEN` de la cuenta. |
| `GET /api/trades/{id}` | `200` | Un trade. |
| `POST /api/trades` | `201` + `Location` | Crea un trade `OPEN`. |
| `PUT /api/trades/{id}` | `200` | Edita el plan del trade. |
| `PATCH /api/trades/{id}/close` | `200` | Cierre completo o parcial. |
| `DELETE /api/trades/{id}` | `204` | Borrado lógico. |

### 4.1 Listar trades

```http
GET /api/trades?accountId=01JACCOUNT...
GET /api/trades/open?accountId=01JACCOUNT...
```

`accountId` es obligatorio. La cuenta debe pertenecer al usuario y no estar eliminada; si no, la respuesta es `404`. Los trades con cierre parcial siguen apareciendo en `/open` mientras conserven cantidad restante.

Cada elemento tiene esta forma:

```json
{
  "id": "01JTRADE...",
  "accountId": "01JACCOUNT...",
  "accountName": "SimpleFX main",
  "symbol": "EUR/USD",
  "market": "OTHER",
  "direction": "LONG",
  "entryPrice": 1.085400000,
  "stopLoss": 1.080000000,
  "takeProfit": 1.095000000,
  "exitPrice": null,
  "quantity": 1.5,
  "pnl": 0,
  "commission": null,
  "swap": null,
  "openAt": "2026-11-03T10:15:00",
  "closeAt": null,
  "status": "OPEN",
  "notes": ""
}
```

### 4.2 Crear un trade

```http
POST /api/trades
Content-Type: application/json
```

```json
{
  "accountId": "01JACCOUNT...",
  "symbol": "EUR/USD",
  "direction": "LONG",
  "entryPrice": 1.0854,
  "stopLoss": 1.08,
  "takeProfit": 1.095,
  "quantity": 1.5
}
```

| Campo | Regla |
| --- | --- |
| `symbol` | Obligatorio. Se normaliza a mayúsculas. |
| `direction` | Obligatorio: `LONG` o `SHORT`. |
| `entryPrice` | Obligatorio y no negativo. |
| `quantity` | Obligatorio y mayor que cero. |
| `stopLoss`, `takeProfit` | Opcionales. |
| `accountId` | Opcional; ver la regla de cuenta en [§3](#3-persistencia-y-seguridad). |
| `market` | Opcional; por defecto `OTHER`. |
| `notes` | Opcional; por defecto cadena vacía. |

Los precios se redondean a 9 decimales. El servicio establece `status=OPEN`, `openAt` y `createdAt` con la hora actual y `pnl=0`.

### 4.3 Editar parámetros

```http
PUT /api/trades/{id}
Content-Type: application/json
```

```json
{
  "symbol": "EUR/USD",
  "direction": "SHORT",
  "entryPrice": 1.087,
  "stopLoss": 1.09,
  "takeProfit": 1.075,
  "quantity": 1.25
}
```

Es una actualización parcial: solo cambian los campos enviados (`symbol`, `market`, `direction`, `entryPrice`, `stopLoss`, `takeProfit`, `quantity`, `notes`). Nunca modifica `status`, `exitPrice`, `closeAt` ni el P&L realizado.

En la interfaz se abre desde `Details` en `Journal` y `OpenTrades`.

### 4.4 Cerrar un trade

```http
PATCH /api/trades/{id}/close
Content-Type: application/json
```

```json
{
  "exitPrice": 1.0892,
  "quantity": 0.75,
  "pnl": 35.0,
  "moveStopLoss": true,
  "stopLoss": 1.0875
}
```

Reglas:

1. `exitPrice` y `quantity` son obligatorios.
2. `quantity` debe ser mayor que cero y no puede superar la cantidad restante (`400`).
3. El trade debe estar `OPEN`; si no, la respuesta es `409`.
4. Si `quantity` es menor que la cantidad restante, el cierre es **parcial**: la cantidad se reduce y el estado sigue `OPEN`.
5. Si `quantity` es igual a la cantidad restante, el cierre es **completo**: se establece `closeAt` y el estado pasa a `CLOSE`.
6. `pnl` es lo realizado en este cierre y se **suma** al P&L acumulado. Así se conserva el resultado de varios cierres parciales. Si se omite, cuenta como `0`.
7. `moveStopLoss=true` exige un `stopLoss` válido (no negativo); con `false` o sin el campo, el stop loss no cambia.
8. `exitPrice` guarda el precio del último cierre.

En la interfaz se abre desde `Close`, en un diálogo distinto al de edición.

### 4.5 Eliminar lógicamente

```http
DELETE /api/trades/{id}
```

No se borra la fila: el servicio asigna `deletedAt` con la fecha actual. Los listados, las búsquedas y los resúmenes de cuenta excluyen los registros con `deletedAt` distinto de `null`.

En la interfaz se inicia desde `Details` y requiere confirmación dentro del diálogo.

## 5. Flujo en frontend

`Journal`, `Dashboard` y `OpenTrades` muestran los datos de la cuenta seleccionada y recargan al cambiarla (ver [`accounts.md`](accounts.md#5-cuenta-seleccionada-en-el-frontend)).

- **Alta:** `NewTradeDialog` aparece en la cabecera de las tres pantallas y envía `POST /api/trades` con la cuenta seleccionada como `accountId`. Si falla, muestra un error genérico (no el `message` de la API). El campo de activo acepta `assetOptions` y `onAssetSearch` para una futura integración con datos de mercado; hoy es texto libre.

- **Journal** (`/journal`): consume `GET /api/trades`, muestra el historial y permite abrir los detalles de cualquier trade para editarlo o eliminarlo.
- **OpenTrades** (`/opentrades`): consume `GET /api/trades/open`. Cada fila ofrece `Close` (cierre completo o parcial) y `Details` (edición y eliminación).
- **Dashboard** (`/dashboard`): calcula gráficos y métricas solo con los trades de la cuenta seleccionada.

Después de crear, editar, cerrar o eliminar, la pantalla vuelve a consultar la API para mostrar el estado persistido.

## 6. Pruebas

Las pruebas unitarias están en `Backend/src/test/java/com/portfolio/portfolio/service/TradeServiceTest.java` y cubren:

- Creación con una cuenta con proveedor y selección de la primera cuenta activa con proveedor cuando no se indica `accountId`.
- Rechazo cuando no hay cuenta con proveedor o la cuenta es heredada sin proveedor.
- Listados limitados a la cuenta indicada, rechazo de cuentas ajenas o eliminadas y listas vacías.
- Cierre completo, cierre parcial con movimiento del stop loss y rechazo de cantidades superiores a la restante.
- Edición sin alterar el estado de cierre.
- Borrado lógico mediante `deletedAt`.

Ejecución:

```bash
docker compose --profile development exec -T backend mvn -Dtest=TradeServiceTest test
```

No hay todavía pruebas de controller para `TradeController`; [`TEST_BACKEND.md`](TEST_BACKEND.md#42-pruebas-de-controller) describe cómo añadirlas.
