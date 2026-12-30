#!/usr/bin/env bash
# Lanza 50 reservas simultaneas de la misma habitacion a traves del gateway.
# Uso: scripts/prueba-concurrencia.sh [url]
set -euo pipefail

export URL="${1:-http://localhost:8080}"
N=50
JSON='Content-Type: application/json'

EMAIL="prueba-$(date +%s)-$RANDOM@hotel.test"
CLAVE="clave-$RANDOM$RANDOM$RANDOM"
curl -sSf -o /dev/null -H "$JSON" "$URL/auth/registro" \
  -d "{\"nombre\":\"Prueba\",\"email\":\"$EMAIL\",\"password\":\"$CLAVE\"}"
TOKEN=$(curl -sSf -H "$JSON" "$URL/auth/login" -d "{\"email\":\"$EMAIL\",\"password\":\"$CLAVE\"}" |
  sed 's/.*"token":"\([^"]*\)".*/\1/')
export TOKEN

# Una noche al azar de los proximos anos, para poder repetir la prueba.
ANIO=$((10#$(date +%Y) + 1 + RANDOM % 50))
MES=$(printf '%02d' $((1 + RANDOM % 12)))
DIA=$((1 + RANDOM % 27))
ENTRADA="$ANIO-$MES-$(printf '%02d' $DIA)"
SALIDA="$ANIO-$MES-$(printf '%02d' $((DIA + 1)))"
HABITACION=$(curl -sSf "$URL/habitaciones/disponibles?entrada=$ENTRADA&salida=$SALIDA" |
  sed 's/^\[{"id":\([0-9]*\).*/\1/')
export CUERPO="{\"habitacionId\":$HABITACION,\"entrada\":\"$ENTRADA\",\"salida\":\"$SALIDA\"}"

RESULTADO=$(seq "$N" | xargs -P "$N" -I{} bash -c '
  curl -s -o /dev/null -w "%{http_code} %header{x-instancia}\n" "$URL/reservas" \
    -H "Content-Type: application/json" -H "Authorization: Bearer $TOKEN" -d "$CUERPO"' | tr -d '\r')

echo "Habitacion $HABITACION, del $ENTRADA al $SALIDA"
echo "Cantidad, codigo e instancia:"
sort <<<"$RESULTADO" | uniq -c

CREADAS=$(grep -c '^201 ' <<<"$RESULTADO" || true)
CONFLICTOS=$(grep -c '^409 ' <<<"$RESULTADO" || true)
INSTANCIAS=$(awk '{print $2}' <<<"$RESULTADO" | sort -u | wc -l)
if [[ $CREADAS -eq 1 && $CONFLICTOS -eq $((N - 1)) && $INSTANCIAS -eq 2 ]]; then
  echo "OK: 1 reserva creada y $CONFLICTOS conflictos, repartidos entre 2 instancias"
else
  echo "FALLO: $CREADAS creadas, $CONFLICTOS conflictos, $INSTANCIAS instancias" >&2
  exit 1
fi
