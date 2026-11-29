#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/../backend"
node -e 'if (Number(process.versions.node.split(".")[0]) < 24) { console.error("Node 24+ required"); process.exit(1); }'
if [[ ! -f .env ]]; then
    python3 ../scripts/configure-backend.py
fi
if [[ ! -f node_modules/openai/package.json || ! -f node_modules/jpeg-js/package.json ]]; then
    npm install --ignore-scripts --cache "$PWD/.npm-cache"
fi
exec node --env-file=.env src/server.ts
