#!/usr/bin/env bash
# Reproducible download of the openly licensed corpora used by build_open_corpus.py.
# Raw exports stay in $RAW_DIR (default /tmp/ores) and are never committed to the repository.
set -euo pipefail
RAW_DIR="${RAW_DIR:-/tmp/ores}"
mkdir -p "$RAW_DIR"
cd "$RAW_DIR"

TATOEBA="https://downloads.tatoeba.org/exports"
TATOEBA_ENG="${TATOEBA}/per_language/eng"
TATOEBA_CMN="${TATOEBA}/per_language/cmn"

fetch() {
  local url="$1" file="$2" expected="$3"
  if [[ -f "$file" && "$(sha256sum "$file" | cut -d' ' -f1)" == "$expected" ]]; then
    echo "cached $file"
    return
  fi
  curl -fL -C - --retry 3 --max-time 1800 -o "$file" "$url"
  local actual; actual="$(sha256sum "$file" | cut -d' ' -f1)"
  [[ "$actual" == "$expected" ]] || { echo "SHA256 mismatch for $file: $actual" >&2; exit 1; }
  echo "verified $file"
}

fetch "${TATOEBA_ENG}/eng_sentences.tsv.bz2" eng_sentences.tsv.bz2 \
  97eeb4cdb9ea60c4c90501fbf50b39896e2effa99bf44690da876e5b74f83ebf
fetch "${TATOEBA_ENG}/eng_sentences_CC0.tsv.bz2" eng_sentences_CC0.tsv.bz2 \
  5f618742ccf2485934b2f56573d6b4f61bc7a6ccc6e87e0c12ddb6a47f554cfa
fetch "${TATOEBA_ENG}/eng_sentences_with_audio.tsv.bz2" eng_sentences_with_audio.tsv.bz2 \
  c1fbdcfe58c77c37f83f1455716425ff5fea549a30f40d4652f33391900efee9
fetch "${TATOEBA_ENG}/eng_tags.tsv.bz2" eng_tags.tsv.bz2 \
  45b53c2b1ebdd7d03310c66d10d726660b1b388ccefb835dc4fe1cb629270f9e
fetch "${TATOEBA_ENG}/eng-cmn_links.tsv.bz2" eng-cmn_links.tsv.bz2 \
  cccde803808804f469519a9447b857e5b066b1cc91e27d3366bc5e626ecbb0a2
fetch "${TATOEBA_CMN}/cmn_sentences.tsv.bz2" cmn_sentences.tsv.bz2 \
  dc296c9808dabaf2c5c6ed17d74a9fdf7331fb1a4b171fe555acbe720884a010
fetch "https://raw.githubusercontent.com/cmusphinx/cmudict/master/cmudict.dict" cmudict.dict \
  81917843c7f44ce2b094ac63873c2c7a4cf802040792c455ba3ca406891c3d22
curl -fsSL -o cmudict.LICENSE https://raw.githubusercontent.com/cmusphinx/cmudict/master/LICENSE

if [[ ! -f dev-clean.tar.gz || "$(md5sum dev-clean.tar.gz | cut -d' ' -f1)" != "42e2234ba48799c1f50f24a7926300a1" ]]; then
  curl -fL -C - --retry 3 --max-time 1800 -o dev-clean.tar.gz \
    https://openslr.magicdatatech.com/resources/12/dev-clean.tar.gz
  [[ "$(md5sum dev-clean.tar.gz | cut -d' ' -f1)" == "42e2234ba48799c1f50f24a7926300a1" ]]
fi
[[ -d LibriSpeech/dev-clean ]] || tar -xzf dev-clean.tar.gz
echo "All raw corpora verified in $RAW_DIR"
