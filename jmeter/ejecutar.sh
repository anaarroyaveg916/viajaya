#!/usr/bin/env bash
# =============================================================================
# Ejecuta los planes JMeter de ViajaYa en modo consola. Primero corre siempre
# planes/00_datos_de_prueba.jmx, que crea o restablece los datos de prueba en la
# base. Por cada plan genera el reporte HTML y errores.xml; al final resume las
# aserciones fallidas de todos los planes en
# resultados/<perfil>/resumen.txt. Termina con código 1 si algún plan supera
# UMBRAL_ERRORES_PCT de peticiones fallidas (0 por defecto).
#
# No hay que instalar JMeter: el script descarga Apache JMeter 5.6.3 y el driver
# JDBC de MySQL la primera vez (verifica sus sumas SHA) y los guarda en
# jmeter/.herramientas para las siguientes ejecuciones.
#
# Variables: PLAN, PERFIL (humo|carga|estres), JMETER_HOST, JMETER_PORT
#            (o JMETER_PUERTO), JMETER_BD_URL, JMETER_BD_CLAVE,
#            UMBRAL_ERRORES_PCT, ESPERA_API_SEG (60), JMETER_BIN y JDBC_JAR,
#            HERRAMIENTAS_DIR (dónde guardar las descargas).
# Propiedades JMeter (clase 28 nov): -Jhost / -Jport → ${__P(host|port,...)}.
# =============================================================================
set -euo pipefail

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PERFIL="${PERFIL:-carga}"
UMBRAL_ERRORES_PCT="${UMBRAL_ERRORES_PCT:-0}"
PERFIL_ARCHIVO="$DIR/perfiles/$PERFIL.properties"
DATOS="$DIR/planes/00_datos_de_prueba.jmx"
API="${JMETER_HOST:-localhost}:${JMETER_PORT:-${JMETER_PUERTO:-8080}}"
ESPERA_API_SEG="${ESPERA_API_SEG:-60}"
HERRAMIENTAS_DIR="${HERRAMIENTAS_DIR:-$DIR/.herramientas}"

# Versiones fijas para que todos (y CI) ejecuten exactamente lo mismo.
JMETER_VERSION="5.6.3"
# SHA-512 publicado por Apache en apache-jmeter-5.6.3.tgz.sha512
JMETER_SHA512="5978a1a35edb5a7d428e270564ff49d2b1b257a65e17a759d259a9283fc17093e522fe46f474a043864aea6910683486340706d745fcdf3db1505fd71e689083"
MYSQL_JDBC_VERSION="9.7.0"
# SHA-256 del jar de Maven Central (su SHA-1 coincide con el .sha1 publicado allí)
MYSQL_JDBC_SHA256="0353648eaa1c91e0f4020c959abf756bc866ffd583df22ae6b6f6e0cbd43eb44"

if [[ ! -f "$PERFIL_ARCHIVO" ]]; then
    echo "Perfil desconocido: $PERFIL (usa humo, carga o estres)" >&2
    exit 2
fi
for comando in curl tar java; do
    if ! command -v "$comando" >/dev/null 2>&1; then
        echo "Falta '$comando': el script lo necesita para descargar y ejecutar JMeter." >&2
        exit 2
    fi
done

# Comprueba la suma SHA de un archivo descargado: verificar_sha <algoritmo 256|512> <suma> <archivo>
verificar_sha() {
    local calculada
    if command -v "sha$1sum" >/dev/null 2>&1; then
        calculada="$("sha$1sum" "$3" | cut -d' ' -f1)"
    else
        calculada="$(shasum -a "$1" "$3" | cut -d' ' -f1)"
    fi
    if [[ "$calculada" != "$2" ]]; then
        echo "La suma SHA-$1 de $(basename "$3") no coincide: la descarga está dañada o no es la esperada." >&2
        rm -f -- "$3"
        exit 2
    fi
}

# Descarga a un archivo temporal y solo lo deja en su sitio si la suma coincide.
descargar() {  # descargar <algoritmo> <suma> <destino> <url> [url alternativa]
    local algoritmo="$1" suma="$2" destino="$3"
    shift 3
    local temporal="$destino.descarga"
    for url in "$@"; do
        if curl -fsSL --retry 3 --connect-timeout 20 -o "$temporal" "$url"; then
            verificar_sha "$algoritmo" "$suma" "$temporal"
            mv -f -- "$temporal" "$destino"
            return 0
        fi
    done
    rm -f -- "$temporal"
    echo "No se pudo descargar $(basename "$destino") desde: $*" >&2
    exit 2
}

# Apache JMeter: el indicado en JMETER_BIN o la versión fija, descargada una sola vez.
if [[ -n "${JMETER_BIN:-}" ]]; then
    JMETER="$JMETER_BIN"
else
    JMETER_HOME="$HERRAMIENTAS_DIR/apache-jmeter-$JMETER_VERSION"
    JMETER="$JMETER_HOME/bin/jmeter"
    if [[ ! -x "$JMETER" ]]; then
        echo "== Descargando Apache JMeter $JMETER_VERSION en ${HERRAMIENTAS_DIR#"$DIR"/} (solo la primera vez)"
        mkdir -p "$HERRAMIENTAS_DIR"
        archivo="apache-jmeter-$JMETER_VERSION.tgz"
        descargar 512 "$JMETER_SHA512" "$HERRAMIENTAS_DIR/$archivo" \
            "https://dlcdn.apache.org/jmeter/binaries/$archivo" \
            "https://archive.apache.org/dist/jmeter/binaries/$archivo"
        # Se descomprime aparte y se mueve al final: una extracción a medias no queda como válida.
        rm -rf -- "$HERRAMIENTAS_DIR/extraccion" "$JMETER_HOME"
        mkdir -p "$HERRAMIENTAS_DIR/extraccion"
        tar -xzf "$HERRAMIENTAS_DIR/$archivo" -C "$HERRAMIENTAS_DIR/extraccion"
        mv -- "$HERRAMIENTAS_DIR/extraccion/apache-jmeter-$JMETER_VERSION" "$JMETER_HOME"
        rm -rf -- "$HERRAMIENTAS_DIR/extraccion" "$HERRAMIENTAS_DIR/$archivo"
    fi
fi

# Driver JDBC de MySQL (el plan de datos y algunas verificaciones usan la base):
# el indicado en JDBC_JAR o la versión fija, descargada una sola vez.
if [[ -z "${JDBC_JAR:-}" ]]; then
    JDBC_JAR="$HERRAMIENTAS_DIR/mysql-connector-j-$MYSQL_JDBC_VERSION.jar"
    if [[ ! -f "$JDBC_JAR" ]]; then
        echo "== Descargando el driver JDBC de MySQL $MYSQL_JDBC_VERSION (solo la primera vez)"
        mkdir -p "$HERRAMIENTAS_DIR"
        descargar 256 "$MYSQL_JDBC_SHA256" "$JDBC_JAR" \
            "https://repo1.maven.org/maven2/com/mysql/mysql-connector-j/$MYSQL_JDBC_VERSION/mysql-connector-j-$MYSQL_JDBC_VERSION.jar"
    fi
fi

# La API puede estar arrancando (por ejemplo en CI): se espera hasta ESPERA_API_SEG segundos.
if ! curl -fs -o /dev/null --max-time 5 "http://$API/api/vuelos"; then
    echo "== Esperando a que la API responda en http://$API/api/vuelos (hasta $ESPERA_API_SEG s)"
    limite=$((SECONDS + ESPERA_API_SEG))
    until curl -fs -o /dev/null --max-time 5 "http://$API/api/vuelos"; do
        if (( SECONDS >= limite )); then
            echo "La API no responde en http://$API/api/vuelos. Levántala antes de ejecutar las pruebas" >&2
            echo "(por ejemplo: cd viajaya && ./mvnw spring-boot:run)." >&2
            exit 2
        fi
        sleep 2
    done
fi

# Planes: un archivo concreto, los que empiezan por $PLAN, o todos.
PLANES=()
if [[ -n "${PLAN:-}" && -f "$PLAN" ]]; then
    PLANES=("$(cd "$(dirname "$PLAN")" && pwd)/$(basename "$PLAN")")
else
    while IFS= read -r archivo; do PLANES+=("$archivo"); done \
        < <(ls -1 "$DIR"/planes/"${PLAN:-}"*.jmx 2>/dev/null | sort -V)
fi
if [[ ${#PLANES[@]} -eq 0 ]]; then
    echo "No hay planes en $DIR/planes que empiecen por: ${PLAN:-}" >&2
    exit 2
fi
# El plan de datos va siempre primero: los demás planes dependen de esos datos.
RESTO=()
for archivo in "${PLANES[@]}"; do
    if [[ ! "$archivo" -ef "$DATOS" ]]; then RESTO+=("$archivo"); fi
done
PLANES=("$DATOS" ${RESTO[@]+"${RESTO[@]}"})

COMUNES=(-n -q "$DIR/config/viajaya.properties" -q "$PERFIL_ARCHIVO" "-Juser.classpath=$JDBC_JAR")
if [[ -n "${JMETER_HOST:-}" ]]; then COMUNES+=("-Jhost=$JMETER_HOST"); fi
# -Jport alinea con ${__P(port,8080)} (clase 28 nov). Se acepta JMETER_PUERTO o JMETER_PORT.
if [[ -n "${JMETER_PORT:-${JMETER_PUERTO:-}}" ]]; then COMUNES+=("-Jport=${JMETER_PORT:-$JMETER_PUERTO}"); fi
if [[ -n "${JMETER_BD_URL:-}" ]]; then COMUNES+=("-Jbd.url=$JMETER_BD_URL"); fi
if [[ -n "${JMETER_BD_CLAVE:-}" ]]; then COMUNES+=("-Jbd.clave=$JMETER_BD_CLAVE"); fi

RESULTADOS="$DIR/resultados/$PERFIL"
RESUMEN="$RESULTADOS/resumen.txt"
mkdir -p "$RESULTADOS"

# Tabla por petición a partir de statistics.json (necesita jq).
tabla_por_peticion() {
    jq -r '
      def izq(n): tostring | if length < n then . + " " * (n - length) else .[0:n] end;
      def der(n): tostring | if length < n then " " * (n - length) + . else . end;
      def fila: "   \(.transaction | izq(74)) \(.sampleCount | der(7)) \(.errorPct * 100 | round / 100 | der(7)) \(.meanResTime | round | der(8)) \(.pct2ResTime | round | der(7))";
      "   \("Petición" | izq(74)) \("Total" | der(7)) \("% error" | der(7)) \("Media ms" | der(8)) \("P95 ms" | der(7))",
      (to_entries | map(select(.key != "Total")) | sort_by(.key)[] | .value | fila),
      (.Total | fila)' "$1"
}

# Totales "muestras errores %error" del bloque Total de statistics.json.
totales() {
    if command -v jq >/dev/null 2>&1; then
        jq -r '.Total | "\(.sampleCount) \(.errorCount) \(.errorPct)"' "$1"
    else
        awk -F: '
          /"Total"/ { total = 1 }
          total && /"sampleCount"/ { gsub(/[ ,]/, "", $2); muestras = $2 }
          total && /"errorCount"/  { gsub(/[ ,]/, "", $2); errores = $2 }
          total && /"errorPct"/    { gsub(/[ ,]/, "", $2); print muestras, errores, $2; exit }' "$1"
    fi
}

# Aserciones fallidas agrupadas por petición, código HTTP y aserción, con un mensaje de ejemplo.
aserciones_fallidas() {
    awk '
      /<(httpSample|sample) / { match($0, / lb="[^"]*"/); etiqueta = substr($0, RSTART + 5, RLENGTH - 6)
                                match($0, / rc="[^"]*"/); codigo = substr($0, RSTART + 5, RLENGTH - 6)
                                match($0, / rm="[^"]*"/); motivo = substr($0, RSTART + 5, RLENGTH - 6) }
      /<assertionResult>/      { nombre = ""; fallo = 0; mensaje = "" }
      /<name>/                 { nombre = $0; gsub(/.*<name>|<\/name>.*/, "", nombre) }
      /<(failure|error)>true</ { fallo = 1 }
      /<failureMessage>/       { mensaje = $0; gsub(/.*<failureMessage>|<\/failureMessage>.*/, "", mensaje) }
      /<\/assertionResult>/    { if (fallo) { clave = etiqueta " [HTTP " codigo "] " nombre
                                              veces[clave]++; if (!(clave in ejemplo)) ejemplo[clave] = mensaje } }
      /<\/(httpSample|sample)>/ { if (codigo !~ /^[0-9]+$/ && motivo != "" && !(etiqueta in sinRespuesta)) sinRespuesta[etiqueta] = motivo }
      END { for (c in veces) printf "%6d  %s -> %s\n", veces[c], c, ejemplo[c]
            for (e in sinRespuesta) printf "%6s  %s -> %s\n", "error", e, sinRespuesta[e] }
    ' "$1" | sed -e 's/&apos;/'"'"'/g' -e 's/&quot;/"/g' -e 's/&lt;/</g' -e 's/&gt;/>/g' -e 's/&#xa;/ /g' -e 's/&amp;/\&/g' \
      | sort -k2
}

{
    echo "ViajaYa · pruebas JMeter · perfil $PERFIL · $(date '+%Y-%m-%d %H:%M')"
    echo "API: $API"
} > "$RESUMEN"

FILAS=()
FALLO=0
for PLAN_JMX in "${PLANES[@]}"; do
    NOMBRE="$(basename "$PLAN_JMX" .jmx)"
    SALIDA="$RESULTADOS/$NOMBRE"
    # Se borra a mano la ejecución anterior en vez de usar "jmeter -f": con Java 24+
    # y JMeter 5.6.3, -f intenta borrar el directorio actual por cada listener del
    # plan que no tiene archivo de salida.
    rm -rf -- "$SALIDA/reporte" "$SALIDA/resultados.jtl" "$SALIDA/errores.xml"
    mkdir -p "$SALIDA"

    echo
    echo "== $NOMBRE · perfil $PERFIL · API $API"
    { "$JMETER" -t "$PLAN_JMX" "${COMUNES[@]}" -l "$SALIDA/resultados.jtl" -j "$SALIDA/jmeter.log" \
        -Jerrores.archivo="$SALIDA/errores.xml" -e -o "$SALIDA/reporte" "$@" 2>&1 || true; } \
        | tee "$SALIDA/consola.txt" | grep --line-buffered -E "^summary [+=]" || true

    ESTADISTICAS="$SALIDA/reporte/statistics.json"
    if [[ ! -f "$ESTADISTICAS" ]]; then
        echo "   No se generó el reporte. Revisa $SALIDA/jmeter.log" >&2
        FILAS+=("$NOMBRE|-|-|-|SIN REPORTE")
        FALLO=1
        if [[ "$PLAN_JMX" -ef "$DATOS" ]]; then break; fi
        continue
    fi
    if command -v jq >/dev/null 2>&1; then
        tabla_por_peticion "$ESTADISTICAS"
    fi
    read -r MUESTRAS ERRORES PCT_ERROR < <(totales "$ESTADISTICAS")

    {
        echo
        echo "== $NOMBRE: $MUESTRAS peticiones, $ERRORES con error ($PCT_ERROR %)"
        echo "   Reporte: jmeter/${SALIDA#"$DIR"/}/reporte/index.html"
    } >> "$RESUMEN"
    if [[ -f "$SALIDA/errores.xml" ]] && grep -qE '<(httpSample|sample) ' "$SALIDA/errores.xml"; then
        echo "   Aserciones fallidas (veces | petición [código HTTP] aserción -> mensaje de ejemplo):"
        aserciones_fallidas "$SALIDA/errores.xml" | tee -a "$RESUMEN"
    fi

    if awk -v p="$PCT_ERROR" -v u="$UMBRAL_ERRORES_PCT" 'BEGIN { exit !(p > u) }'; then
        FILAS+=("$NOMBRE|$MUESTRAS|$ERRORES|$PCT_ERROR|FALLÓ")
        FALLO=1
        # Sin datos de prueba los demás planes no tienen sentido.
        if [[ "$PLAN_JMX" -ef "$DATOS" ]]; then
            echo "   No se pudieron preparar los datos de prueba. Revisa la conexión a MySQL" >&2
            echo "   (bd.url, bd.usuario, bd.clave, JDBC_JAR) y que la base tenga el esquema de database/viajaya_completo.sql." >&2
            break
        fi
    else
        FILAS+=("$NOMBRE|$MUESTRAS|$ERRORES|$PCT_ERROR|OK")
    fi
done

{
    echo
    echo "== Resumen (umbral de error permitido: $UMBRAL_ERRORES_PCT %)"
    printf '   %-36s %10s %8s %9s  %s\n' "Plan" "Peticiones" "Errores" "% error" "Resultado"
    for fila in "${FILAS[@]}"; do
        IFS='|' read -r nombre muestras errores pct resultado <<< "$fila"
        printf '   %-36s %10s %8s %9s  %s\n' "$nombre" "$muestras" "$errores" "$pct" "$resultado"
    done
    echo "   Detalle de cada fallo: jmeter/${RESUMEN#"$DIR"/}"
} | tee -a "$RESUMEN"

exit "$FALLO"
