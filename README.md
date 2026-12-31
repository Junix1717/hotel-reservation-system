# Reservas de hotel sin doble venta

API de reservas que nunca vende la misma habitación dos veces, aunque Ana, Luis y Sofía la pidan
a la vez y sus solicitudes lleguen a instancias distintas.

Java 21 · Spring Boot 4 · PostgreSQL 17 · Flyway · Testcontainers · React · nginx · Prometheus

## La prueba

50 solicitudes simultáneas piden la misma habitación y las mismas fechas. Quitando cada defensa
se ve qué aporta:

| Bloqueo | Restricción | Reservas creadas | Qué ocurre |
|:---:|:---:|:---:|---|
| Sí | Sí | **1** | 49 respuestas `409`; la restricción no llega a actuar |
| No | Sí | **1** | PostgreSQL frena 9 reservas que ya habían pasado la comprobación |
| No | No | **10** | La misma habitación se vende 10 veces |

Las cifras de las dos últimas filas son de una ejecución concreta y varían de una a otra. El límite
de 10 coincide con el tamaño del pool de conexiones: son las transacciones que caben a la vez.

La prueba se ejecuta en tres entornos:

- **Una instancia:** [`ReservasApiTest`](src/test/java/com/hotel/reservas/ReservasApiTest.java)
- **Dos instancias:** [`DosInstanciasTest`](src/test/java/com/hotel/reservas/DosInstanciasTest.java)
- **Dos contenedores detrás del gateway:** [`prueba-concurrencia.sh`](scripts/prueba-concurrencia.sh)

Usan PostgreSQL real porque H2 no reproduce igual los bloqueos ni admite la restricción `EXCLUDE`.

## Cómo funciona

```mermaid
sequenceDiagram
    participant Ana
    participant Luis
    participant BD as PostgreSQL
    Ana->>BD: Bloquea la habitación
    Luis->>BD: Bloquea la habitación (espera)
    Ana->>BD: ¿Hay cruces? No. Guarda y confirma
    BD-->>Ana: 201 Created
    BD-->>Luis: Obtiene el bloqueo
    Luis->>BD: ¿Hay cruces? Sí
    BD-->>Luis: 409 Conflict
```

1. **Bloqueo.** La transacción bloquea la fila de la habitación con `@Lock(PESSIMISTIC_WRITE)` y solo
   entonces busca cruces. Se bloquea la habitación porque la reserva aún no existe: no habría fila que
   bloquear. El bloqueo vive en la base de datos, así que sirve igual para una instancia que para varias.
2. **Restricción.** Si algún código se saltara el bloqueo, PostgreSQL rechazaría la segunda reserva:

   ```sql
   EXCLUDE USING gist (
       habitacion_id WITH =,
       daterange(entrada, salida) WITH &&
   ) WHERE (estado IN ('PENDIENTE', 'CONFIRMADA'))
   ```

El rango no incluye el día de salida, así que otra persona puede entrar ese mismo día.

La métrica `reservas_rechazadas_total{motivo="restriccion"}` debería ser siempre 0. Si sube, algo se
está saltando el bloqueo.

## Pagos simulados

Reservar retiene la habitación 5 minutos (`PAGO_PLAZO`) mientras se paga. No se mueve dinero ni se pide
tarjeta: quien prueba la demo elige si el pago se aprueba o se rechaza.

```mermaid
stateDiagram-v2
    [*] --> PENDIENTE: reservar
    PENDIENTE --> CONFIRMADA: pago aprobado
    PENDIENTE --> RECHAZADA: pago rechazado
    PENDIENTE --> VENCIDA: plazo agotado
    PENDIENTE --> CANCELADA: cancelar
    CONFIRMADA --> CANCELADA: cancelar y reembolsar
```

Solo `PENDIENTE` y `CONFIRMADA` ocupan la habitación. El caso difícil es que Ana pague justo cuando vence
su plazo y Luis intente quedarse la habitación desde otra instancia:

- **Una fila, un turno.** Pagar, cancelar y vencer bloquean la fila de la reserva, así que solo una de esas
  operaciones la cambia a la vez.
- **Un solo reloj.** El plazo se compara con `clock_timestamp()` de PostgreSQL, no con la hora de cada
  instancia.
- **Sin depender de una tarea.** Quien reserva libera antes las retenciones caducadas. La limpieza
  periódica solo actualiza lo que se ve en los listados.
- **Segunda defensa.** Un índice único impide cobrar dos veces la misma reserva.

`DosInstanciasTest` repite esa carrera 40 veces y comprueba que la habitación acaba siendo de uno solo y que
no se cobra a quien la pierde. Sin el bloqueo, la prueba falla.

El cobro simulado es inmediato y cabe en la transacción. Con una pasarela real, la llamada tendría que ir
fuera, con una clave de idempotencia y un reembolso si el plazo venciera entretanto.

## Ponerlo en marcha

Necesitas Docker. Copia `.env.example` como `.env`, rellena los valores y ejecuta:

```bash
docker compose up -d --build --wait
bash scripts/prueba-concurrencia.sh
```

- Documentación interactiva (Swagger): <http://localhost:8080/swagger-ui/index.html>
- Web: <http://localhost:8080>
- Prometheus: <http://localhost:9090>

La cabecera `X-Instancia` de cada respuesta indica qué instancia la atendió.

Para ejecutar las pruebas necesitas Java 21 y Docker:

```bash
./mvnw test
```

## Web

La web, en [`web/`](web), permite buscar habitaciones, crear una cuenta, reservar, pagar y cancelar. Si otra
persona se adelanta, lo explica y muestra las habitaciones que siguen libres. nginx la sirve desde el
mismo origen que la API.

Para modificarla con recarga automática necesitas Node 24 y el sistema en marcha:

```bash
cd web
npm install
npm run dev
```

Sus pruebas se ejecutan con `npm test`.

## API

Puedes probarla desde el navegador con Swagger: crea una cuenta, inicia sesión, pulsa **Authorize** y
pega el token.

| Método y ruta | Acceso | Qué hace |
|---|---|---|
| `POST /auth/registro` | Público | Crea una cuenta `CLIENTE` |
| `POST /auth/login` | Público | Devuelve un token JWT |
| `GET /habitaciones/disponibles?entrada=&salida=&capacidad=` | Público | Busca habitaciones libres |
| `POST /habitaciones` | `ADMIN` | Da de alta una habitación |
| `POST /reservas` | Con sesión | Retiene la habitación: `201`, o `409` si está ocupada |
| `POST /reservas/{id}/pagar` | Con sesión | Paga (simulado): `200`, `402` si se rechaza o `409` fuera de plazo |
| `GET /reservas?page=&size=` | Con sesión | Lista las propias; `ADMIN` ve todas |
| `GET /reservas/{id}` | Con sesión | Consulta una reserva |
| `POST /reservas/{id}/cancelar` | Con sesión | Cancela, libera las fechas y reembolsa |

Una reserva ajena responde `404`, igual que una inexistente. Los errores usan `application/problem+json`.

```bash
API=http://localhost:8080
curl -H 'Content-Type: application/json' $API/auth/registro \
  -d '{"nombre":"Ana","email":"ana@example.com","password":"una-clave-larga"}'
TOKEN=$(curl -s -H 'Content-Type: application/json' $API/auth/login \
  -d '{"email":"ana@example.com","password":"una-clave-larga"}' | jq -r .token)
curl -i -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' $API/reservas \
  -d '{"habitacionId":1,"entrada":"2030-07-01","salida":"2030-07-04"}'
```

El primer `ADMIN` se crea al arrancar con `ADMIN_EMAIL` y `ADMIN_PASSWORD`.

## Fuera del MVP

Pagos reales y correos. Las habitaciones nuevas se dan de alta desde la API, no desde la web.
