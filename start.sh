#!/usr/bin/env bash
# Starts the backend (http://localhost:8080) and the frontend development server
# (http://localhost:5173) together. Reads the variables from .env in the project root.

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
set -a && source "$ROOT/.env" && set +a

# Stop any process that is still listening on the two ports
lsof -ti:8080 -sTCP:LISTEN | xargs kill -9 2>/dev/null || true
lsof -ti:5173 -sTCP:LISTEN | xargs kill -9 2>/dev/null || true
sleep 1

(cd "$ROOT/backend" && ./gradlew bootRun) &
BACKEND_PID=$!

(cd "$ROOT/frontend" && npm run dev) &
FRONTEND_PID=$!

wait $BACKEND_PID $FRONTEND_PID
