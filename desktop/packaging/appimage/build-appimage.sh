#!/usr/bin/env bash
# Gera EducLib-<versão>-x86_64.AppImage a partir da saída de `gradle createDistributable`.
#
# Uso: build-appimage.sh <pasta-do-app> <versão> <pasta-de-saída>
#   <pasta-do-app>  desktop/build/compose/binaries/main/app/EducLib
#
# A ferramenta appimagetool é baixada com versão e SHA-256 fixos. Se APPIMAGETOOL
# apontar para um arquivo local, ele é usado no lugar do download (ainda assim é verificado).
set -euo pipefail

APP_DIR="${1:?informe a pasta do app}"
VERSION="${2:?informe a versão}"
OUT_DIR="${3:?informe a pasta de saída}"

APPIMAGETOOL_URL="https://github.com/AppImage/appimagetool/releases/download/1.9.0/appimagetool-x86_64.AppImage"
APPIMAGETOOL_SHA256="46fdd785094c7f6e545b61afcfb0f3d98d8eab243f644b4b17698c01d06083d1"

HERE="$(cd "$(dirname "$0")" && pwd)"
ICON="$HERE/../../icons/educlib.png"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

[ -x "$APP_DIR/bin/EducLib" ] || { echo "Launcher não encontrado em $APP_DIR/bin/EducLib" >&2; exit 1; }

TOOL="${APPIMAGETOOL:-$WORK/appimagetool}"
if [ -z "${APPIMAGETOOL:-}" ]; then
  curl -fsSL -o "$TOOL" "$APPIMAGETOOL_URL"
fi
echo "$APPIMAGETOOL_SHA256  $TOOL" | sha256sum -c - >/dev/null || {
  echo "SHA-256 do appimagetool não confere; abortando." >&2
  exit 1
}
chmod +x "$TOOL"

APPDIR="$WORK/EducLib.AppDir"
mkdir -p "$APPDIR/usr/share/educlib"
cp -a "$APP_DIR/." "$APPDIR/usr/share/educlib/"

cat > "$APPDIR/AppRun" <<'APPRUN'
#!/bin/sh
HERE="$(dirname "$(readlink -f "$0")")"
exec "$HERE/usr/share/educlib/bin/EducLib" "$@"
APPRUN
chmod +x "$APPDIR/AppRun"

cat > "$APPDIR/educlib.desktop" <<DESKTOP
[Desktop Entry]
Type=Application
Name=EducLib
Comment=Biblioteca escolar: acervo, leitores, empréstimos e mapa 3D das estantes
Exec=EducLib
Icon=educlib
Terminal=false
Categories=Education;
DESKTOP

cp "$ICON" "$APPDIR/educlib.png"
cp "$ICON" "$APPDIR/.DirIcon"

mkdir -p "$OUT_DIR"
OUT="$OUT_DIR/EducLib-Desktop-$VERSION-Linux-x86_64.AppImage"
ARCH=x86_64 "$TOOL" --appimage-extract-and-run --no-appstream "$APPDIR" "$OUT"
echo "Gerado: $OUT"
