# Ciclo 3: backend seguro

Registro de execução. Quadro: https://trello.com/b/7RGMFlGW, etiqueta `C3 Backend`. Cartão do ciclo: https://trello.com/c/vA3xCANy

## Resultado

| Início | Fim | Cartões | Pontos | Horas do usuário | Horas por ponto |
|---|---|---|---|---|---|
| 13/11/2026 | 15/12/2026 | 14/15 | 37/40 | 10,5 | 0,28 |

Pontos por semana: 8,1 no período inteiro. Só nos dias de dezembro, foram 97,5 (ver "Como ler estes números").

| Semana | Cartões | Pontos | Horas | Burnup |
|---|---|---|---|---|
| 2026-S46 | 5 | 9 | 3 | 9/40 |
| 2026-S50 | 3 | 6 | 2 | 15/40 |
| 2026-S51 | 6 | 22 | 5,5 | 37/40 |

| Quem | Cartões | Pontos | Horas do usuário |
|---|---|---|---|
| Claude | 11 | 33 | 9 |
| Rodolfo | 2 | 2 | 1 |
| Juntos | 1 | 2 | 0,5 |

## Cartões

| Cartão | Quem | Pts | Horas | Concluído em |
|---|---|---|---|---|
| [Gerar o novo token da Brapi e revogar o antigo](https://trello.com/c/6DjBll0Q) | Rodolfo | 1 | 0,5 | 13/11 22:15 |
| [Exigir login, validar entrada e parar de logar o token](https://trello.com/c/EGrrZKqD) | Claude | 3 | 0,5 | 13/11 22:15 |
| [Versionar e revisar as regras do Firestore](https://trello.com/c/7kYoOw4m) | Juntos | 2 | 0,5 | 13/11 22:15 |
| [Criar alerta de orçamento no Google Cloud](https://trello.com/c/RG5tGD54) | Rodolfo | 1 | 0,5 | 13/11 22:15 |
| [Limitar a updateCandlesticks: maxInstances e cota por usuário](https://trello.com/c/t2mYGU0w) | Claude | 2 | 1 | 15/11 09:15 |
| [Versionar o projeto de functions](https://trello.com/c/N21G1NWG) | Claude | 1 | 1 | 13/12 19:22 |
| [Migrar a função para 2ª geração com Secret Manager](https://trello.com/c/5AGmYoCL) | Claude | 3 | 0,5 | 13/12 20:29 |
| [Devolver a cota quando a Brapi recusa o intervalo pelo plano](https://trello.com/c/Ua3PyApJ) | Claude | 2 | 0,5 | 13/12 20:29 |
| [Tratar no app a recusa por cota da updateCandlesticks](https://trello.com/c/6fYf5ieF) | Claude | 2 | 0,5 | 14/12 10:01 |
| [Devolver na recusa por plano as velas que já estão no Room ou no Firestore](https://trello.com/c/8HTOsIM3) | Claude | 2 | 0,5 | 14/12 10:01 |
| [Levar as chamadas diretas à Brapi para o servidor](https://trello.com/c/w4ZUHSfs) | Claude | 8 | 2 | 14/12 17:19 |
| [Teto diário global de chamadas da updateCandlesticks](https://trello.com/c/Raka6kc3) | Claude | 5 | 0,5 | 14/12 19:39 |
| [Remover BuildConfig.BRAPI_TOKEN do app](https://trello.com/c/kQAHGuhS) | Claude | 2 | 1 | 15/12 11:32 |
| [Deixar App Check debug e token de debug só no build de debug](https://trello.com/c/UnKPJLek) | Claude | 3 | 1 | 15/12 19:12 |

Fora do ciclo: [Dividir o teto diário no plano grátis: lista e cota por conta](https://trello.com/c/buc9Vsr4) (Claude, 3 pts), no Backlog. Ele espera o Y1hCfM2S: se o diário vier das séries históricas da B3, os números dele mudam.

Horários no fuso de Brasília (UTC−3).

## Como ler estes números

- **Escopo:**
  - Os 5 cartões de novembro (9 pontos) foram o mínimo para abrir o repositório, entregues antes da abertura formal do ciclo.
  - A abertura, em 13/12, trouxe 8 cartões e 23 pontos.
  - Depois entraram o Raka6kc3 (o teto global) e o buc9Vsr4. O buc9Vsr4 ficou no Backlog.
  - Três estimativas mudaram, cada uma com o motivo no cartão. N21G1NWG foi de 2 para 1 e 5AGmYoCL de 5 para 3, porque parte do trabalho já estava feita. Raka6kc3 foi de 3 para 5, porque o teto passou a ser comum às duas funções.
- **Horas:** são só as do usuário. O tempo do Claude não é medido; os cartões do Claude trazem as horas que o usuário informou para eles.
- **Tempo de ciclo:** a média é de 0,11 dia, nos 12 cartões que passaram por `Em andamento`. O mais longo, com 0,52 dia, é o t2mYGU0w (limite de instâncias e cota por usuário).
- **Pontos por semana:** o período inteiro tem 32 dias, com uma pausa de quatro semanas entre novembro e dezembro, e os 8,1 subestimam o ritmo. Os 97,5 de dezembro vêm de 28 pontos em 2 dias corridos, e a projeção para a semana infla o número. Para comparar ritmo, use as horas por ponto.

## Achados

- **Mínimo para abrir o código** (branch `fix/ciclo-3-minimo-para-abrir`): o token antigo foi revogado e há alerta de orçamento no Google Cloud. A função passou a exigir login e a validar a entrada, e o log deixou de trazer o token. As regras do Firestore bloqueiam toda escrita do cliente.
- **Limites da função** ([PR #92](https://github.com/Rodorush/ChartPatternTracker/pull/92)): no máximo 5 instâncias e uma cota diária por usuário.
- **Functions versionadas e reimplantáveis** ([PR #162](https://github.com/Rodorush/ChartPatternTracker/pull/162)): o deploy sai de um clone limpo, com teste e lint no `predeploy`.
- **Token no Secret Manager** ([PR #163](https://github.com/Rodorush/ChartPatternTracker/pull/163)): o token da Brapi é o segredo `BRAPI_TOKEN` da função, e o app não o manda mais. A recusa por plano devolve a cota, até 100 por dia.
- **Recusas sem perder velas** ([PR #165](https://github.com/Rodorush/ChartPatternTracker/pull/165)): na recusa por cota ou por plano, o app serve a série do Room e do Firestore, marcada como desatualizada. A cota esgotada vale só para a mesma conta.
- **Brapi só pelo servidor** ([PR #167](https://github.com/Rodorush/ChartPatternTracker/pull/167)): a lista de ativos vem da callable `listAssets`. Saíram a fonte direta de velas e a opção Fonte de Dados das Configurações.
- **Teto global** ([PR #169](https://github.com/Rodorush/ChartPatternTracker/pull/169)): as duas funções dividem 32 consultas à Brapi por dia, tiradas do plano gratuito do token.
- **Token fora do pacote** ([PR #171](https://github.com/Rodorush/ChartPatternTracker/pull/171)): o build não lê o `BRAPI_TOKEN`, e nem o nome nem o valor aparecem no AAB de release.
- **App Check por tipo de build** ([PR #173](https://github.com/Rodorush/ChartPatternTracker/pull/173)): o release não leva o provedor de debug, e o build não tem mais token de debug, que o SDK nunca lia.
- **Segredo de debug fora do Console:**
  - No Galaxy, a troca do segredo de debug por token do App Check volta `403 App attestation failed`, igual no build anterior, e o app segue com o token placeholder.
  - O aviso de App Check inválido que o cartão w4ZUHSfs atribuiu ao token `REPLACE_ME` tem essa causa.
  - O cadastro do segredo é pré-requisito do sOZoFc4a (App Check obrigatório).
- **Critérios de fechamento:**
  - Token fora do AAB de release: provado pelo PR #171.
  - Chamada sem login recusada e token antigo revogado: já marcados no cartão do ciclo.
  - Fluxo de ponta a ponta: provado no aparelho. No w4ZUHSfs, a varredura WEGE3 em 1h e no Diário pela função achou um Engolfo de Baixa, e o gráfico abriu do resultado. No PR #171, o Diário de ABEV3 e BBDC3 veio pela função. No PR #173, as Cotações vieram pela `listAssets`.
- **Não verificado:**
  - o release assinado no aparelho, porque não há `keystore.properties` na bancada (C5);
  - o Play Integrity de verdade, que só responde para o app instalado pela Play.
