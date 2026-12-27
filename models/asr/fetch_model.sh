#!/bin/sh
# Fetch the on-device recognizer model and native library, then verify them by SHA-256.
# Both are pinned; the Gradle build refuses to package anything that does not match.
set -eu
cd "$(dirname "$0")/../.."
mkdir -p models/asr/moonshine-tiny-en app/android/app/libs
BASE=https://github.com/k2-fsa/sherpa-onnx/releases/download
curl -sSL -o /tmp/sherpa-onnx.aar "$BASE/v2.0.4/sherpa-onnx-2.0.4.aar"
curl -sSL -o /tmp/sherpa-onnx-moonshine.tar.bz2 \
  "$BASE/asr-models/sherpa-onnx-moonshine-tiny-en-quantized-2026-02-27.tar.bz2"
echo "1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc  /tmp/sherpa-onnx.aar" | sha256sum -c -
mkdir -p /tmp/sherpa-x && tar xjf /tmp/sherpa-onnx-moonshine.tar.bz2 -C /tmp/sherpa-x
cp /tmp/sherpa-x/sherpa-onnx-moonshine-tiny-en-quantized-2026-02-27/{encoder_model.ort,decoder_model_merged.ort,tokens.txt,LICENSE} models/asr/moonshine-tiny-en/
cp /tmp/sherpa-onnx.aar app/android/app/libs/sherpa-onnx-2.0.4.aar
(cd models/asr/moonshine-tiny-en && sha256sum encoder_model.ort decoder_model_merged.ort tokens.txt)
echo "Compare the three hashes above with asrModelFiles in app/android/app/build.gradle.kts."
