#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SUGOINULL_ROOT="$(dirname "$SCRIPT_DIR")"
REPO_DIR="$SUGOINULL_ROOT/sugoinull-repo/paperback"
GITHUB_IO_DIR="$SUGOINULL_ROOT/sugoinull-github-io/paperback"
PROD_DIR="/opt/sugoinull-repo/paperback"

echo "=== [SugoiNull / Argon] Compilando Extensões Paperback 0.8 ==="
cd "$SCRIPT_DIR"
npx paperback bundle

echo "=== Estruturando compatibilidade de caminhos e arquivos ==="
mkdir -p "$SCRIPT_DIR/bundles/sources"

for src_dir in "$SCRIPT_DIR/bundles"/*/; do
  bname="$(basename "$src_dir")"
  if [ "$bname" != "sources" ]; then
    # Garantir index.js como cópia de source.js
    if [ -f "$src_dir/source.js" ]; then
      cp -f "$src_dir/source.js" "$src_dir/index.js"
    fi
    # Garantir icon.png na raiz do bundle
    if [ -f "$src_dir/includes/icon.png" ]; then
      cp -f "$src_dir/includes/icon.png" "$src_dir/icon.png"
      mkdir -p "$src_dir/static"
      cp -f "$src_dir/includes/icon.png" "$src_dir/static/icon.png"
    fi
    # Criar espelho dentro de sources/<id>
    mkdir -p "$SCRIPT_DIR/bundles/sources/$bname"
    rsync -av "$src_dir" "$SCRIPT_DIR/bundles/sources/$bname/"
  fi
done

echo "=== Sincronizando com o repositório local ($REPO_DIR) ==="
mkdir -p "$REPO_DIR"
rsync -av --delete "$SCRIPT_DIR/bundles/" "$REPO_DIR/"

if [ -d "$SUGOINULL_ROOT/sugoinull-github-io" ]; then
  echo "=== Sincronizando com o espelho GitHub Pages ($GITHUB_IO_DIR) ==="
  mkdir -p "$GITHUB_IO_DIR"
  rsync -av --delete "$SCRIPT_DIR/bundles/" "$GITHUB_IO_DIR/"
fi

if [ -d "$(dirname "$PROD_DIR")" ] && [ -w "$(dirname "$PROD_DIR")" ]; then
  echo "=== Sincronizando com o servidor local ($PROD_DIR) ==="
  mkdir -p "$PROD_DIR"
  rsync -av --delete "$SCRIPT_DIR/bundles/" "$PROD_DIR/"
  chmod -R 755 "$PROD_DIR"
fi

echo "=== Ajustando permissões ==="
chmod -R 755 "$REPO_DIR"
if [ -d "$GITHUB_IO_DIR" ]; then
  chmod -R 755 "$GITHUB_IO_DIR"
fi

if curl -fsS -I --max-time 2 "http://127.0.0.1:9099/paperback/versioning.json" >/dev/null 2>&1; then
  echo "=== Testando endpoint local ==="
  curl -s -I "http://127.0.0.1:9099/paperback/versioning.json" | head -n 5
else
  echo "=== Modo local: servidor HTTP :9099 inativo (sincronizado em $REPO_DIR) ==="
fi

echo "✅ Repositório Paperback 0.8 compilado e atualizado localmente com sucesso!"
