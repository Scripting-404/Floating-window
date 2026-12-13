#!/data/data/com.termux/files/usr/bin/bash
# Upload proyek ini ke GitHub dari Termux (Termux sudah login via gh auth).
set -e
cd "$(dirname "$0")/.."

git config user.name  >/dev/null 2>&1 || git config user.name  "Scripting-404"
git config user.email >/dev/null 2>&1 || git config user.email "scripting404@users.noreply.github.com"

# pastikan git memakai kredensial gh (aman dijalankan berulang)
command -v gh >/dev/null 2>&1 && gh auth setup-git >/dev/null 2>&1 || true

BRANCH=$(git branch --show-current 2>/dev/null || true)
[ -z "$BRANCH" ] && BRANCH=main
git checkout -B "$BRANCH" >/dev/null 2>&1 || true

git add -A
git commit -m "${1:-Floating Window: taskbar & Start modern (freeform)}" || echo "Tidak ada perubahan baru."
git pull --rebase origin "$BRANCH" 2>/dev/null || true
git push -u origin "$BRANCH"

echo
echo "Selesai. Build APK berjalan di: https://github.com/Scripting-404/Floating-window/actions"
echo "APK jadi di:                    https://github.com/Scripting-404/Floating-window/releases/tag/latest"
