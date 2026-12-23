#!/usr/bin/env bash
# keep.sh BRANCH FILES... : puts results on a branch of this repository, replacing what was there.
set -euo pipefail
B=$1; shift; T=$(mktemp -d); cp -r "$@" "$T/"; cd "$T"; git init -q -b "$B" .; git add -A
git -c user.name=github-actions -c user.email=41898282+github-actions[bot]@users.noreply.github.com commit -qm "Results of run $GITHUB_RUN_ID"
git push -qf "https://x-access-token:$GH_TOKEN@github.com/$GITHUB_REPOSITORY" "$B"
