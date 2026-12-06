#!/bin/bash
# Раскладывает плоские файлы по папкам: "__" в имени файла = "/" в пути
for f in *__*; do
  [ -f "$f" ] || continue
  d="${f//__//}"
  mkdir -p "$(dirname "$d")"
  mv "$f" "$d"
done
