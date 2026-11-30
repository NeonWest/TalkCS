#!/bin/sh
# Starts the application in the container. Render provides the database connection
# in parts (DB_HOST, DB_PORT, DB_NAME) and its public address as RENDER_EXTERNAL_URL;
# variables that are set explicitly always win.
if [ -z "$SPRING_DATASOURCE_URL" ] && [ -n "$DB_HOST" ]; then
  export SPRING_DATASOURCE_URL="jdbc:postgresql://${DB_HOST}:${DB_PORT:-5432}/${DB_NAME}"
fi
if [ -z "$APP_BASE_URL" ] && [ -n "$RENDER_EXTERNAL_URL" ]; then
  export APP_BASE_URL="$RENDER_EXTERNAL_URL"
fi
exec java -jar /app/app.jar
