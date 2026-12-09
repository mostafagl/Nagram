#!/usr/bin/env bash
# Everything the build job runs on the emulator. The emulator runner action passes each script line to
# sh -c inside double quotes, so quotes and shell syntax belong here rather than in the workflow.
set -euo pipefail
bash bin/scripts/smoke_test.sh
if [ "${PARVA_UPGRADE_FIXTURE:-false}" = "true" ]; then
  bash bin/scripts/upgrade_cached_account_test.sh
fi
