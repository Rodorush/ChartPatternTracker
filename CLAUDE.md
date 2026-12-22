# CLAUDE.md

Guia rápido para Claude Code (e outros agentes) trabalharem neste repositório de forma consistente. O detalhamento do produto vive em [`README.md`](README.md); este arquivo concentra **regras de execução**.

## O que é

App Android nativo (Kotlin + Jetpack Compose) que detecta padrões de candlestick em ativos da B3. Nasceu como TCC do IFSP e é **open source** (Apache-2.0), com contribuição externa por Pull Request ([`CONTRIBUTING.md`](CONTRIBUTING.md)). O aplicativo oficial, o backend Firebase e a monetização são do mantenedor (lançamento Beta na Google Play planejado).

## Stack rápida

- Kotlin 2.2 / JBR 21 no daemon do Gradle (`gradle/gradle-daemon-jvm.properties`) / Compose BOM 2025.06 / Material 3
- **Koin 4.1** (DI) — `di/AppModule.kt`
- **Room 2.7** (cache local) + **Firestore** + **Cloud Functions** + **Brapi API**
- Firebase Auth / App Check / Storage / Analytics
- Coil 2.7 para imagens

## Onde está o quê

- Detectores: `app/src/main/java/br/com/rodorush/chartpatterntracker/model/pattern/*Detector.kt` + `PatternDetectorRegistry.kt`
- Repositório principal: `model/CandlestickRepository.kt`
- Serviço Firestore: `model/FirestoreService.kt`
- ViewModels: `viewmodel/{Authentication,Chart,Screening}ViewModel.kt`
- Telas: `ui/screen/`
- DI: `di/AppModule.kt`, que também cria o único banco Room (`chart_pattern_db`)
- Providers (CompositionLocal — em rota para Koin via REFACT-05): `util/provider/`
- Strings i18n: `app/src/main/res/values{,-pt-rBR,-en-rUS,-es-rES}/strings.xml`
- Cloud Functions: `functions/updateCandlesticks.js` (velas) e `functions/listAssets.js` (lista de ativos), exportadas por `functions/index.js`. São o único caminho do app até a Brapi
- Regras do Firestore e do Storage: `firestore.rules` e `storage.rules`, declaradas no `firebase.json`

## Convenções deste repositório

- **Commits em PT-BR** seguindo Conventional Commits: `feat(pattern): ...`, `fix(chart): ...`, `refactor(app): ...`.
- **Strings de UI** sempre via `stringResource(R.string.*)` — três locales obrigatórios (pt-BR, en-US, es-ES).
- **Detectores**: 1 classe por padrão, sem herança; constantes de limite como `companion object` interno; comentário no topo da classe citando a fonte da regra (Nison, Bulkowski, etc.).
- **KDoc**: documentar com KDoc (`/** ... */`) os pontos que valem explicação — APIs públicas de ViewModels/Repositories/Services, regras de detecção, contratos de funções não óbvias, parâmetros com unidade/formato específico e efeitos colaterais. Usar tags (`@param`, `@return`, `@throws`) quando agregam informação que a assinatura não dá. Pular o trivial/autoexplicativo (getters, overrides óbvios, helpers de uma linha): KDoc redundante é ruído. Em PT-BR, coerente com o resto do código.
- **Test runner**: JUnit 4. Não introduzir Mockito, Turbine ou MockK sem decisão prévia.
- **Logs**: usar `br.com.rodorush.customlogs.Log` (`Log.d/w/e/i/v`) com `TAG` em `companion object` (em classes) ou `private const val TAG` no topo do arquivo (Composables/funções top-level). Nunca usar `android.util.Log` direto nem `kotlin.io.println` direto. Para debug rápido sem TAG, importar `br.com.rodorush.customlogs.println` (drop-in com TAG inferido do caller). Em release, `DEBUG`/`VERBOSE` são silenciados (incluindo o `println` da CustomLogs); `WARN`/`ERROR` com `Throwable` viram `recordException` no Crashlytics. Pares chave/valor passados ao final viram `setCustomKey` no Crashlytics — usar pra enriquecer contexto de erro (ticker, timeframe, etc.). **Erro sem `Throwable` não vira evento no Crashlytics**, só breadcrumb: para o erro aparecer no console, a chamada precisa levar a exceção. A library é externa — `io.github.rodorush:customlogs`, Apache-2.0, fonte em https://github.com/Rodorush/CustomLogs.

## Como rodar

- `./gradlew test` — testes unitários
- `./gradlew installDebug` — instalar no device
- `npm test` e `npm run lint` em `functions/` — testes e lint da Cloud Function (depois de `npm ci`). O deploy da função roda os dois antes, pelo `predeploy` do `firebase.json`, e para se um falha.
- `firebase deploy` sempre com `--only` (`hosting`, `functions`, `firestore`, `storage`): o `firebase.json` declara tudo, e o comando puro publica também as regras de produção. Ao mexer na função e no Firestore juntos, `--only firestore` vai antes, porque as regras escondem do cliente a cota que a função grava.
- Requer `local.properties` com `WEB_CLIENT_ID` (e `sdk.dir`). Sem a chave o build falha em `app/build.gradle.kts`. O token da Brapi não entra no build: é o segredo `BRAPI_TOKEN` das funções (README, passo 4).
- Requer `app/google-services.json` (não versionado).
- `./gradlew bundleRelease` (ou `assembleRelease`) — build de release com **R8/minify ligado**. Para sair **assinado**, requer `keystore.properties` na raiz (`storeFile`/`storePassword`/`keyAlias`/`keyPassword`, não versionado); sem o arquivo o release sai não assinado (fallback gracioso, build não quebra). App Check usa Play Integrity em release e o provedor de debug só no debug: cada tipo de build tem o seu `AppCheckProvider.kt` (`app/src/debug` e `app/src/release`), e a biblioteca de debug é `debugImplementation`, então nem a classe nem o registro dela vão no release. Keep rules de R8 vivem em `app/proguard-rules.pro`.

## Faça

- **Adicionar novo detector**:
  1. Criar classe em `model/pattern/`, implementando `PatternDetector`, com a regra e sua fonte (Nison/Bulkowski/etc.) documentadas em KDoc no topo da classe.
  2. Registrar em `PatternDetectorRegistry.init` com o ID numérico.
  3. Adicionar testes em `PatternDetectionTest.kt` (positivo, negativo limítrofe, boundary).
  4. Criar entrada do padrão no Firestore com nome/descrição/indicação/confiabilidade nos três locales, antes de publicar a versão que traz o detector: o app só usa a cópia local da lista quando ela tem todos os IDs do `PatternDetectorRegistry`, e sem o documento o passo 1 sem rede volta a esperar o servidor.
  5. Adicionar drawable do ícone do padrão.
- **Antes de logar dados**: filtrar tokens, payloads completos e PII.
- **Ao adicionar ou subir dependência que traga `.so`**: conferir que o pacote segue pronto para páginas de 16 KB, com `zipalign -c -P 16 -v 4` aprovado no APK e todo segmento LOAD das `.so` de 64 bits alinhado a 16384. A Play recusa atualização de app que não suporte 16 KB. A receita para esta bancada, sem NDK, está na skill `android-ambiente`.
- **Antes de marcar uma task como concluída**: rodar `./gradlew test`. Branch que toca `app/` ou `functions/`, antes de ir para `Em teste`: commitar; `/code-review <nível> main...HEAD` com o nível sempre digitado (sem ele, o comando reaproveita o último usado) — `medium` por padrão, `low` para diff pequeno só de UI; e `/revisao-pre-merge --card <id>`, que revisa em fork, sem o histórico da conversa. Corrigido algo, commitar e rodar `/revisao-pre-merge --rodada 2`, a última. O resumo dos dois vai no comentário do cartão.

## Não faça (regras endurecidas após auditoria de qualidade v1.0 → v1.1)

- **Nunca pôr token de serviço de terceiros, como o da Brapi, no `BuildConfig`, em resource ou em outra coisa que vá no pacote.** Tudo o que vai no APK ou no AAB se extrai dele, e nem `lateinit` nem R8 escondem o valor. O token fica no segredo da Cloud Function (`functions/secrets.js`), e o app chama a função. Nem o App Check de debug pede token no build: o SDK sorteia o segredo no aparelho (README, passo 2).
- **Nunca logar o token da Brapi**, nem objeto que o contenha, como o payload da chamada ou o erro do axios, que leva o token nos parâmetros: no log da função, só campos escolhidos. Já houve vazamento via `Log.d` em `CandlestickRepository`, e a regra existe para não acontecer de novo, em nível nenhum de log.
- **Nunca instanciar cliente de rede (como `Retrofit.Builder()`) ou `FirebaseFirestore.getInstance()` dentro de Composables.** I/O fica no ViewModel/Repository. `REFACT-04` ainda em aberto, mas a regra **já vale para código novo**.
- **Nunca usar `as` sem `?`** em payload de rede ou Firestore. Use `as?` + `filterIsInstance` ou desserialize com cuidado.
- **Nunca usar `!!`** quando `?.let { }`, `as?` ou `requireNotNull(...)` resolvem. `!!` em UI Compose é especialmente arriscado por causa de recomposição.
- **Não chamar `chartViewModel.fetchData` em loop**: cada chamada cancela a busca anterior ainda em curso e só a última publica o resultado, então o loop perde os pares do meio. Para screening em lote use `chartViewModel.runScreening(...)` que é `suspend` e retorna direto.
- **Não passar `{ navController.popBackStack() }` puro como voltar de tela.** Usar `navController.popBackStackFrom(entry)` (`navigation/AppNavHost.kt`), com a entrada que o bloco `composable` da rota recebe: o segundo toque de um toque duplo chega à tela que já está saindo, desempilha também a de baixo e deixa o `NavHost` vazio, com a tela em branco. Guarda pelo ciclo de vida (`dropUnlessResumed`) não serve: a tela com `BackHandler` repassa o Voltar do sistema ao mesmo callback, e ele seria engolido enquanto a tela ainda entra.
- **Não ligar botão novo a um `navigate` sem `launchSingleTop`.** O segundo toque de um toque duplo pode chegar antes de a tela nova cobrir a antiga e empilhar outra igual. Depois de cobrir, ele cai na tela nova, no que estiver sob o dedo: botão que encerra a sessão ou volta de tela e coincide com o que a abriu só responde com `entry.hasEntered()` (`navigation/AppNavHost.kt`), e só em tela sem `BackHandler`. Com ele, vale a regra de cima: o voltar fica no `popBackStackFrom`.
- **Não deixar tela sem `Scaffold` sem insets.** Com o edge-to-edge imposto, ela desenha sob as barras do sistema: o `Column` raiz leva `safeDrawingPadding()` e, se o conteúdo pode passar da altura da tela, `verticalScroll`. Com `Scaffold`, o `TopAppBar` e o `BottomAppBar` tratam os insets das barras, e o conteúdo precisa aplicar o `innerPadding`. O recorte da câmera, que em paisagem fica na lateral, sai uma vez só no `MainActivity`, em volta do `NavHost`: tela nova não o trata de novo.
- **Não guardar em `remember` o que o usuário digita ou abre.** Em tela a partir de 600dp o app gira mesmo com o `portrait` do manifesto, e o giro recria a Activity: texto, diálogo e menu aberto vão em `rememberSaveable`. Senha e outro segredo digitado ficam em `remember` e voltam vazios, e o fluxo que dependia deles volta ao passo que os pede.
- **Não liberar o WebView num `DisposableEffect` que lança coroutine.** O escopo do `rememberCoroutineScope` já está cancelado no `onDispose`, e o `launch` não roda: o `destroy()` vai no `onRelease` do `AndroidView`.
- **Não engolir `CancellationException`** com `try { ... } catch (_: Exception) {}` em coroutines — quebra cancelamento estrutural. Se realmente precisa engolir, capture `CancellationException` separadamente e re-lance.
- **Não enfraquecer teste para fazê-lo passar**: assert removido ou afrouxado, teste apagado ou com `@Ignore`, valor esperado mudado sem justificativa no próprio diff. Se o comportamento mudou de propósito, o motivo vai no commit ou no cartão.
- **Não criar arquivo de documentação** (READMEs paralelos, NOTES.md etc.) sem o usuário pedir explicitamente.

## Roadmap vivo

Catálogo de itens por ID, com prioridade e ordem sugerida, em [`ROADMAP.md`](ROADMAP.md). Antes de começar trabalho de fôlego: ler **Seção 1 (bugs conhecidos)** e **Seção 11 (refatoração arquitetural)** — a maior parte das próximas mudanças se encaixa lá. Marque `[x]` no mesmo PR que entrega o item; o andamento fica no quadro (seção abaixo). Estado corrente em [`docs/estado.md`](docs/estado.md).

## Quadro do projeto

Andamento, pontos, sprints e horas ficam no quadro privado do Trello: https://trello.com/b/7RGMFlGW. Operar pela skill `trello`, onde estão o script, as convenções e as métricas.

- Cada ciclo é uma sprint, com branch própria. O commit termina com `Refs: https://trello.com/c/<id>`.
- A `main` só recebe PR, e a proteção vale também para o administrador: push direto é recusado. A branch sobe com a credencial do `gh` e entra por `gh pr create` e `gh pr merge --merge`.
- No máximo 2 cartões em `Em andamento`.
- **Teste no celular é do Claude**, pelo `adb`, antes de o cartão ir para `Em teste`. O comentário diz o que foi observado em cada passo. O usuário só entra no passo que só ele pode fazer. O aparelho e o ambiente estão na skill `android-ambiente`, e as receitas próprias do CPT, nas memórias do projeto.
- Cartão terminado vai para `Em teste` com comentário dizendo o commit e como testar. Só vai para `Concluído` com o OK do usuário, e nesse momento entram as horas dele.
- Ao fechar um ciclo, gravar os números em `docs/sprints/ciclo-N.md`.
- Nenhum segredo entra em cartão. Os cartões descrevem falhas de segurança abertas, então convidar alguém para o quadro pede cuidado.
- O quadro é a gestão do mantenedor; a vitrine pública são as issues do GitHub. Só cartão **aberto a contribuição** ganha issue espelho (`help wanted` ou `good first issue`), com o link dela no cartão. Cartão de segurança, de monetização ou já em andamento não vira issue. Com o repositório público, falha de segurança aberta não é descrita em issue nem em arquivo versionado: fica no cartão.
