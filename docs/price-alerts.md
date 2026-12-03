# Alertas de precio

## 1. Objetivo

Las alertas de precio vigilan un nivel de un instrumento y notifican al usuario cuando el precio lo alcanza. Se gestionan desde la pestaña **Price alerts** de `Tools` (`/tools`). Los precios salen de la API pública de Bitget y las notificaciones llegan por Server-Sent Events (SSE).

| Archivo | Responsabilidad |
| --- | --- |
| `Backend/src/main/java/com/portfolio/portfolio/entity/PriceAlert.java` | Entidad JPA (`price_alert`). |
| `Backend/src/main/java/com/portfolio/portfolio/service/PriceAlertService.java` | Validación, evaluación de precios y emisión SSE. |
| `Backend/src/main/java/com/portfolio/portfolio/service/PriceAlertMarketPoller.java` | Tarea programada que pide precios a Bitget para las alertas activas. |
| `Backend/src/main/java/com/portfolio/portfolio/service/marketdata/BitgetMarketDataClient.java` | Cliente HTTP del ticker público de Bitget. |
| `Backend/src/main/java/com/portfolio/portfolio/controller/PriceAlertController.java` | API HTTP y stream protegidos por JWT. |
| `Frontend/src/api/alerts.ts` | Cliente CRUD y lector del stream. |
| `Frontend/src/page/journal/Tools.tsx` | Tabla, diálogo de alta/edición y detalle. |

## 2. Modelo

| Campo | Regla |
| --- | --- |
| `instrument` | Obligatorio. Se normaliza con `trim()` y mayúsculas. |
| `direction` | `ABOVE` (precio ≥ objetivo) o `BELOW` (precio ≤ objetivo). |
| `target` | Obligatorio y mayor que cero. Se redondea a 5 decimales. |
| `currentPrice` | Último precio evaluado, redondeado a 5 decimales; `null` hasta recibir uno. |
| `status` | `ACTIVE`, `PAUSED` o `TRIGGERED`. |
| `triggeredAt` | Momento en que se alcanzó el objetivo. |

Ciclo de vida:

1. Una alerta nueva empieza `ACTIVE`.
2. Cada precio del mismo instrumento actualiza `currentPrice`. Si se cumple la condición, la alerta pasa a `TRIGGERED`, guarda `triggeredAt` y se emite un evento.
3. Una alerta `TRIGGERED` ya no se evalúa. Editarla la devuelve a `ACTIVE`.

`PAUSED` existe en el modelo y en el frontend, pero hoy ningún endpoint lo asigna.

## 3. Fuente de precios: Bitget

`PriceAlertMarketPoller` se ejecuta cada 15 segundos (la primera vez, 15 segundos después del arranque):

1. Lee los instrumentos distintos de todas las alertas `ACTIVE`, de cualquier usuario.
2. Convierte cada instrumento en símbolo de futuros perpetuos USDT de Bitget quitando separadores: `BTC/USDT`, `btc-usdt` y `BTCUSDT` pasan a `BTCUSDT`. Los instrumentos que no terminan en `USDT` (por ejemplo `EUR/USD`) se ignoran y no generan peticiones.
3. Pide el último precio (`lastPr`) de cada símbolo, una sola vez por ciclo, a `GET https://api.bitget.com/api/v2/mix/market/ticker?symbol=<símbolo>&productType=USDT-FUTURES`. No hace falta API key.
4. Evalúa con ese precio todas las alertas activas del instrumento.

Las peticiones HTTP se hacen fuera de transacciones de base de datos y tienen un timeout de 5 segundos. Si Bitget responde `400` (símbolo no listado), esa alerta se queda sin precio. Si no responde, devuelve un error de servidor o limita la tasa, el ciclo se salta, se registra un `WARN` y se reintenta en el siguiente.

| Variable | Por defecto | Uso |
| --- | --- | --- |
| `ALERTS_MARKET_DATA_ENABLED` | `true` | `false` desactiva el poller, por ejemplo para trabajar sin conexión. |
| `ALERTS_POLL_INTERVAL_MS` | `15000` | Intervalo entre ciclos y retraso inicial. |

## 4. Endpoints

Todos requieren `Authorization: Bearer <token>` y solo operan sobre alertas del usuario autenticado; una alerta ajena responde `404`.

| Método y ruta | Respuesta | Descripción |
| --- | --- | --- |
| `GET /api/alerts` | `200` | Alertas del usuario, de la más reciente a la más antigua. |
| `POST /api/alerts` | `201` + `Location` | Crea una alerta. |
| `PUT /api/alerts/{id}` | `200` | Reemplaza `instrument`, `direction` y `target` (los tres son obligatorios). |
| `DELETE /api/alerts/{id}` | `204` | Borrado **físico**. |
| `POST /api/alerts/quote` | `202` | Publica un precio manual y evalúa las alertas activas de ese instrumento **del usuario que lo publica**. |
| `GET /api/alerts/stream` | `text/event-stream` | Stream de notificaciones. |

Alta o edición:

```json
{ "instrument": "BTC/USDT", "direction": "ABOVE", "target": 100000 }
```

Precio manual (útil para probar o para instrumentos sin precio de Bitget):

```json
{ "instrument": "EUR/USD", "price": 1.0912 }
```

`price` debe ser mayor que cero.

Los errores usan el formato `{"message": "..."}` de `ApiExceptionHandler`.

## 5. Stream SSE

`GET /api/alerts/stream` mantiene la conexión abierta sin timeout y emite:

| Evento | Datos |
| --- | --- |
| `connected` | `{"connected": true}` al suscribirse. |
| `price-alert-triggered` | La alerta disparada, con la misma forma que `GET /api/alerts`. |

`EventSource` no permite enviar la cabecera `Authorization`, así que `streamAlerts` usa `fetch` con el access token y lee el cuerpo manualmente. El token solo se valida al abrir la conexión. Al desmontar `Tools`, un `AbortSignal` cierra el stream.

En el perfil `production`, Nginx desactiva el buffering en `/api/` y permite lecturas de hasta 1 hora (`proxy_read_timeout 1h`); el stream se corta pasado ese tiempo sin eventos.

## 6. Pruebas

| Clase | Cobertura |
| --- | --- |
| `BitgetMarketDataClientTest` | Lectura de `lastPr` con una respuesta real de Bitget, símbolo no listado (`400`) y conversión de instrumentos a símbolos. |
| `PriceAlertServiceTest` | Evaluación de alertas activas de varios usuarios con precios de mercado e instrumentos activos distintos. |
| `PriceAlertMarketPollerTest` | Una petición por símbolo, sin peticiones para forex, y ciclo saltado si Bitget no responde. |

`PriceAlertController` y el stream SSE todavía no tienen pruebas.

## 7. Limitaciones conocidas

- **Solo cripto.** Bitget solo cubre futuros perpetuos USDT. Los pares forex de SimpleFX no tienen precio automático; para ellos haría falta un proveedor con API key.
- **Precio del perpetuo.** Se usa el último precio del contrato perpetuo, que puede diferir ligeramente del spot o del precio de otro broker.
- **5 decimales.** `target` y `currentPrice` se guardan con 5 decimales, lo que no basta para monedas de precio muy bajo (por ejemplo `0.00001234` se guarda como `0.00001`).
- **Columna `Current` estática.** El stream solo envía alertas disparadas, así que `Tools` muestra `currentPrice` tal como estaba al abrir la pantalla.
- **Estado en memoria.** Las suscripciones SSE viven en la instancia del backend, y cada instancia ejecutaría su propio poller. Con varias instancias, una alerta disparada en una no notifica a los clientes conectados a otra. Esto choca con la regla de procesos sin estado de [`AGENTS.md`](../AGENTS.md); antes de escalar horizontalmente hace falta mensajería compartida y un único poller.
- **Sin reconexión.** Si el stream se corta, `Tools` muestra `Price alert stream disconnected.` y no reintenta hasta volver a abrir la pantalla.
