#!/usr/bin/env bash
# Rasterizes Papyrus SVG exports at 2x with headless Chrome, cropped to the drawing:
#   tools/papyrus-render/rasterize.sh OUTPUT_DIR SVG...
# Papyrus names the macOS system font ".AppleSystemUIFont", which only native code resolves; Chrome
# draws the same font as system-ui.
set -euo pipefail
out="$1"; shift
chrome="/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
work="$(mktemp -d "${TMPDIR:-/tmp}/rasterize.XXXXXX")"
trap 'rm -rf "$work"' EXIT
mkdir -p "$out"
margin=12
for svg in "$@"; do
    name="$(basename "$svg" .svg)"
    sed "s/'\.AppleSystemUIFont'/system-ui/g" "$svg" > "$work/$name.svg"
    # Measure the drawing: the union of the bounding boxes of everything that paints.
    cat > "$work/$name-measure.html" <<HTML
<html><body style="margin:0">$(sed '1s/<?xml[^>]*>//' "$work/$name.svg")
<script>
const svg = document.querySelector('svg');
let x0 = Infinity, y0 = Infinity, x1 = -Infinity, y1 = -Infinity;
for (const e of svg.querySelectorAll('path, text, rect, line, polyline, polygon, image, ellipse, circle')) {
  const style = getComputedStyle(e);
  if (style.visibility === 'hidden' || style.display === 'none') continue;
  if (e.tagName === 'rect' && (e.getAttribute('fill') === 'white' || e.getAttribute('fill') === 'rgb(255,255,255)')
      && e.getAttribute('stroke') === 'none') continue;
  const r = e.getBoundingClientRect();
  if (r.width === 0 && r.height === 0) continue;
  x0 = Math.min(x0, r.left); y0 = Math.min(y0, r.top); x1 = Math.max(x1, r.right); y1 = Math.max(y1, r.bottom);
}
document.body.setAttribute('data-box', [x0, y0, x1, y1].map(Math.round).join(' '));
</script></body></html>
HTML
    read -r x0 y0 x1 y1 < <("$chrome" --headless=new --disable-gpu --dump-dom "file://$work/$name-measure.html" 2>/dev/null \
        | grep -o 'data-box="[^"]*"' | head -1 | sed 's/data-box="//;s/"//')
    x0=$((x0 - margin)); y0=$((y0 - margin)); width=$((x1 - x0 + margin)); height=$((y1 - y0 + margin))
    printf '<html><body style="margin:0;overflow:hidden"><img src="%s.svg" style="position:absolute;left:%spx;top:%spx"></body></html>' \
        "$name" "$((-x0))" "$((-y0))" > "$work/$name.html"
    "$chrome" --headless=new --disable-gpu --hide-scrollbars --force-device-scale-factor=2 \
        --window-size="$width,$height" --screenshot="$out/$name.png" "file://$work/$name.html" 2>/dev/null
done
