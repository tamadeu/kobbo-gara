#!/usr/bin/env bash
# Cria a chave de assinatura dos lançamentos do Gara e a guarda nos segredos do GitHub.
#
# Rode no seu computador, dentro da pasta do repositório, com o JDK (keytool) e o GitHub CLI
# (gh, já autenticado com `gh auth login`) instalados:
#
#   ./scripts/criar-chave-de-assinatura.sh
#
# Se gara-release.jks já existir aqui, o script reaproveita a chave e só envia os segredos.
#
# IMPORTANTE: guarde o arquivo gara-release.jks e a senha num lugar seguro (gerenciador de
# senhas, backup). Sem eles não dá para publicar atualizações do app: o Android recusa
# instalar uma versão nova assinada com outra chave.

set -euo pipefail

KEYSTORE="gara-release.jks"
ALIAS="gara"

# Confere as ferramentas antes de qualquer coisa.
if ! command -v keytool >/dev/null; then
  echo "Falta o keytool (vem com o JDK). No Debian/Ubuntu: sudo apt install openjdk-21-jdk-headless" >&2
  exit 1
fi
if ! command -v gh >/dev/null; then
  echo "Falta o GitHub CLI (gh). Instale pelas instruções em https://cli.github.com e rode 'gh auth login'." >&2
  exit 1
fi
if ! gh auth status >/dev/null 2>&1; then
  echo "O gh não está logado. Rode 'gh auth login' e tente de novo." >&2
  exit 1
fi

if [ -e "$KEYSTORE" ]; then
  echo "Achei $KEYSTORE aqui: vou usar essa chave e só enviar os segredos."
  read -r -s -p "Senha da chave: " PASSWORD
  echo
  if ! keytool -list -keystore "$KEYSTORE" -storepass "$PASSWORD" -alias "$ALIAS" >/dev/null 2>&1; then
    echo "Senha errada (ou a chave não tem o apelido '$ALIAS')." >&2
    exit 1
  fi
else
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
fi

base64 < "$KEYSTORE" | tr -d '\n' > "$KEYSTORE.b64"
gh secret set GARA_KEYSTORE_BASE64 < "$KEYSTORE.b64"
rm -f "$KEYSTORE.b64"
printf '%s' "$PASSWORD" | gh secret set GARA_KEYSTORE_PASSWORD
printf '%s' "$ALIAS" | gh secret set GARA_KEY_ALIAS
printf '%s' "$PASSWORD" | gh secret set GARA_KEY_PASSWORD

echo
echo "Pronto. Segredos criados no GitHub."
echo "Agora faça um backup de $KEYSTORE e da senha. O arquivo não vai para o repositório (.gitignore)."
