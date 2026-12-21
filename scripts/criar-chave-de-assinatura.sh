#!/usr/bin/env bash
# Cria a chave de assinatura dos lançamentos do Gara e a guarda nos segredos do GitHub.
#
# Rode no seu computador, dentro da pasta do repositório, com o JDK (keytool) e o GitHub CLI
# (gh, já autenticado) instalados:
#
#   ./scripts/criar-chave-de-assinatura.sh
#
# IMPORTANTE: guarde o arquivo gara-release.jks e a senha num lugar seguro (gerenciador de
# senhas, backup). Sem eles não dá para publicar atualizações do app: o Android recusa
# instalar uma versão nova assinada com outra chave.

set -euo pipefail

KEYSTORE="gara-release.jks"
ALIAS="gara"

if [ -e "$KEYSTORE" ]; then
  echo "Já existe $KEYSTORE aqui. Apague ou mova antes de criar outra chave." >&2
  exit 1
fi

read -r -s -p "Escolha uma senha para a chave (mínimo 6 caracteres): " PASSWORD
echo
read -r -s -p "Repita a senha: " PASSWORD_AGAIN
echo
if [ "$PASSWORD" != "$PASSWORD_AGAIN" ]; then
  echo "As senhas não conferem." >&2
  exit 1
fi

keytool -genkeypair -v \
  -keystore "$KEYSTORE" \
  -alias "$ALIAS" \
  -keyalg RSA -keysize 4096 -validity 10000 \
  -storepass "$PASSWORD" -keypass "$PASSWORD" \
  -dname "CN=Gara, O=Kobbo Desenvolvimento de Software, C=BR"

base64 < "$KEYSTORE" | tr -d '\n' | gh secret set GARA_KEYSTORE_BASE64
printf '%s' "$PASSWORD" | gh secret set GARA_KEYSTORE_PASSWORD
printf '%s' "$ALIAS" | gh secret set GARA_KEY_ALIAS
printf '%s' "$PASSWORD" | gh secret set GARA_KEY_PASSWORD

echo
echo "Pronto. Segredos criados no GitHub."
echo "Agora faça um backup de $KEYSTORE e da senha, e NÃO envie o arquivo para o repositório."
