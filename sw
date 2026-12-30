#!/bin/sh
# Start the ScanWatch prototype: ./sw <command> [args]
here=$(cd "$(dirname "$0")" && pwd)
PYTHONPATH="$here/proto" exec "$here/.venv/bin/python" -m scanwatch "$@"
