# Estado do projeto

Retrato de 13/12/2026. Andamento, pontos e horas ficam no [quadro do Trello](https://trello.com/b/7RGMFlGW), que é privado.

## No ar

- **App:** fora da Play Store. O código está em `versionName 1.0.0` (`versionCode 100`), com `compileSdk` e `targetSdk` 36, o nível que a Play exige. O pacote está pronto para páginas de 16 KB. As únicas `.so` são do AndroidX (`graphics-path` e `datastore`) e têm os segmentos alinhados a 16 KB. O `zipalign -c -P 16` aprova os APKs, e o AAB pede à Play o alinhamento de 16 KB. Com o `targetSdk 36`, o Android 16 ignora o `portrait` do manifesto em telas a partir de 600dp de largura mínima, e o app gira em tablet e dobrável. Cada giro recria a Activity, e as telas guardam o que o usuário digitou ou abriu, menos senha e chave de API.
- **Site:** Política de Privacidade e Termos de Uso em `https://chartpatterntracker.web.app` (`/privacy`, `/terms` e âncora `#data-deletion`).
- **Backend:** projeto Firebase `chartpatterntracker`, no plano Blaze.
  - **Cloud Function:** a `updateCandlesticks` (callable, 2ª geração, `nodejs22`, `us-central1`) roda o código de `functions/`. Só atende usuário logado, valida os parâmetros da chamada, roda com no máximo 5 instâncias, limita cada usuário a 300 chamadas por dia e não grava o token da Brapi no log. O token é o da própria função, no segredo `BRAPI_TOKEN` do Secret Manager, e o app não o manda mais na chamada. O item da Brapi sem data ou sem um dos quatro preços não é vela: a função não o grava nem o devolve, e a Brapi direta, no app, também o descarta. A recusa da Brapi por plano volta ao app como `failed-precondition`, e o app a trata como falha esperada do par, fora do Crashlytics. Até ser fechado, o app não chama mais a função para o par recusado, para não gastar cota. Também não a chama para o par que já tem a vela do último pregão, lida depois do último fechamento (19:00 do pregão): fim de semana, feriado e o horário antes da abertura da B3 não pedem vela nova. Para o par que a função acabou de devolver sem velas, o app também não chama a função até o próximo fechamento, nem consulta a Brapi direta. Durante o pregão, o par lido há menos que o intervalo de releitura também não volta à função; o intervalo e o custo dele na cota estão no README, em [Estratégia de cache em camadas](../README.md#estratégia-de-cache-em-camadas). A série lida com o pregão aberto é buscada mais uma vez depois do fechamento, e a vela fechada substitui a parcial no Room, venha a releitura da função ou do Firestore. Para isso, a função grava em cada vela o `fetchedAt`, o instante da consulta à Brapi. A resposta substitui no Firestore e no Room o trecho da série que cobre, e a vela que a Brapi deixou de devolver sai das duas camadas, como a vela transitória do fim do intradiário (horário da última cotação, quatro preços iguais, volume 0).
  - **Regras:** `firestore.rules` e `storage.rules` são o que está implantado. Exigem login para ler e bloqueiam toda escrita do cliente; quem grava é a Cloud Function. No Firestore, o cliente lê só `candlesticks` e `candlestick_patterns`; a cota por usuário, em `rate_limits`, fica fora do alcance dele.
  - **Padrões:** `candlestick_patterns` tem os 10 padrões do `PatternDetectorRegistry`.

## Ciclo atual

C3, backend seguro, com 8 cartões, nesta ordem:

1. Versionar o projeto de functions (N21G1NWG): o `firebase.json` roda lint e testes no `predeploy`, e o deploy a partir de um clone limpo publica o mesmo código que está no ar.
2. Token da Brapi no Secret Manager (5AGmYoCL): a função passa a ler o próprio token, e o `brapiToken` sai do payload.
3. Devolver a cota na recusa por plano (Ua3PyApJ), que pode ir no mesmo deploy do item 2.
4. Recusa por cota e recusa por plano sem perder as velas do Room e do Firestore (6fYf5ieF e 8HTOsIM3). Vêm antes do item 5: hoje, na recusa, o app só preserva as velas porque cai para a Brapi direta.
5. Brapi só pelo servidor (w4ZUHSfs). O app ainda chama a Brapi direto no fallback de velas (`data/BrapiDataSource.kt`) e na lista de ativos (`util/provider/BrapiAssetsProvider.kt`).
6. Remover `BuildConfig.BRAPI_TOKEN` do app (kQAHGuhS).
7. Ajuste do App Check por tipo de build (UnKPJLek), que não depende dos demais.

Os registros dos ciclos fechados estão em [`docs/sprints/`](sprints/).

## Bancada

- **Build:** `test` (346 testes) e `assembleDebug` passam nesta máquina com AGP 9.5.1, Gradle 9.6.0 e a plataforma `android-36` do SDK, e os 27 testes instrumentados passam no aparelho.
- **Chaves:** no `local.properties`, `BRAPI_TOKEN` e `WEB_CLIENT_ID` estão preenchidos, e o `WEB_CLIENT_ID` é o client OAuth do tipo Web do `google-services.json`. O `FIREBASE_APP_CHECK_DEBUG_TOKEN` segue `REPLACE_ME`. O SHA-1 da chave de debug desta máquina está registrado no app Android do projeto Firebase.
- **Aparelho:** os testes rodam num Galaxy S26 FE (1080x2340, 450 dpi, Android 17), pelo cabo. Ele aparece no `adb devices` com a Depuração USB ligada e o Bloqueador automático desligado. Não há emulador, porque o PC não o sustenta. O tablet é o próprio aparelho com a densidade forçada (`adb shell wm density 280`, largura mínima de 617dp). Nenhum aparelho da bancada roda com página de 16 KB, e por isso os 16 KB são conferidos no pacote gerado.
- **Pendente no aparelho:** a conta com senha e Google vinculados, e a exclusão e a troca de e-mail no aparelho sem bloqueio de tela. Os dois caminhos têm testes de unidade. O detalhe de cada verificação feita fica no PR e no cartão da entrega.
- **Plano do token da Brapi:** o que ele entrega depende do ativo.
  - PETR4 e VALE3 saem em `1h`, `1d` e `1wk`, e WEGE3 só em `1d` (medido em 15/11/2026). Nos tempos recusados, a Brapi responde 400.
  - O ativo sem negócios no período vem com 200 e sem velas, como SMAC e BRAX em `1d` (medido em 27/11/2026).
  - Alguns ETFs de renda fixa negociam, mas vêm com `open: null` em todos os itens: 10BK11, 3PRE11 e 5PRE11 no `1d`, e 10BK11 e 5PRE11 no `1wk`, enquanto o `1h` do 10BK11 vem completo (medido em 11/12/2026). Com o descarte, esses pares ficam sem velas.

## Próximo passo

Token da Brapi no Secret Manager (5AGmYoCL): a função lê o token com `defineSecret` e deixa de exigir `brapiToken` no payload. O segredo é criado pelo usuário com `firebase functions:secrets:set BRAPI_TOKEN`, que pede o valor no terminal, sem o token passar pelo chat. Quem comentar no post de abertura pedindo para testar o Beta entra na lista do cartão de testadores (RYQjL64K), no Backlog.

## Abertura do código

O repositório é público no GitHub, sob Apache-2.0, com `CONTRIBUTING.md`, `SECURITY.md` e modelos de issue e de PR.

- **Proteções:** relato privado de vulnerabilidade, secret scanning com push protection e proteção da `main`. A `main` só recebe PR, sem aprovação obrigatória, sem force push e sem deleção, e a regra vale também para o administrador.
- **Abertas a contribuição:** nenhuma issue no momento. Como um cartão ganha issue espelho está no `CLAUDE.md`, em "Quadro do projeto".

## Para publicar

O caminho tem 9 ciclos, de C0 a C8, cada um com seu cartão na lista `Ciclos` do quadro. Os bloqueios mais graves:

- Cartões do C3 (backend seguro), no quadro.
- Conta pessoal na Play: o teste fechado exige 12 testadores por 14 dias seguidos.
