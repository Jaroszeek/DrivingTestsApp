#!/bin/bash
# Wgrywa media do GitHub Releases: każdy podfolder wynik/media/<tag>-N to jedno wydanie <tag>-N.
# Wgrywa tylko pliki, których jeszcze nie ma, więc po przerwie wystarczy uruchomić ponownie.
# Użycie (Git Bash): tools/upload_media.sh USER/REPO C:/prawko/wynik/media media-v1
set -euo pipefail
shopt -s nullglob

repo="$1"
media_dir="$2"
tag="$3"
work="$(mktemp -d)"

for dir in "$media_dir/$tag"-*/; do
  release="$(basename "$dir")"
  gh release view "$release" --repo "$repo" >/dev/null 2>&1 ||
    gh release create "$release" --repo "$repo" --title "$release" --notes "Filmy i zdjęcia do pytań"

  # Lista plików już wgranych (z paginacją, wydanie może mieć do 1000 plików).
  id="$(gh api "repos/$repo/releases/tags/$release" --jq .id)"
  # Przerwane wgrywanie zostawia plik w stanie innym niż "uploaded", którego nie da się pobrać: usuń go i wgraj od nowa.
  gh api --paginate "repos/$repo/releases/$id/assets" --jq '.[] | select(.state != "uploaded") | .id' |
    while read -r broken; do gh api -X DELETE "repos/$repo/releases/assets/$broken"; done
  gh api --paginate "repos/$repo/releases/$id/assets" --jq '.[].name' | sort > "$work/uploaded.txt"
  (cd "$dir" && ls | sort | comm -23 - "$work/uploaded.txt") > "$work/todo.txt"
  echo "$release: do wgrania $(wc -l < "$work/todo.txt") plików"

  rm -f "$work"/batch_*
  split -l 100 "$work/todo.txt" "$work/batch_"
  for batch in "$work"/batch_*; do
    mapfile -t files < "$batch"
    (cd "$dir" && gh release upload "$release" "${files[@]}" --repo "$repo")
  done
done
rm -rf "$work"
