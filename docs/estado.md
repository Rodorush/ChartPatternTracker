# Estado do projeto

Retrato de 19/12/2026. Andamento, pontos e horas ficam no [quadro do Trello](https://trello.com/b/7RGMFlGW), que é privado.

## No ar

- **App:** fora da Play Store. O código está em `versionName 1.0.0` (`versionCode 100`), com `compileSdk` e `targetSdk` 36, o nível que a Play exige. O pacote está pronto para páginas de 16 KB. As únicas `.so` são do AndroidX (`graphics-path` e `datastore`) e têm os segmentos alinhados a 16 KB. O `zipalign -c -P 16` aprova os APKs, e o AAB pede à Play o alinhamento de 16 KB. Com o `targetSdk 36`, o Android 16 ignora o `portrait` do manifesto em telas a partir de 600dp de largura mínima, e o app gira em tablet e dobrável. Cada giro recria a Activity, e as telas guardam o que o usuário digitou ou abriu, menos a senha.
- **Site:** Política de Privacidade e Termos de Uso em `https://chartpatterntracker.web.app` (`/privacy`, `/terms` e âncora `#data-deletion`).
- **Backend:** projeto Firebase `chartpatterntracker`, no plano Blaze.
  - **Cloud Functions:** a `updateCandlesticks` e a `listAssets` (callable, 2ª geração, `nodejs22`, `us-central1`) rodam o código de `functions/` e são o único caminho do app até a Brapi. Quando a `updateCandlesticks` falha, o app serve a série vencida do Room; sem série, o par é falha. A `updateCandlesticks` só atende usuário logado, valida os parâmetros da chamada, roda com no máximo 5 instâncias, limita cada usuário a 300 chamadas por dia (UTC) e não grava o token da Brapi no log. As duas funções dividem um teto de 32 consultas à Brapi por dia (UTC), somando todos os usuários, em `rate_limits/global`: cada chamada da `updateCandlesticks` e cada página da `listAssets` contam uma. O número sai do plano do token (ver Bancada), e o motivo está no README, em [Cloud Functions](../README.md#cloud-functions). O token é o da própria função, no segredo `BRAPI_TOKEN` do Secret Manager, e o app não o manda na chamada. O item da Brapi sem data ou sem um dos quatro preços não é vela: a função não o grava nem o devolve. A recusa da Brapi por plano volta ao app como `failed-precondition`, e as 100 primeiras do dia de cada usuário não contam na cota, porque a função devolve a chamada. A recusa por cota esgotada ou pelo teto volta como `resource-exhausted`, com o motivo `daily-quota` e o prazo até a meia-noite UTC. Nas duas, o app serve a série que tem no Room, com o que a leitura do Firestore trouxe, marcada como desatualizada e fora do Crashlytics; sem série, o par é falha, e o gráfico diz o motivo. Até ser fechado, o app não chama mais a função nem lê o Firestore para o par recusado pelo plano, e, até o prazo da cota, não chama a função para par nenhum da mesma conta. Também não a chama para o par que já tem a vela do último pregão, lida depois do último fechamento (19:00 do pregão): fim de semana, feriado e o horário antes da abertura da B3 não pedem vela nova. Para o par que a função acabou de devolver sem velas, o app também não chama a função até o próximo fechamento. Durante o pregão, o par lido há menos que o intervalo de releitura também não volta à função; o intervalo e o custo dele na cota estão no README, em [Estratégia de cache em camadas](../README.md#estratégia-de-cache-em-camadas). A série lida com o pregão aberto é buscada mais uma vez depois do fechamento, e a vela fechada substitui a parcial no Room, venha a releitura da função ou do Firestore. Para isso, a função grava em cada vela o `fetchedAt`, o instante da consulta à Brapi. A resposta substitui no Firestore e no Room o trecho da série que cobre, e a vela que a Brapi deixou de devolver sai das duas camadas, como a vela transitória do fim do intradiário (horário da última cotação, quatro preços iguais, volume 0).
  - **Lista de ativos:** a `listAssets` junta as páginas do `/quote/list` da Brapi para a seleção de ativos e as Cotações, com o instante da leitura (`fetchedAt`), que as Cotações mostram como o horário do dado, ao lado do aviso de atraso de cerca de 30 min. Só atende usuário logado e não conta na cota diária do usuário, mas cada página pedida à Brapi conta no teto comum. A instância guarda a lista completa por 30 min e a falha, a recusa pelo teto ou a lista incompleta ou vazia por 1 min. O app guarda a última carga no aparelho para a seleção abrir sem rede e com o teto esgotado.
  - **Regras:** `firestore.rules` e `storage.rules` são o que está implantado. Exigem login para ler e bloqueiam toda escrita do cliente; quem grava é a Cloud Function. No Firestore, o cliente lê só `candlesticks` e `candlestick_patterns`; a cota por usuário e o teto comum, em `rate_limits`, ficam fora do alcance dele.
  - **Padrões:** `candlestick_patterns` tem os 10 padrões do `PatternDetectorRegistry`. A lista do app mostra só os que têm detector no registro.

## Ciclo atual

C4, app honesto: só mostrar o que funciona, com dados corretos. São 12 cartões, nesta ordem:

1. JSON do gráfico como objeto (mZUoaDbO): um nome de padrão com apóstrofo ou barra invertida não quebra o gráfico nem roda como JavaScript na página.
2. O `!!` que sobrou em `ChartPatternDetailScreen.kt` (ZOgPzVsm).
3. Textos fixos na interface (nuNEg0aE): "Erro ao carregar:", "Confiabilidade:" e o preço em "R$ %.2f".
4. Lista de padrões só com os que têm detector (F4WlhApP).
5. Aceite do aviso de risco fora do backup (EHaJuxlV). O aceite já é por conta.
6. Notícias e Indicadores fora do menu (f3jdRx1X).
7. "Cotações" no lugar de "Cotações em Tempo Real", com o horário do dado e o aviso de atraso (hbZtbcHI).
8. Toque duplo no Cadastre-se e no aceite do aviso, testado no aparelho (XaqoIPzh).
9. Ícone adaptativo (kBS4NC07).
10. "Não aceito" num cadastro novo: só sair da conta ou também apagá-la (xmW3HUCD). A decisão é do usuário.
11. Nomes dos padrões em EN e ES no Firestore (JFDgUMds).
12. Roteiro manual nos 3 idiomas, nos temas claro e escuro (PcQuXVAv), por último.

No Backlog, à espera do Y1hCfM2S, ficam o buc9Vsr4 (dividir o teto diário) e o kTDZ93Yo (limitar o tempo gráfico ao diário), que só volta se a fonte do diário mudar: o token atual libera todos os tempos.

Os registros dos ciclos fechados estão em [`docs/sprints/`](sprints/).

## Bancada

- **Build:** `test` (376 testes) e `assembleDebug` passam nesta máquina com AGP 9.5.1, Gradle 9.6.0 e a plataforma `android-36` do SDK, e os 30 testes instrumentados passam no aparelho.
- **Chaves:** o build lê do `local.properties` só o `WEB_CLIENT_ID`, preenchido com o client OAuth do tipo Web do `google-services.json`. O `BRAPI_TOKEN` fica no arquivo só como origem do segredo da função, e o build o ignora. O SHA-1 da chave de debug desta máquina está registrado no app Android do projeto Firebase. O segredo de debug do App Check do Galaxy não está cadastrado no Console: a troca volta `403 App attestation failed`, e o app segue com o token placeholder, o que só funciona enquanto nenhum serviço exige App Check.
- **Aparelho:** os testes rodam num Galaxy S26 FE (1080x2340, 450 dpi, Android 17), pelo cabo. Ele aparece no `adb devices` com a Depuração USB ligada e o Bloqueador automático desligado. Não há emulador, porque o PC não o sustenta. O tablet é o próprio aparelho com a densidade forçada (`adb shell wm density 280`, largura mínima de 617dp). Nenhum aparelho da bancada roda com página de 16 KB, e por isso os 16 KB são conferidos no pacote gerado.
- **Pendente no aparelho:** a conta com senha e Google vinculados, e a exclusão e a troca de e-mail no aparelho sem bloqueio de tela. Os dois caminhos têm testes de unidade. O detalhe de cada verificação feita fica no PR e no cartão da entrega.
- **Plano do token da Brapi:** gratuito, com 1.000 consultas em qualquer janela de 30 dias, 1 ativo por requisição e até 3 meses de histórico. As medições da bancada com o token gastam a mesma cota, fora do teto das funções; para medir horário de vela, a Brapi sem token basta, com os poucos tickers que ela atende, como PETR4 e VALE3.
  - Nenhum tempo é recusado: WEGE3 sai em todos, de `1m` a `1mo`, e ALUP4, SANB4, AAPL34, BOVA11 e AADA39 nos tempos testados (medido em 13/12/2026). Com este token, a recusa por plano não se provoca no aparelho.
  - O ativo sem negócios no período vem com 200 e sem velas, como SMAC e BRAX em `1d` (medido em 27/11/2026).
  - Alguns ETFs de renda fixa negociam, mas vêm com `open: null` em todos os itens: 10BK11, 3PRE11 e 5PRE11 no `1d`, e 10BK11 e 5PRE11 no `1wk`, enquanto o `1h` do 10BK11 vem completo (medido em 11/12/2026). Com o descarte, esses pares ficam sem velas.

## Próximo passo

Testar no aparelho o toque duplo no "Cadastre-se" do login e no aceite do aviso de risco, e pôr guarda onde a tela empilhar (XaqoIPzh). Quem comentar no post de abertura pedindo para testar o Beta entra na lista do cartão de testadores (RYQjL64K), no Backlog.

## Abertura do código

O repositório é público no GitHub, sob Apache-2.0, com `CONTRIBUTING.md`, `SECURITY.md` e modelos de issue e de PR.

- **Proteções:** relato privado de vulnerabilidade, secret scanning com push protection e proteção da `main`. A `main` só recebe PR, sem aprovação obrigatória, sem force push e sem deleção, e a regra vale também para o administrador.
- **Abertas a contribuição:** nenhuma issue no momento. Como um cartão ganha issue espelho está no `CLAUDE.md`, em "Quadro do projeto".

## Para publicar

O caminho tem 9 ciclos, de C0 a C8, cada um com seu cartão na lista `Ciclos` do quadro. Os bloqueios mais graves:

- O teto comum de 32 consultas à Brapi por dia: uma conta sozinha gasta o dia de todas, o que não aguenta os testadores do teste fechado (buc9Vsr4, à espera do Y1hCfM2S).
- Conta pessoal na Play: o teste fechado exige 12 testadores por 14 dias seguidos.
