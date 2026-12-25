#!/usr/bin/env bash
# Package a verified x86_64 musl build; no personal state is read or copied.
set -euo pipefail
if [[ $# != 3 ]]; then
    echo "Usage: $0 BINARY GIT_SHA OUTPUT_TAR_GZ" >&2
    exit 2
fi
binary=$(realpath "$1")
revision=$2
output=$(realpath -m "$3")
[[ $revision =~ ^[0-9a-f]{40}$ ]]
[[ -x $binary ]]
cd -- "$(dirname -- "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
name=MicroCore-Linux-x86_64
bundle="$tmp/$name"
mkdir -p -- "$bundle/third-party"
install -m 0755 "$binary" "$bundle/microcore-node"
install -m 0755 tools/linux-lab-prebuilt.sh "$bundle/start.sh"
# Operator helpers are reference-only, no key or dataset comes with them.
mkdir -p "$bundle/catalog-tools"
install -m 0755 docs/stage-catalog-generation.py docs/validate-catalog-reader-schema.py "$bundle/catalog-tools/"
install -m 0644 docs/validate-catalog-snapshot.py docs/prepare-catalog-snapshot.py docs/export-catalog-envelope.py android/app/CatalogSchemaSpec.java "$bundle/catalog-tools/"
install -m 0644 "${MUSL_COPYRIGHT:-/usr/share/doc/musl/copyright}" "$bundle/third-party/musl-copyright.txt"
# Reject builds with an ELF interpreter or shared-library requirements.
LC_ALL=C readelf -hl -d "$bundle/microcore-node" > "$tmp/elf"
grep -Fq 'Advanced Micro Devices X86-64' "$tmp/elf"
if grep -Eq 'INTERP|\(NEEDED\)' "$tmp/elf"; then
    echo 'Expected a static x86_64 binary' >&2
    exit 1
fi
cargo metadata --locked --filter-platform x86_64-unknown-linux-musl --format-version 1 > "$tmp/metadata.json"
python3 - "$tmp/metadata.json" "$bundle/third-party" <<'PY'
import json
from pathlib import Path
import re
import shutil
import sys

metadata = json.loads(Path(sys.argv[1]).read_text())
destination = Path(sys.argv[2])
workspace = set(metadata["workspace_members"])
notices = []
for package in sorted(metadata["packages"], key=lambda p: (p["name"], p["version"])):
    if package["id"] in workspace:
        continue
    key = f'{package["name"]}-{package["version"]}'
    assert re.fullmatch(r"[A-Za-z0-9_.+-]+", key)
    root = Path(package["manifest_path"]).parent.resolve()
    target = destination / key
    notices.append(f'{key}\t{package["license"] or "See bundled files"}\t{package["repository"] or package["source"]}')
    for item in sorted(root.rglob("*")):
        if not item.is_file() or item.is_symlink():
            continue
        if not re.match(r"^(licen[cs]e|copying|copyright|notice|unlicense)([._-]|$)", item.name, re.I):
            continue
        dest = target / item.relative_to(root)
        dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(item, dest)
(destination / "DEPENDENCIES.tsv").write_text("\n".join(notices) + "\n")
PY
cat > "$bundle/README.txt" <<EOF_README
MicroCore · тестовый узел Linux x86_64
Ревизия: $revision
Исходники: https://github.com/shtefanvko-ctrl/harneskareta/tree/$revision

Запуск: bash start.sh [ЧАСТНЫЙ_IP:ПОРТ]
Тестовая заявка: bash start.sh --orders [ЧАСТНЫЙ_IP:ПОРТ]
Ответ мастера: yes — принять, decline — отклонить, Enter — оставить без решения.
Прежняя лабораторная пара: ~/microcore-linux-lab/state
Cargo, sudo и установка службы не нужны. Для вывода QR требуется qrencode.
Не запускайте оба режима на одном порту одновременно.
Проверка и подготовка справочников: python3 catalog-tools/stage-catalog-generation.py --help
Подготовка только создаёт отдельное проверенное поколение; не подписывает и не открывает сеть.
EOF_README
(cd -- "$bundle"; sha256sum microcore-node catalog-tools/* > SHA256SUMS; bash start.sh --help; ./microcore-node lab-help)
tar -C "$tmp" -czf "$output" -- "$name"
