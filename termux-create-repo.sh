#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail
echo "=== LETOVGRAM: создание GitHub-репозитория ==="
pkg update -y
pkg install -y git gh unzip
if ! command -v gh >/dev/null 2>&1; then echo "Не удалось установить GitHub CLI"; exit 1; fi
if ! gh auth status >/dev/null 2>&1; then
  echo "Сейчас откроется авторизация GitHub. Войди в свой аккаунт."
  gh auth login
fi
PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$PROJECT_DIR"
git init
git branch -M main
git add .
git commit -m "Initial LETOVGRAM Android and Supabase project" || true
read -r -p "Название GitHub-репозитория [LETOVGRAM]: " REPO
REPO="${REPO:-LETOVGRAM}"
read -r -p "Публичный репозиторий? (y/N): " PUBLIC
if [[ "$PUBLIC" =~ ^[Yy]$ ]]; then
  gh repo create "$REPO" --public --source=. --remote=origin --push
else
  gh repo create "$REPO" --private --source=. --remote=origin --push
fi
echo
echo "Готово. Репозиторий создан и исходники отправлены."
echo "Открой Actions в GitHub, чтобы посмотреть сборку APK."
