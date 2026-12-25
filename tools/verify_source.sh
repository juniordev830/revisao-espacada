#!/usr/bin/env bash
set -euo pipefail
compiler=$(realpath "$(command -v "${1:-kotlinc}")")
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
python3 tools/package_source.py --output "$tmp/a.zip"
python3 tools/package_source.py --output "$tmp/b.zip"
cmp "$tmp/a.zip" "$tmp/b.zip"
python3 -m zipfile -t "$tmp/a.zip"
python3 -m zipfile -e "$tmp/a.zip" "$tmp/source"
(
    cd "$tmp/source"
    "$compiler" Main.kt Deck.kt DeckCli.kt DeckTests.kt -include-runtime -d app.jar
    java -jar app.jar --self-test
    for test in tests/*_cli.py; do python3 "$test"; done
)
sha256sum "$tmp/a.zip"
wc -c "$tmp/a.zip"
