# Gara

Navegador para Android da Kobbo, feito em Kotlin com Jetpack Compose sobre o
[GeckoView](https://mozilla.github.io/geckoview/), o motor do Firefox.

## O que já funciona (0.7)

- Conta Kobbo: entrar com OpenID Connect (PKCE) no accounts.kobbo.com.br. O login acontece numa aba do
  Gara, então os sites Kobbo abertos nele já entram com a conta. Tokens guardados criptografados com o
  Android Keystore; ID token conferido pelo JWKS.
- Navegação com a barra de endereço embaixo: digite um endereço ou uma busca no Kobbo Search.
- Voltar, avançar, recarregar e parar, com barra de progresso e cadeado de conexão segura.
- Puxar a página para baixo, no topo, para atualizar. A barra se esconde ao rolar para baixo e volta ao rolar para cima.
- Vídeos em tela cheia, girando a tela quando o vídeo é deitado.
- Abas normais e privadas, com gerenciador em grade. Arrastar a barra de baixo para os lados troca de
  aba; na última aba, arrastar para a esquerda abre uma aba nova. No gerenciador, arrastar um cartão para o
  lado fecha a aba, com opção de desfazer. As abas normais voltam quando o app reabre,
  com o histórico de navegação de cada uma.
- Links com `target="_blank"` abrem numa aba nova; links para apps (`mailto:`, `tel:`, `intent:`) abrem o app.
- Diálogos das páginas: alertas, confirmações, campos de texto, listas `<select>` (simples, múltiplas e
  com grupos), seletores de data, hora e cor, envio de arquivos e login HTTP.
- Senhas salvas: o Gara pergunta se quer salvar e preenche depois. Ficam criptografadas com uma chave
  do Android Keystore, só no aparelho.
- Downloads na pasta Downloads do aparelho, com progresso na notificação, pausar e retomar (de onde
  parou, quando o servidor permite) e lista para abrir os arquivos.
- Permissões dos sites: localização, câmera, microfone e notificações, sempre perguntando antes.
  Notificações dos sites aparecem como notificações do Android.
- Miniaturas reais das páginas no gerenciador de abas.
- Histórico com busca (abas privadas não entram) e favoritos, que viram os atalhos da tela de nova aba.
- Proteção contra rastreadores no modo estrito e isolamento de cookies de terceiros.
- Leitor de página: em artigos, um botão na barra mostra só o texto, com tamanho da letra e temas claro,
  sépia e escuro. Usa o Readability, a mesma biblioteca do leitor do Firefox.
- Ouvir a página: lê o texto do artigo em voz alta, com pausar, voltar e avançar por trecho.
- Bloqueador de anúncios com as regras de domínio da EasyList (baixada pelo aparelho e atualizada toda
  semana), com exceção por site no menu.
- Economia de dados (desligada, só nos dados móveis ou sempre): imagens, vídeos e fontes dos sites não
  são baixados.
- Configurações: busca padrão (Kobbo Search, DuckDuckGo, Google, Bing, Ecosia), tema, proteção contra
  rastreadores estrita ou padrão, esconder a barra, puxar para atualizar, permissões de cada site,
  limpar dados de navegação e tornar o Gara o navegador padrão.
- Tema claro e escuro com as cores e as fontes (Inter e Space Grotesk) do design system Kobbo e ícone
  adaptativo (com versão temática).

## Próximos passos

- Aviso de atualização dentro do app quando sair um Release novo.
- Regras de aparência da EasyList (esconder espaços vazios de anúncios).

## Como compilar

Precisa do JDK 17 ou mais novo e do Android SDK (compileSdk 37).

```bash
./gradlew assembleDebug
```

O APK fica em `app/build/outputs/apk/debug/`. O GitHub Actions gera o mesmo APK a cada push
na `main` e o deixa nos artefatos da execução.

A busca padrão fica em `gradle.properties` (`gara.searchUrl`), com `%s` no lugar do texto.

## Conta Kobbo

O Gara é um app público no `kobbo-auth`. Registre uma vez, no container do Accounts:

```bash
kobbo-auth client create --id kobbo-gara --name "Gara" --public \
  --redirect-uri br.com.kobbo.gara:/oauth2redirect \
  --post-logout-uri br.com.kobbo.gara:/logout
```

O emissor e o ID ficam em `gradle.properties` (`gara.kobboIssuer`, `gara.kobboClientId`).

## Lançamentos

1. Uma vez só: rode `./scripts/criar-chave-de-assinatura.sh` no seu computador (precisa do JDK e do
   `gh` autenticado). Ele cria a chave `gara-release.jks` e guarda os segredos no GitHub. Faça backup
   da chave e da senha: sem elas não dá para publicar atualizações.
2. Para lançar: `git tag v0.6.0 && git push origin v0.6.0`.
3. O GitHub Actions gera um APK assinado por processador (`arm64-v8a`, `armeabi-v7a`, `x86_64`),
   com o código minificado pelo R8, e publica um Release com eles.

O teste no emulador usa esse mesmo APK de lançamento (x86_64), assinado com a chave de debug.

## Licenças

O GeckoView é distribuído pela Mozilla sob a [MPL 2.0](https://www.mozilla.org/MPL/2.0/).
O Gara usa a biblioteca sem modificá-la. "Firefox" e os logos da Mozilla não são usados no app.

As fontes Inter e Space Grotesk são distribuídas sob a SIL Open Font License 1.1; os textos das
licenças estão em `licenses/`. O leitor de página usa o Readability, da Mozilla, sob a Apache License 2.0.
