# Estado do projeto

Retrato de 11/12/2026. Andamento, pontos e horas ficam no [quadro do Trello](https://trello.com/b/7RGMFlGW), que é privado.

## No ar

- **App:** fora da Play Store. O código está em `versionName 1.0.0` (`versionCode 100`), com `targetSdk 35`, que a Play recusa, porque a exigência atual é 36.
- **Site:** Política de Privacidade e Termos de Uso em `https://chartpatterntracker.web.app` (`/privacy`, `/terms` e âncora `#data-deletion`).
- **Backend:** projeto Firebase `chartpatterntracker`, no plano Blaze.
  - **Cloud Function:** a `updateCandlesticks` (callable, 2ª geração, `nodejs22`, `us-central1`) roda o código de `functions/`. Só atende usuário logado, valida os parâmetros da chamada, roda com no máximo 5 instâncias, limita cada usuário a 300 chamadas por dia e não grava o token da Brapi no log. O item da Brapi sem data ou sem um dos quatro preços não é vela: a função não o grava nem o devolve, e a Brapi direta, no app, também o descarta. A recusa da Brapi por plano volta ao app como `failed-precondition`, e o app a trata como falha esperada do par, fora do Crashlytics. Até ser fechado, o app não chama mais a função para o par recusado, para não gastar cota. Também não a chama para o par que já tem a vela do último pregão, lida depois do último fechamento (19:00 do pregão): fim de semana, feriado e o horário antes da abertura da B3 não pedem vela nova. Para o par que a função acabou de devolver sem velas, o app também não chama a função até o próximo fechamento, nem consulta a Brapi direta. Durante o pregão, o par lido há menos que o intervalo de releitura também não volta à função; o intervalo e o custo dele na cota estão no README, em [Estratégia de cache em camadas](../README.md#estratégia-de-cache-em-camadas). A série lida com o pregão aberto é buscada mais uma vez depois do fechamento, e a vela fechada substitui a parcial no Room, venha a releitura da função ou do Firestore. Para isso, a função grava em cada vela o `fetchedAt`, o instante da consulta à Brapi. A resposta substitui no Firestore e no Room o trecho da série que cobre, e a vela que a Brapi deixou de devolver sai das duas camadas, como a vela transitória do fim do intradiário (horário da última cotação, quatro preços iguais, volume 0).
  - **Regras:** `firestore.rules` e `storage.rules` são o que está implantado. Exigem login para ler e bloqueiam toda escrita do cliente; quem grava é a Cloud Function. No Firestore, o cliente lê só `candlesticks` e `candlestick_patterns`; a cota por usuário, em `rate_limits`, fica fora do alcance dele.
  - **Padrões:** `candlestick_patterns` tem os 10 padrões do `PatternDetectorRegistry`.

## Ciclo atual

**C1, bancada e diagnóstico**, aberto (etiqueta `C1 Bancada`). O build fecha nesta máquina: `test` (334 testes) e `assembleDebug` passam com AGP 9.5.1 e Gradle 9.6.0, e os 10 testes instrumentados passam no aparelho. No `local.properties`, `BRAPI_TOKEN` e `WEB_CLIENT_ID` estão preenchidos: a Brapi responde 200 para WEGE3, e o `WEB_CLIENT_ID` é o client OAuth do tipo Web do `google-services.json`. O login com Google só funciona com o SHA-1 da chave de debug da máquina registrado no app Android do projeto Firebase (`firebase apps:android:sha:create`) e o `google-services.json` baixado depois disso; o desta máquina está registrado. O `FIREBASE_APP_CHECK_DEBUG_TOKEN` segue `REPLACE_ME`. Os testes rodam no aparelho físico, um Galaxy S26 FE (1080x2340, 450 dpi, Android 17), pelo cabo: ele aparece no `adb devices` com a Depuração USB ligada e o Bloqueador automático desligado. Não há emulador, porque o PC não o sustenta. Passaram no aparelho o login por senha e pelo Google, a sessão salva, o aviso de risco, a varredura no Diário, o gráfico e o fluxo de conta do Perfil: troca de nome, senha e e-mail e exclusão, com a reautenticação pelo provedor da sessão e, antes da exclusão e da troca de e-mail, o bloqueio de tela do aparelho. No aparelho sem bloqueio, as duas seguem sem ele; esse caminho tem teste de unidade e não passou no aparelho. O detalhe de cada verificação fica no PR e no cartão da entrega. A conta com senha e Google vinculados ainda não passou no aparelho; a escolha do provedor nesse caso tem testes de unidade. O que o plano do token da Brapi entrega depende do ativo (medido em 15/11/2026): PETR4 e VALE3 saem em `1h`, `1d` e `1wk`, e WEGE3 só em `1d`. Nos tempos recusados, a Brapi responde 400. Para o ativo sem negócios no período, responde 200 sem velas, como SMAC e BRAX em `1d` (medido em 27/11/2026). Alguns ETFs de renda fixa negociam, mas vêm com `open: null` em todos os itens: 10BK11, 3PRE11 e 5PRE11 no `1d`, e 10BK11 e 5PRE11 no `1wk`, enquanto o `1h` do 10BK11 vem completo (medido em 11/12/2026). Com o descarte, esses pares ficam sem velas. A tela de resultados avisa, em avisos separados, quais pares de ativo e tempo falharam e quais vieram sem velas. Os defeitos do percurso são cartões de 1 ou 2 pontos no quadro. Os registros dos ciclos fechados estão em [`docs/sprints/`](sprints/).

## Próximo passo

Fechar o C1. Os cartões que restam em `Ciclo atual` são espelho das issues abertas a contribuição (seção abaixo), e o mantenedor os resolve, dois por PR, atribuindo a issue a si antes de começar. Com eles concluídos, gravar o registro do ciclo em `docs/sprints/` e abrir o C2. Quem comentar no post de abertura pedindo para testar o Beta entra na lista do cartão de testadores (RYQjL64K), no Backlog.

## Abertura do código

O repositório é público no GitHub, sob Apache-2.0, com `CONTRIBUTING.md`, `SECURITY.md` e modelos de issue e de PR.

- **Proteções:** relato privado de vulnerabilidade, secret scanning com push protection e proteção da `main`. A `main` só recebe PR, sem aprovação obrigatória, sem force push e sem deleção, e a regra vale também para o administrador.
- **Abertas a contribuição:** as issues #82 a #84 e #87 (`good first issue`), espelhos de cartões de `Ciclo atual`, com o link no cartão.

## Para publicar

O caminho tem 9 ciclos, de C0 a C8, cada um com seu cartão na lista `Ciclos` do quadro. Os bloqueios mais graves:

- `targetSdk 35`, recusado pela Play.
- Cartões do C3 (backend seguro), no quadro.
- Conta pessoal na Play: o teste fechado exige 12 testadores por 14 dias seguidos.
