#!/bin/bash
set -eo pipefail
cd /workspace/android
aar=tunnel-1.0.20260102.aar
if [[ ! -f $aar ]]; then
    curl -fsSL "https://repo.maven.apache.org/maven2/com/wireguard/android/tunnel/1.0.20260102/$aar" -o "$aar.part"
    echo "2b9c16db026496123e4db695d26d03d1958a201096c7c4c89b21077dc70f3119  $aar.part" | sha256sum -c -
    mv "$aar.part" "$aar"
fi
echo "2b9c16db026496123e4db695d26d03d1958a201096c7c4c89b21077dc70f3119  $aar" | sha256sum -c -
