#!/usr/bin/env bash
# Puts the results of one part of the iPhone build (simulator or ipa) on the draft release.
set -euo pipefail

kind="$1"
log="$2"
mkdir -p out
touch "$log"
{ grep -E 'error:|^e: |FAILED|What went wrong|Undefined symbol|BUILD ' -A3 "$log" || true; tail -n 400 "$log"; } > out/errors.txt
rm -f "results-$kind.zip"
zip -qr "results-$kind.zip" out -x '*.ipa'
gh release upload "$DRAFT_TAG" "results-$kind.zip" --repo "$GITHUB_REPOSITORY" --clobber
if [ -f out/OboyTV-iPhone.ipa ]; then
    gh release upload "$DRAFT_TAG" out/OboyTV-iPhone.ipa --repo "$GITHUB_REPOSITORY" --clobber
fi
