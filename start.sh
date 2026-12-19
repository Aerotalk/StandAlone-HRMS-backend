#!/bin/bash
set -euo pipefail

if [ -n "${JAR_PATH:-}" ] && [ -f "$JAR_PATH" ]; then
    FOUND_JAR="$JAR_PATH"
else
    FOUND_JAR=$(find . -maxdepth 3 -name "*.jar" ! -name "*-plain.jar" | head -n 1)
fi

if [ -z "${FOUND_JAR:-}" ]; then
    echo "Error: Could not find executable Spring Boot .jar file."
    exit 1
fi

strip_quotes() {
    local val="${1:-}"
    val="${val%\"}"
    val="${val#\"}"
    val="${val%\'}"
    val="${val#\'}"
    echo "$val"
}

RAW_DB_URL=$(strip_quotes "${DB_URL:-${DATABASE_URL:-${POSTGRES_URL:-${RENDER_DB_URL:-}}}}")
RAW_DB_USER=$(strip_quotes "${DB_USER:-${RENDER_DB_USER:-${PGUSER:-${POSTGRES_USER:-}}}}")
RAW_DB_PASSWORD=$(strip_quotes "${DB_PASSWORD:-${RENDER_DB_PASSWORD:-${PGPASSWORD:-${POSTGRES_PASSWORD:-}}}}")
RAW_JWT_SECRET=$(strip_quotes "${JWT_SECRET:-}")
RAW_DATA_ENCRYPTION_KEY=$(strip_quotes "${DATA_ENCRYPTION_KEY:-}")
RAW_CORS_ALLOWED_ORIGINS=$(strip_quotes "${CORS_ALLOWED_ORIGINS:-}")

# Build JDBC URL from discrete PG*/POSTGRES_* variables if no URL was provided
if [ -z "$RAW_DB_URL" ]; then
    PG_H=$(strip_quotes "${PGHOST:-${POSTGRES_HOST:-}}")
    PG_P=$(strip_quotes "${PGPORT:-${POSTGRES_PORT:-5432}}")
    PG_D=$(strip_quotes "${PGDATABASE:-${POSTGRES_DB:-}}")
    if [ -n "$PG_H" ] && [ -n "$PG_D" ]; then
        RAW_DB_URL="jdbc:postgresql://${PG_H}:${PG_P}/${PG_D}"
    fi
fi

# Normalize postgres:// or postgresql:// URIs (including embedded user:pass@host) to JDBC format
if [ -n "$RAW_DB_URL" ]; then
    if [[ "$RAW_DB_URL" == postgres://* ]] || [[ "$RAW_DB_URL" == postgresql://* ]]; then
        URI_NO_SCHEME="${RAW_DB_URL#*://}"
        if [[ "$URI_NO_SCHEME" == *@* ]]; then
            USERINFO="${URI_NO_SCHEME%@*}"
            HOST_AND_PATH="${URI_NO_SCHEME##*@}"
            if [ -z "$RAW_DB_USER" ]; then
                RAW_DB_USER="${USERINFO%%:*}"
            fi
            if [ -z "$RAW_DB_PASSWORD" ] && [[ "$USERINFO" == *:* ]]; then
                RAW_DB_PASSWORD="${USERINFO#*:}"
            fi
            RAW_DB_URL="jdbc:postgresql://${HOST_AND_PATH}"
        else
            RAW_DB_URL="jdbc:postgresql://${URI_NO_SCHEME}"
        fi
    elif [[ "$RAW_DB_URL" != jdbc:* ]]; then
        RAW_DB_URL="jdbc:postgresql://${RAW_DB_URL}"
    fi
fi

# Only export non-empty values so empty env vars do not override Spring Boot defaults
if [ -n "$RAW_DB_URL" ]; then export DB_URL="$RAW_DB_URL"; else unset DB_URL; fi
if [ -n "$RAW_DB_USER" ]; then export DB_USER="$RAW_DB_USER"; else unset DB_USER; fi
if [ -n "$RAW_DB_PASSWORD" ]; then export DB_PASSWORD="$RAW_DB_PASSWORD"; else unset DB_PASSWORD; fi
if [ -n "$RAW_JWT_SECRET" ]; then export JWT_SECRET="$RAW_JWT_SECRET"; else unset JWT_SECRET; fi
if [ -n "$RAW_DATA_ENCRYPTION_KEY" ]; then export DATA_ENCRYPTION_KEY="$RAW_DATA_ENCRYPTION_KEY"; else unset DATA_ENCRYPTION_KEY; fi
if [ -n "$RAW_CORS_ALLOWED_ORIGINS" ]; then export CORS_ALLOWED_ORIGINS="$RAW_CORS_ALLOWED_ORIGINS"; else unset CORS_ALLOWED_ORIGINS; fi

ENV_KEYS=$(env | cut -d= -f1 | sort | tr '\n' ' ')
echo "Container env keys: ${ENV_KEYS}"
if [ -f /app/.env ]; then
    echo "Found /app/.env file (Spring Boot will import it via spring.config.import)"
fi
echo "Startup env check: DB_URL=${DB_URL:-<unset>} DB_USER=${DB_USER:+<set>} DB_PASSWORD=${DB_PASSWORD:+<set>} JWT_SECRET=${JWT_SECRET:+<set>} DATA_ENCRYPTION_KEY=${DATA_ENCRYPTION_KEY:+<set>}"
JVM_RAM_PCT="${JVM_MAX_RAM_PERCENTAGE:-60.0}"
JVM_EXTRA_OPTS="${JVM_OPTS:--XX:TieredStopAtLevel=1}"
echo "Starting hardened standalone backend from $FOUND_JAR (JVM bytecode verification enabled, MaxRAMPercentage=${JVM_RAM_PCT}%, extraOpts=${JVM_EXTRA_OPTS})..."
# AUD-016: -Xverify:none intentionally removed to enforce full JVM bytecode verification
exec java -XX:MaxRAMPercentage="${JVM_RAM_PCT}" -XX:+UseG1GC ${JVM_EXTRA_OPTS} -Djava.security.egd=file:/dev/./urandom -jar "$FOUND_JAR"
