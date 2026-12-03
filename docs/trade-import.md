# Importación de trades: SimpleFX y Bitget

## 1. Objetivo

La importación incorpora a una cuenta existente del journal el historial de posiciones cerradas exportado por un broker o exchange.

Garantías principales:

- **Todo o nada por archivo:** si una fila no es válida, no se guarda ningún trade y la API devuelve los errores encontrados.
- **Mismo archivo, una sola vez:** volver a subir exactamente el mismo archivo a la misma cuenta no duplica trades (ver [§5](#5-archivos-repetidos)).
- **Sin conversión de moneda:** la moneda de la cuenta debe coincidir con la del P&L del proveedor.

| Archivo | Responsabilidad |
| --- | --- |
| `Backend/src/main/java/com/portfolio/portfolio/controller/TradeImportController.java` | Endpoint multipart protegido por JWT. |
| `Backend/src/main/java/com/portfolio/portfolio/service/tradeimport/TradeImportService.java` | Validaciones de cuenta y moneda, control de archivos repetidos y persistencia. |
| `Backend/src/main/java/com/portfolio/portfolio/service/tradeimport/TradeImportFileReader.java` | Lectura de CSV, XLS y XLSX. |
| `Backend/src/main/java/com/portfolio/portfolio/service/tradeimport/*TradeImportAdapter.java` | Mapeo de columnas por proveedor. |
| `Backend/src/main/java/com/portfolio/portfolio/service/tradeimport/TradeImportAdapterFactory.java` | Selección del adaptador según `AccountProvider`. |
| `Backend/src/main/java/com/portfolio/portfolio/entity/TradeImportBatch.java` | Registro de cada archivo importado (hash, nombre, proveedor, cantidad). |
| `Backend/src/main/java/com/portfolio/portfolio/entity/AccountProvider.java` | Identidad estable de los proveedores soportados. |
| `Frontend/src/api/trades.ts` | Cliente `importTrades`. |
| `Frontend/src/page/journal/Accounts.tsx` | Acción `Import trades` por cuenta. |

## 2. Proveedores y formatos

Cada cuenta debe tener un proveedor (`SIMPLEFX` o `BITGET`). El campo `broker` es solo una etiqueta visible y no determina el adaptador.

| Proveedor | Dónde se exporta | Moneda del P&L | Columnas obligatorias |
| --- | --- | --- | --- |
| SimpleFX | Sección **CLOSED** (historial de trades cerrados), en CSV, XLS o XLSX | `USD` | `Symbol`, `Side`, `Size`, `Open Time`, `Close Time`, `Open Price`, `Close price`, `Take Profit`, `Stop Loss`, `Profit (USD)` |
| Bitget | **Historial de posiciones** de Futures, en CSV o Excel | `USDT` | `Futures`, `Opening time`, `Average entry price`, `Average closing price`, `Closed amount`, `Closed value`, `Position PnL`, `Realized PnL`, `Fees`, `Opening fee`, `Closing fee`, `Closed time` |

Reglas comunes de lectura:

- **Cabeceras:** se comparan sin distinguir mayúsculas, espacios externos ni BOM. Cada columna debe tener cabecera y no se pueden repetir nombres. Las columnas adicionales se ignoran.
- **Fechas:** se aceptan ISO, `yyyy-MM-dd`, `yyyy/MM/dd`, `dd.MM.yyyy`, `dd/MM/yyyy` y fecha estadounidense con AM/PM; se permiten fracciones de segundo.
- **Números:** si un valor contiene punto y coma, el último separador es el decimal y el otro el de miles (`1.234,56` y `1,234.56` equivalen a `1234.56`). Varias comas sin punto son separadores de miles (`1,234,567`). Una sola coma es decimal (`1,5`, `0,123`, `1,2345`), **salvo** la forma `1,234` (1–3 dígitos, coma y exactamente 3 dígitos): puede ser `1234` o `1.234`, así que la fila se rechaza con un mensaje que pide escribir uno de los dos.
- **Excel:** solo se procesa la primera hoja. Las celdas numéricas se leen con su valor almacenado, no con el formato visible, de modo que un formato `#,##0` o `0.00` no añade separadores ni redondea.

### SimpleFX

- `Side` acepta `Buy`/`Long` y `Sell`/`Short`.
- `Size` se usa como cantidad.
- `Profit (USD)` se guarda como P&L realizado.
- `Take Profit` y `Stop Loss` deben existir como columnas, pero sus valores pueden estar vacíos.

### Bitget

- `Futures` debe incluir símbolo y dirección, por ejemplo `BTCUSDT Short·Cross`. Se acepta `·` o `•` entre la dirección y el modo de margen.
- Solo se admiten contratos liquidados en `USDT` cuyo símbolo termine en `USDT`.
- `Closed amount` se usa como cantidad.
- `Realized PnL` se guarda como P&L realizado y `Fees` como comisión.
- El export puede añadir la unidad al final del número: el activo base en `Closed amount` (por ejemplo, `0.0113BTC`) y `USDT` en precios, P&L y comisiones. La unidad debe coincidir con el símbolo o la moneda esperada.

## 3. Reglas de cuenta y moneda

1. La cuenta debe pertenecer al usuario autenticado y no estar eliminada.
2. La cuenta debe tener un proveedor soportado. Las cuentas heredadas sin proveedor deben editarlo primero; conservan su `id` y sus trades (ver [`accounts.md`](accounts.md)).
3. La moneda de la cuenta debe coincidir con la del proveedor: `USD` para SimpleFX y `USDT` para Bitget.
4. No se realiza conversión de moneda.

Las comprobaciones de cuenta y moneda se hacen **antes** de leer el archivo, así que un archivo nunca se procesa contra una cuenta incompatible.

## 4. Endpoint

```http
POST /api/accounts/{accountId}/trade-imports
Content-Type: multipart/form-data
Authorization: Bearer <token>
```

Campo multipart: `file`. Tamaño máximo: 10 MB (`spring.servlet.multipart.max-file-size`).

Respuesta `200`:

```json
{
  "accountId": "01JACCOUNT...",
  "provider": "SIMPLEFX",
  "importedCount": 42,
  "skipped": false,
  "importedAt": "2026-11-03T14:20:11.123"
}
```

| Campo | Significado |
| --- | --- |
| `importedCount` | Trades creados en esta importación o, si `skipped=true`, los creados cuando se importó el archivo por primera vez. |
| `skipped` | `true` si el archivo ya se había importado en esta cuenta y no se creó nada. |
| `importedAt` | Momento de la importación original. |

Cada trade importado se crea con:

- `status=CLOSE`, `openAt`/`closeAt` tomados del archivo y `createdAt` igual al momento de la importación.
- `market=OTHER` y `notes="Imported from <proveedor>"`.
- Precios, cantidad, P&L y comisión redondeados a 9 decimales.

La comisión de Bitget se persiste y se expone, junto con `swap`, en `GET /api/trades`.

## 5. Archivos repetidos

Antes de leer el contenido, el servicio calcula el SHA-256 del archivo y lo busca en `trade_import_batch` para esa cuenta:

- **Ya importado:** responde `200` con `skipped=true` y los datos de la importación original. No se crean trades.
- **Nuevo:** tras validar todas las filas, se registra el lote (hash, nombre de archivo, proveedor, cantidad) y se guardan los trades en la misma transacción.
- **Subidas simultáneas del mismo archivo:** la restricción única `uk_trade_import_batch_account_hash` (`account_id`, `file_hash`) hace que solo una gane; la otra responde `409` y no guarda nada.

La detección compara bytes exactos. Un export nuevo que se solape con uno anterior (por ejemplo, el historial de octubre y luego el de octubre y noviembre) es un archivo distinto y **sí** duplica los trades comunes. Ver [§9](#9-limitaciones-conocidas).

Subir el mismo archivo a otra cuenta es una importación independiente.

## 6. Errores

Todos los errores usan el formato `{"message": "..."}` de `ApiExceptionHandler`.

| HTTP | Caso |
| --- | --- |
| `400` | Archivo vacío, extensión no soportada, archivo ilegible o sin filas de trades. |
| `400` | Columnas faltantes (el mensaje las enumera) o cabeceras duplicadas. |
| `400` | Cuenta sin proveedor o con moneda distinta a la del proveedor. |
| `400` | Fila sin símbolo, dirección, precio, cantidad o fecha válidos; cierre anterior a la apertura; cantidad o precio no positivos; número ambiguo como `1,234`. |
| `404` | La cuenta no existe, está eliminada o pertenece a otro usuario. |
| `409` | El mismo archivo se estaba importando a la vez en la misma cuenta. |
| `413` | El archivo supera 10 MB. |

Cuando hay errores de fila, el mensaje empieza por `Import aborted; no trades were saved.`, lista como máximo 20 errores y resume cuántos quedan.

## 7. Flujo en frontend

En `Accounts`, cada cuenta con proveedor muestra `Import trades`. Al pulsarlo se selecciona esa cuenta antes de abrir el selector de archivos; si se cancela, la cuenta queda seleccionada. El archivo se envía con `FormData` y `withCredentials`. Al terminar se recarga el resumen de cuentas (balance neto, número de trades y win rate). Si la respuesta trae `skipped=true`, se informa de que el archivo ya se había importado (con la fecha original) y de que no se añadió ningún trade. Si falla, se muestra el `message` de la API.

Las cuentas sin proveedor muestran `Assign a provider to import` y la acción queda deshabilitada.

La pantalla incluye una ayuda breve que indica de qué sección de cada proveedor descargar el archivo.

## 8. Pruebas

| Archivo | Cobertura |
| --- | --- |
| `TradeImportAdapterTest` | Mapeo de SimpleFX y Bitget, dirección, P&L y selección de adaptador por proveedor. |
| `TradeImportFileReaderTest` | CSV con BOM y cabeceras sin distinguir mayúsculas, XLSX, números de Excel leídos sin el formato visible, cabeceras duplicadas y filas inconsistentes. |
| `TradeImportValuesTest` | Separadores decimales y de miles, y rechazo de la forma ambigua `1,234`. |
| `TradeImportServiceTest` | Persistencia, CSV de Bitget con unidades, atomicidad y moneda incorrecta. |
| `AccountServiceTest` | Alta con proveedor, `USDT` y asignación a cuentas heredadas. |
| `AccountProviderBackfillTest` | Backfill de etiquetas conocidas. |
| `ApiExceptionHandlerTest` | Formato `{"message": ...}` y códigos HTTP. |

Ejecución (desde la raíz, con el perfil de desarrollo levantado):

```bash
docker compose --profile development exec -T backend mvn -Dtest='TradeImport*Test' test
```

## 9. Limitaciones conocidas

- **Duplicados parciales:** no se guardan identificadores externos del broker, así que no hay deduplicación por trade. Solo se evita reimportar un archivo idéntico.
- **Sin pruebas del flujo de repetidos:** `skipped=true` y el `409` por concurrencia no tienen tests todavía.
- **Proxy de despliegue:** Nginx (`Frontend/nginx.conf`) acepta hasta 11 MB en `/api/`. Cualquier otro proxy que se ponga delante del backend necesita un límite de al menos 10 MB más el overhead multipart.
- Solo se procesa la primera hoja de un libro Excel.
- Solo se importan posiciones cerradas; no se reconstruyen trades abiertos.
- El mercado se guarda como `OTHER` porque las exportaciones no ofrecen un identificador de mercado homogéneo.

## 10. Añadir un proveedor

1. Añadir el valor a `AccountProvider` con su nombre visible.
2. Crear un `@Component` que implemente `TradeImportAdapter` (`provider()`, `pnlCurrency()`, `requiredHeaders()`, `parse(row)`).
3. Añadir pruebas en `TradeImportAdapterTest` con un export real anonimizado.
4. Si el proveedor debe aceptarse para trades manuales, revisar `TradeService.requireProvider`.
5. Actualizar este documento, [`GLOSSARY.md`](../GLOSSARY.md) y la ayuda de importación de `Accounts.tsx`.
