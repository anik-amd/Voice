#!/bin/bash

set -euo pipefail

decode_env_to_file() {
  local env_var="${1}"
  local dest_file="${2}"

  if [[ -z "${!env_var:-}" ]]; then
    echo "Error: Environment variable ${env_var} is not set or empty." >&2
    exit 1
  fi

  echo "${!env_var}" | base64 --decode >"${dest_file}"
  echo "Success: Written to ${dest_file}"
}

# The release key is the upstream one when it exists, because that key signs the Play builds too.
# Without it, the fork uses its own key.
if [[ -n "${GITHUB_SIGNING_KEYSTORE:-}" ]]; then
  store_password="${GITHUB_SIGNING_STORE_PASSWORD:?}"
  key_alias="${GITHUB_SIGNING_KEY_ALIAS:?}"
  key_password="${GITHUB_SIGNING_KEY_PASSWORD:?}"
  keystore_base64="${GITHUB_SIGNING_KEYSTORE}"
else
  store_password="${SIGNING_STORE_PASSWORD:?}"
  key_alias="${SIGNING_KEY_ALIAS:?}"
  key_password="${SIGNING_STORE_PASSWORD:?}"
  keystore_base64="${SIGNING_KEYSTORE_BASE64:?}"
fi

mkdir -p signing/release

echo "${keystore_base64}" | base64 --decode >"signing/release/signing.keystore"

{
  echo "RELEASE_SIGNING_STORE_PASSWORD=${store_password}"
  echo "RELEASE_SIGNING_KEY_ALIAS=${key_alias}"
  echo "RELEASE_SIGNING_KEY_PASSWORD=${key_password}"
} >>"${GITHUB_ENV}"

if [[ -n "${PLAY_SIGNING_KEYSTORE:-}" ]]; then
  mkdir -p signing/play
  decode_env_to_file "PLAY_SIGNING_KEYSTORE" "signing/play/signing.keystore"
fi

if [[ -n "${GOOGLE_SERVICES:-}" ]]; then
  mkdir -p app/src/play
  decode_env_to_file "GOOGLE_SERVICES" "app/src/play/google-services.json"
fi
