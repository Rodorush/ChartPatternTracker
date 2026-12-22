# ChartPatternTracker — Rastreador de Padrões Gráficos

> Automatizando a busca por padrões gráficos no mercado financeiro.

[![Android](https://img.shields.io/badge/Android-API%2028%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-2025.06-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Firebase](https://img.shields.io/badge/Firebase-BoM%2033.16-FFCA28?logo=firebase&logoColor=black)](https://firebase.google.com)
[![Material 3](https://img.shields.io/badge/Material-3-757575?logo=materialdesign&logoColor=white)](https://m3.material.io)
[![Licença](https://img.shields.io/badge/Licen%C3%A7a-Apache%202.0-blue)](LICENSE)

---

## Sumário

1. [Sobre o projeto](#sobre-o-projeto)
2. [Demonstração](#demonstração)
3. [Funcionalidades](#funcionalidades)
4. [Padrões de candlestick suportados](#padrões-de-candlestick-suportados)
5. [Arquitetura](#arquitetura)
6. [Fluxo de dados](#fluxo-de-dados)
7. [Stack tecnológico](#stack-tecnológico)
8. [Pré-requisitos](#pré-requisitos)
9. [Configuração e instalação](#configuração-e-instalação)
10. [Estrutura do repositório](#estrutura-do-repositório)
11. [Cloud Functions](#cloud-functions)
12. [Internacionalização](#internacionalização)
13. [Testes](#testes)
14. [Identidade visual](#identidade-visual)
15. [Segurança e privacidade](#segurança-e-privacidade)
16. [Limitações conhecidas](#limitações-conhecidas)
17. [Como contribuir](#como-contribuir)
18. [Licença](#licença)
19. [Autor](#autor)
20. [Referências do TCC](#referências-do-tcc)

---

## Sobre o projeto

O **ChartPatternTracker** é um aplicativo Android nativo, escrito em Kotlin com Jetpack Compose, que automatiza a detecção de **padrões de candlestick** em ativos do mercado financeiro brasileiro (B3) e exibe gráficos interativos para apoiar a tomada de decisão de traders.

A ideia tem duas etapas acadêmicas, ambas no **Instituto Federal de São Paulo (IFSP) — Campus São Carlos**, do mesmo autor, **Rodolfo Pereira de Andrade**:

1. **Graduação** — Tecnologia em Análise e Desenvolvimento de Sistemas (2011–2015), orientador **Prof. Danilo Moschetto**: o TCC *"Plugin Rastreador de Padrões Gráficos para a Plataforma Metatrader 5"*, escrito em MQL5, que evoluiu para o projeto CustomScreener.
2. **Pós-graduação** — Especialização em Desenvolvimento de Sistemas para Dispositivos Móveis (2023–2025), orientador **Prof. Dr. Pedro Nobile**, com o Prof. Danilo Moschetto na banca: o TCC levou a ideia para **Android**, e é dele que nasce este repositório.

Hoje é um **projeto open source**, sob a [Apache License 2.0](LICENSE) e aberto a contribuições (ver [Como contribuir](#como-contribuir)), com lançamento Beta do aplicativo oficial planejado na Google Play. O rumo está no [`ROADMAP.md`](ROADMAP.md).

### O problema

Traders precisam monitorar dezenas de ativos simultaneamente em diferentes timeframes para identificar padrões de candlestick. Fazer isso manualmente é lento, cansativo e sujeito a erros — e a maioria das soluções existentes vive em plataformas web ou em scripts complexos.

### A proposta de valor

- **App mobile nativo** com varredura automática de padrões em múltiplos ativos e timeframes.
- **Jornada guiada** em três passos simples: escolher padrões → escolher ativos → escolher timeframes.
- **Visualização interativa** dos resultados com gráfico de candlestick e marcação dos padrões.
- **Modo offline** com cache em duas camadas (Room + Firestore) para uso sem internet.

### Público-alvo

- **Traders iniciantes** — aprendizado guiado, descrições visuais dos padrões e interface didática.
- **Traders experientes** — agilidade, automação e varredura em lote para múltiplos ativos.

---

## Demonstração

A varredura em três passos e o que ela devolve:

| 1. Padrões | 2. Ativos | 3. Tempos gráficos |
|:---:|:---:|:---:|
| <img src="docs/screenshots/padroes.png" width="240" alt="Lista dos 10 padrões de candlestick, todos selecionados, com o desenho de cada um"> | <img src="docs/screenshots/ativos.png" width="240" alt="Busca de ativos da B3 com logos, com BBAS3 selecionado"> | <img src="docs/screenshots/tempos.png" width="240" alt="Lista de tempos gráficos, com o Diário selecionado"> |
| Escolha múltipla com busca | Tickers da B3 com logos | Um ou vários intervalos |

| Resultados | Gráfico |
|:---:|:---:|
| <img src="docs/screenshots/resultados.png" width="240" alt="Padrões encontrados por ativo e tempo gráfico, com a confiabilidade e a direção da reversão"> | <img src="docs/screenshots/grafico.png" width="240" alt="Gráfico de candlestick do BBAS3 no diário, com o padrão Três Fora de Alta destacado"> |
| Ocorrências com confiabilidade e direção | Candlestick interativo com o padrão destacado |

---

## Funcionalidades

### Autenticação
- Login com **e-mail e senha** (Firebase Authentication).
- Login com **Google Sign-In** (OAuth 2.0).
- Cadastro de novos usuários.
- Sessão lembrada: com o login salvo, o app abre direto no menu, também sem rede. Voltar no menu deixa o app em segundo plano, e o ícone devolve o menu como estava.
- Sessão encerrada fora do app (conta excluída ou desativada, senha trocada em outro aparelho) leva de volta ao login. No menu, o app só percebe o fim da sessão quando renova o token de acesso, que vale 1 h. Na tela Confirme seu e-mail, ele percebe ao voltar para ela ou com um toque em Já verifiquei ou em Reenviar.
- Logout com limpeza de sessão Google.
- Aviso de risco e aceite dos Termos de Uso e da Política de Privacidade uma vez por conta no aparelho: a mesma conta não o vê de novo depois de sair e entrar, e uma conta nova, inclusive a recriada depois de uma exclusão, vê. O registro fica fora do backup: quem reinstala o app ou troca de aparelho vê o aviso de novo, e a opção de mostrar só os padrões recentes volta ao padrão.

### Catálogo de padrões
- 10 detectores de padrões implementados (registro extensível via `PatternDetectorRegistry`).
- Metadados multilíngues por padrão (nome, descrição, indicação, confiabilidade).
- Busca em tempo real e seleção múltipla.

### Seleção de ativos
- Listagem dinâmica de ativos da B3 via API **Brapi**.
- O nome de cada ativo é o `name` do `/quote/list`, o mesmo na seleção e nos resultados da varredura. Quando a Brapi devolve o ticker nesse campo, como na maioria dos BDRs, aparece só o ticker. O `shortName` da cotação individual vem igual ao ticker, por isso o app não o usa.
- Logos carregados sob demanda (Coil).

### Timeframes
- Lista com os intervalos que a Brapi conhece: 1m, 2m, 5m, 15m, 30m, 1h, 1d, 1wk, 1mo.
- Quais deles respondem depende do plano do token da Brapi e do ativo; o que o token da bancada entrega está medido em [`docs/estado.md`](docs/estado.md). Na tela de resultados, o par ativo e tempo que falha aparece em um aviso, e o que volta sem velas, em outro.
- Seleção múltipla para varredura em lote.

### Rastreamento (screening)
- Wizard de **três passos**: padrões → ativos → timeframes.
- As marcações e a busca de um passo aberto sobrevivem à troca de tema, de idioma ou do tamanho da fonte, que recria a tela.
- Detecção paralela em corrotinas (`Dispatchers.Default`).
- A detecção só considera velas fechadas (`model/ClosedCandles.kt`). Fica de fora a vela do período em andamento: a do dia até as 19:00, e a da semana e a do mês até as 19:00 do último pregão delas. No intradiário, fica de fora a última vela do pregão, até que o pregão feche às 19:00 ou uma releitura traga a vela seguinte. Essa vela pode estar em formação, ou ter sido lida pela metade numa série que o cache ainda segura. Também fica de fora a vela transitória do fim do intradiário ([Estratégia de cache em camadas](#estratégia-de-cache-em-camadas)). Assim, o padrão não some na releitura quando a vela fechada substitui a parcial. A exceção é a série vencida do Room, que a tela já avisa.
- Resultados com indicação visual de tendência (alta/baixa, continuação/reversão) e estrelas de confiabilidade.
- O botão de buscar de novo, na barra inferior dos resultados, refaz a varredura com a mesma seleção, como depois de uma falha passageira de rede. O par que falhar de novo volta ao aviso, mesmo que o aviso tenha sido fechado.

### Visualização de gráfico
- Gráfico de candlestick interativo (`ChartDetailScreen`).
- 90 dias de histórico OHLCV.
- Marcação automática das ocorrências detectadas. O gráfico mostra também a vela em formação e a transitória, sem destaque nelas.
- Sem série para mostrar, um aviso no idioma do app diz o motivo: a série veio sem velas, o plano do token da Brapi não libera o tempo gráfico para o ativo, ou nenhuma fonte respondeu.

### Cotações
- Tela `QuotesScreen` com o último preço e a variação dos ativos da B3, em reais no formato do idioma do app. O toque numa linha abre o gráfico diário do ativo.
- Abaixo do título, o horário em que a `listAssets` leu a lista da Brapi (só a hora quando é de hoje, data e hora quando é de outro dia) e o aviso de atraso de cerca de 30 min, o do plano gratuito do token. A Brapi pede que a cotação dos planos públicos não seja chamada de tempo real e venha com o horário do dado. O `/quote/list` não traz horário por item, então vale o da leitura. Sem o horário na resposta, a tela mostra só o aviso.

### Configurações
- Modo de exibição de padrões (todos vs. apenas recentes). O "apenas recentes" mostra o padrão que termina na última vela fechada.
- Persistência via `SharedPreferences`.

### Internacionalização
- **Português (pt-BR)** — idioma principal.
- **Inglês (en-US)**.
- **Espanhol (es-ES)**.

### Outros
- Tema **claro/escuro** automático (Material 3).
- **Splash screen** nativa.
- **Suporte offline** com cache do Firestore e Room.
- **Firebase App Check** para proteger chamadas ao backend.

---

## Padrões de candlestick suportados

A detecção é orquestrada pelo `PatternDetectorRegistry`, que registra implementações da interface `PatternDetector`. As regras de cada padrão foram validadas contra a literatura técnica clássica (Steve Nison, *Japanese Candlestick Charting Techniques*; Thomas Bulkowski, *Encyclopedia of Candlestick Charts*) e estão documentadas em comentário no topo de cada `*Detector.kt`. Os detectores atualmente registrados são:

| ID | Padrão | Tipo | Velas |
|----|--------|------|-------|
| 1  | Abandoned Baby Bearish | Reversão de baixa | 3 |
| 9  | Bearish Engulfing | Reversão de baixa | 2 |
| 10 | Evening Doji Star | Reversão de baixa | 3 |
| 11 | Evening Star | Reversão de baixa | 3 |
| 24 | Three Outside Down | Reversão de baixa | 3 |
| 43 | Bullish Doji Star | Reversão de alta | 3 |
| 46 | Bullish Hammer | Reversão de alta | 1 |
| 48 | Harami Bullish | Reversão de alta | 2 |
| 49 | Harami Cross | Reversão | 2 |
| 58 | Three Outside Up | Reversão de alta | 3 |

> O catálogo conceitual completo (vide pasta `Padrões/` dos artefatos do TCC) prevê **mais de 70 padrões**. Adicionar novos é simples: basta criar uma nova classe que implemente `PatternDetector` e registrá-la em `PatternDetectorRegistry`.

---

## Arquitetura

O projeto segue **MVVM + Clean Architecture**, com injeção de dependências via **Koin** e estado reativo via **StateFlow**.

```
┌──────────────────────────────────────────────────────────┐
│                  PRESENTATION (UI)                       │
│  Jetpack Compose Screens  ←→  ViewModels (StateFlow)     │
│  • LoginScreen                • AuthenticationViewModel  │
│  • MainScreen                 • ChartViewModel           │
│  • SelectChartPatternScreen   • ScreeningViewModel       │
│  • SelectAssetScreen                                     │
│  • SelectTimeFrameScreen                                 │
│  • ScreeningResultsScreen                                │
│  • ChartDetailScreen                                     │
│  • QuotesScreen                                          │
│  • SettingsScreen                                        │
└──────────────────────────┬───────────────────────────────┘
                           ↓ (Koin DI)
┌──────────────────────────────────────────────────────────┐
│                    DOMAIN (Lógica)                       │
│  • PatternDetector (interface)                           │
│  • PatternDetectorRegistry (Strategy)                    │
│  • CandlestickRepository                                 │
│  • AuthProvider / PatternProvider                        │
└──────────────────────────┬───────────────────────────────┘
                           ↓
┌──────────────────────────────────────────────────────────┐
│                  DATA (Persistência e APIs)              │
│  ┌──────────────────────┐    ┌──────────────────────┐    │
│  │ LOCAL                │    │ REMOTO               │    │
│  │ • Room (SQLite)      │    │ • Firestore          │    │
│  │ • SharedPreferences  │    │ • Cloud Functions    │    │
│  │                      │    │ • Brapi API (pelas   │    │
│  │                      │    │   Cloud Functions)   │    │
│  └──────────────────────┘    └──────────────────────┘    │
└──────────────────────────────────────────────────────────┘
```

### Pacotes principais

```
br.com.rodorush.chartpatterntracker/
├── activity/         AuthenticationActivity, MainActivity
├── viewmodel/        AuthenticationViewModel, ChartViewModel, ScreeningViewModel
├── model/            Candlestick, CandlestickEntity, PatternItem,
│                     ScreeningResult, TimeFrameItem, FirestoreService,
│                     CandlestickRepository, AppDatabase
│   └── pattern/      PatternDetector, PatternDetectorRegistry,
│                     <Padrão>Detector.kt (10 implementações)
├── api/              QuoteListResponse, StockQuote (lista de ativos)
├── ui/
│   ├── screen/       Telas Compose (autenticação, main, screening, gráficos)
│   ├── component/    Componentes reutilizáveis
│   └── theme/        Color, Theme, Type (Material 3)
├── navigation/       NavigationRoutes, AppNavHost, AuthenticationNavHost
├── util/             CompositionsLocal, LoadPatternImage
│   └── provider/     FirebaseAuthProvider, FirebasePatternProvider,
│                     FirebaseAssetsProvider, mock/
├── di/               AppModule (Koin)
└── ChartPatternApplication.kt
```

---

## Fluxo de dados

```mermaid
flowchart TD
    U[Usuário] --> SP[SelectChartPatternScreen]
    SP --> SA[SelectAssetScreen]
    SA --> ST[SelectTimeFrameScreen]
    ST --> VM[ScreeningViewModel.startScreening]
    VM --> R[CandlestickRepository.fetchData]
    R --> ROOM{Cache Room\nfresco?}
    ROOM -->|sim| DET[PatternDetectorRegistry.detect]
    ROOM -->|não| FS{Firestore\nfresco?}
    FS -->|sim| SAVE_R[Salva em Room]
    FS -->|não| CF[Cloud Function\nupdateCandlesticks]
    CF --> BRAPI[Brapi API]
    BRAPI --> CF
    CF --> SAVE_F[Salva em Firestore]
    SAVE_F --> SAVE_R
    SAVE_R --> DET
    DET --> RES[ScreeningResultsScreen]
    RES --> CD[ChartDetailScreen]
```

### Estratégia de cache em camadas

1. **Room** (mais rápido, local) — primeira parada.
2. **Firestore offline cache** — segunda parada, transparente.
3. **Firestore remoto** — sincronização entre dispositivos.
4. **Cloud Function `updateCandlesticks`** — busca dados frescos.
5. **Brapi API** — fonte primária de OHLCV.
6. **Room vencido** — último recurso, quando nenhuma fonte responde (sem rede, função fora do ar), quando a função recusa o par pelo plano ou pela cota, ou quando a busca de um par passa do tempo limite da varredura. Na recusa, o Room já tem o que a leitura do Firestore trouxe. A série que perdeu a validade ainda é servida, e a tela de resultados e o gráfico avisam que ela pode estar desatualizada. A cadeia de fontes está em `viewmodel/SeriesLoader.kt`.

A série em cache vale enquanto cumprir duas condições, decididas em `model/CandleFreshness.kt`:

- **Nenhum pregão da B3 abriu depois do período da última vela:** o dia, a semana no `1wk` e o mês no `1mo`. Fim de semana, feriado e o horário antes da abertura não contam, então a vela do último pregão basta e a Cloud Function não é chamada à toa.
- **Ela foi lida da Brapi depois do último fechamento.** A Brapi devolve a vela do período em andamento, então a série lida com o pregão aberto traz uma vela parcial: a última no `1d`, no `1wk` e no `1mo` e, no intradiário, a penúltima, antes da vela transitória descrita abaixo. Depois do fechamento a série é buscada mais uma vez, e a vela fechada substitui a parcial no Room, venha a releitura da função ou do Firestore. Por isso `1wk` e `1mo` também são buscados uma vez por pregão.

Durante o pregão, a série lida nele vale também por um intervalo de releitura, mesmo sem a vela nova: a duração da vela no intradiário, com mínimo de 15 min, e 15 min no `1d`, no `1wk` e no `1mo`. Assim a função não é chamada em toda busca do par cuja leitura não trouxe a vela do dia: a Brapi publica a vela diária cerca de 1h10 depois da abertura, e o ativo sem negócio não ganha vela. No intradiário, a vela do dia não basta: passado o intervalo, a série é buscada de novo e ganha as velas novas. Cada releitura desconta 1 da cota diária de 300 chamadas e do teto diário de consultas à Brapi, comum a todos os usuários (ver [Cloud Functions](#cloud-functions)): quem busca o mesmo par sem parar, das 10:00 às 19:00, gasta nele até 9 chamadas no 1h e até 36 no 15m ou menos, e também no `1d`, no `1wk` e no `1mo` do ativo que passa o dia sem negócio. O `1d`, o `1wk` e o `1mo` ficam com a vela do período, em formação, até o fechamento, e a detecção de padrões não a considera. Para o app, o pregão vai da abertura às 19:00, então entre o fim da negociação e as 19:00 o intradiário ainda é relido a cada intervalo. O intervalo conta do instante da leitura, que é a hora do servidor da função. Para que, durante o pregão, ele não dependa do relógio do aparelho estar certo, o app também lembra, enquanto está aberto, a hora da última chamada que trouxe velas de cada par, no relógio do aparelho (`model/RecentCalls.kt`).

A série que a Cloud Function devolve sem velas não entra em nenhuma camada. É a do ativo sem negócios no período e a do par cujos itens a Brapi manda sem preço, que a função descarta, como o `open: null` de todos os itens do `1d` e do `1wk` de alguns ETFs de renda fixa. O app lembra o par enquanto está aberto e não chama a função de novo até o próximo fechamento (`model/EmptyPairs.kt`).

A resposta substitui, no Firestore e no Room, o trecho da série que cobre: a vela de mesmo horário é regravada, e a que não veio de novo sai. É o caso da vela transitória que a Brapi põe no fim dos intradiários no range de 3 meses, o que a função pede, com o horário da última cotação, os quatro preços iguais e volume 0: durante o pregão, fora da hora cheia (como 12:35 no 1h); depois do fechamento, às 17:00, com o preço de fechamento. Durante o pregão, ela some já da resposta seguinte; a das 17:00, no pregão seguinte. Sem a substituição, cada releitura deixaria uma dessas velas no meio da série. A resposta da função cobre a janela inteira, e o app consulta o Firestore a partir de uma duração de vela antes da última que já tem: no intradiário, a última é a transitória, e a vela em formação, que precisa ser regravada, fica antes dela. Para saber o que apagar, a função lê os documentos da janela, uma leitura por documento a cada chamada (`functions/candles.js`, `CandlestickDao.replaceFrom`).

O instante da leitura na Brapi acompanha a vela nas duas camadas: `fetchedAt` no documento do Firestore e `lastUpdated` na linha do Room. O calendário de pregões e a hora do fechamento estão em `model/B3Calendar.kt`.

A lista de ativos da seleção e das cotações vem da Cloud Function `listAssets`, que junta as páginas do `/quote/list` da Brapi (ver [Cloud Functions](#cloud-functions)), e a última carga fica num arquivo do aparelho (`brapi_quote_list.json`, em `filesDir`). A lista que a função marca como incompleta não substitui a salva. Sem rede, a seleção de ativos abre com essa lista, e a varredura segue pelas camadas acima. A tela de cotações não usa a cópia, que não guarda o horário da leitura, para não mostrar preço velho sem dizer de quando é. O código está em `util/provider/FirebaseAssetsProvider.kt`.

A lista de padrões da seleção, a Descrição do Padrão e o nome do padrão no gráfico leem primeiro a cópia local do Firestore e abrem com ela, também sem rede. A leitura no servidor só atualiza a cópia para a próxima vez, então a edição de um documento de `candlestick_patterns` aparece na entrada seguinte. A lista usa a cópia só quando ela traz todos os padrões do `PatternDetectorRegistry`: a cópia parcial e a de antes de uma versão com padrão novo esperam o servidor, como a falta de cópia no aparelho. A lista mostra só os padrões que têm detector no registro: o documento de um padrão novo, criado antes da versão que traz o detector, fica de fora nas versões anteriores. O código está em `util/provider/FirebasePatternProvider.kt`.

---

## Stack tecnológico

### Core

| Tecnologia | Versão | Uso |
|------------|--------|-----|
| Kotlin | 2.2.10 | Linguagem |
| Android Gradle Plugin | 9.5.1 | Build |
| compileSdk / targetSdk / minSdk | 36 / 36 / 28 | Plataforma Android |
| JVM Target | 1.8 | Bytecode |
| KSP | 2.3.6 | Processamento de anotações |

### UI

| Biblioteca | Versão |
|------------|--------|
| Compose BOM | 2025.06.01 |
| Material 3 | (via BOM) |
| Material Icons Extended | (via BOM) |
| Navigation Compose | 2.9.0 |
| Activity Compose | 1.10.1 |
| Lifecycle ViewModel Compose | 2.9.1 |
| Core Splashscreen | 1.0.1 |
| Coil (Compose + SVG) | 2.7.0 |

### Firebase

| Produto | Versão |
|---------|--------|
| Firebase BoM | 33.16.0 |
| Auth | 23.2.1 |
| Firestore | 25.1.4 |
| Cloud Functions | 21.2.1 |
| Storage | 21.0.2 |
| Analytics | 22.5.0 |
| Crashlytics | (via BoM) |
| App Check (Play Integrity + Debug) | 18.0.0 |

### Dados e rede

| Biblioteca | Versão |
|------------|--------|
| Gson | 2.13.1 |
| Room (Runtime + KTX + Compiler) | 2.7.2 |
| Play Services Auth | 21.3.0 |

### Injeção de dependências

| Biblioteca | Versão |
|------------|--------|
| Koin Android | 4.1.0 |
| Koin Compose | 4.1.0 |

---

## Pré-requisitos

- **JetBrains Runtime 21** para o daemon do Gradle, exigido por `gradle/gradle-daemon-jvm.properties`. O bytecode do app continua em 1.8.
- **Android Studio 2026.2** ou superior, compatível com AGP 9.5.
- **Android SDK** com plataforma 36 instalada.
- **Conta Firebase** com projeto configurado:
  - Authentication (e-mail/senha + Google).
  - Cloud Firestore.
  - Cloud Functions.
  - App Check (Debug Provider para desenvolvimento, Play Integrity para release).
- **Token da Brapi API** ([brapi.dev](https://brapi.dev)).
- **WebClientId** do Firebase para o Google Sign-In.

---

## Configuração e instalação

### 1. Clonar o repositório

```bash
git clone https://github.com/Rodorush/ChartPatternTracker.git
cd ChartPatternTracker
```

### 2. Configurar `local.properties`

Crie um arquivo `local.properties` na **raiz do projeto** (já listado no `.gitignore`) com as chaves abaixo. O `WEB_CLIENT_ID` é **obrigatório**: o build falha sem ele (vide o bloco `defaultConfig` de `app/build.gradle.kts`).

```properties
sdk.dir=/caminho/para/o/Android/Sdk

WEB_CLIENT_ID=seu-web-client-id-do-firebase
```

O token da Brapi não vai aqui nem no app: ele é das Cloud Functions e se grava no [passo 4](#4-implantar-a-cloud-function).

O App Check de debug também não usa chave daqui. Na primeira execução do build de debug, o SDK imprime no Logcat a linha `Enter this debug secret into the allow list in the Firebase Console for your project: <segredo>`. Cadastre o segredo no Console do Firebase, em App Check → Apps → menu do app → *Manage debug tokens*. Ele fica guardado no aparelho e muda quando o app é reinstalado ou tem os dados apagados. O release usa Play Integrity e não leva o provedor de debug.

### 3. Adicionar `google-services.json`

Coloque o arquivo `google-services.json` (baixado do console do Firebase) em:

```
app/google-services.json
```

O login com Google só funciona com o SHA-1 da chave de debug da máquina registrado no app Android do projeto Firebase. Registre-o antes de baixar o arquivo (`firebase apps:android:sha:create <app-id> <sha1>`, ou pelo console). Se o arquivo já foi baixado, baixe-o de novo depois do registro.

### 4. Implantar a Cloud Function

Na pasta `functions/`:

```bash
cd functions
npm ci
firebase login
firebase functions:secrets:set BRAPI_TOKEN
firebase deploy --only firestore
firebase deploy --only functions
```

O `functions:secrets:set` grava no Secret Manager o token da Brapi que as funções usam e pede o valor no terminal. Basta uma vez por projeto Firebase; para trocar o token, rode de novo e reimplante as funções. O Firestore vai antes das funções: as regras escondem do cliente a cota de chamadas que a `updateCandlesticks` grava (ver [Cloud Functions](#cloud-functions)).

> O `firebase.json` declara Hosting, função, regras e índices do Firestore e regras do Storage. Use sempre `--only`: um `firebase deploy` puro publica tudo de uma vez.

### 5. Compilar e executar

```bash
./gradlew installDebug
```

Ou abra o projeto no Android Studio e clique em **Run**.

---

## Estrutura do repositório

```
ChartPatternTracker/
├── app/                          Módulo Android principal
│   ├── src/main/
│   │   ├── java/                 Código Kotlin
│   │   ├── res/                  Recursos (strings, drawables, themes)
│   │   │   ├── values/
│   │   │   ├── values-pt-rBR/
│   │   │   ├── values-en-rUS/
│   │   │   ├── values-es-rES/
│   │   │   └── values-night/
│   │   └── AndroidManifest.xml
│   ├── src/test/                 Testes unitários (JUnit)
│   ├── build.gradle.kts
│   └── google-services.json      (não versionado)
├── functions/                    Firebase Cloud Functions (Node.js)
│   ├── index.js                  Ponto de entrada, exporta as funções
│   ├── updateCandlesticks.js
│   ├── listAssets.js
│   ├── package.json
│   └── package-lock.json
├── firebase.json                 Hosting, funções e regras
├── firestore.rules               Regras do Firestore
├── storage.rules                 Regras do Storage
├── gradle/
│   └── libs.versions.toml        Catálogo central de versões
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── local.properties              (não versionado)
├── LICENSE                       Apache License 2.0
├── NOTICE                        Copyright, marcas e créditos de terceiros
├── CONTRIBUTING.md               Como contribuir
├── README.md
└── ROADMAP.md
```

---

## Cloud Functions

O backend serverless mora em `functions/`, com runtime `nodejs22`. O ponto de entrada é `functions/index.js`, que exporta as duas funções, `updateCandlesticks` e `listAssets`. As duas são **callable** de 2ª geração (`onCall` de `firebase-functions/v2/https`), rodam com no máximo 5 instâncias simultâneas (`maxInstances`) e são o único caminho do app até a Brapi. O token da Brapi é o das funções, no segredo `BRAPI_TOKEN` do Secret Manager (`functions/secrets.js`).

As duas dividem um **teto diário de consultas à Brapi**: 32 por dia, em UTC, somando todos os usuários, contadas em `rate_limits/global` (`functions/rateLimit.js` e `functions/quotaStore.js`). Cada chamada da `updateCandlesticks` conta uma, e cada página do `/quote/list` que a `listAssets` pede conta outra. O plano gratuito do token libera 1.000 consultas em qualquer janela de 30 dias, e uma janela alcança até 31 dias UTC: com 32 por dia, as consultas não acabam antes de a janela andar. Ao mudar o plano, o teto é a cota da janela dividida por 31 (`BRAPI_DAILY_LIMIT`). As consultas feitas com o mesmo token fora das funções, como as medições da bancada, gastam a cota do plano sem passar pelo contador.

### updateCandlesticks

Chamada por `CandlestickRepository.callUpdateCandlesticks()` quando os dados locais ou no Firestore estão ausentes ou desatualizados.

**Comportamento:**

1. Só atende usuário logado; chamada sem login recebe `unauthenticated`.
2. Recebe `ticker` e `timeframe` do cliente e valida os dois (`functions/validation.js`): ticker com 4 a 10 letras maiúsculas ou dígitos e intervalo da mesma lista de `TimeframeItem`. O que foge disso recebe `invalid-argument`. Outros campos do payload são ignorados, como o `brapiToken` que versões antigas do app mandavam.
3. Conta a chamada na cota diária do usuário (`functions/rateLimit.js`): 300 chamadas por dia, em UTC, guardadas em `rate_limits/{uid}`. Conta também, na mesma transação, no teto diário comum às duas funções, e só conta se couber nos dois. Acima de qualquer um, recebe `resource-exhausted` antes de qualquer chamada à Brapi, com `details.reason = "daily-quota"` e `details.retryAfterMs`, os ms até a meia-noite UTC. As duas recusas chegam iguais ao app e só se distinguem no log da função ("Cota diária esgotada" e "Teto diário de consultas à Brapi atingido"). O app mostra a série que tem no Room, com o que a leitura do Firestore trouxe, marcada como desatualizada, sem registrar erro no Crashlytics. Sem série, o gráfico avisa que o limite diário foi atingido. Até o prazo acabar, contado no relógio do aparelho, o app não chama mais a função para nenhum par enquanto a mesma conta estiver logada (`model/ExhaustedQuota.kt`); o Firestore segue sendo lido, porque outro usuário pode ter atualizado a série. A chamada conta antes da consulta, então a que falha na Brapi também gasta cota, menos a recusa por plano do item 4, que a função devolve à cota do usuário até 100 vezes por dia. O limite de devoluções existe porque cada recusa passa pela Brapi com o token da função: passado ele, a recusa conta como as demais falhas. Pelo mesmo motivo, a recusa por plano nunca é devolvida ao teto comum.
4. Consulta `https://brapi.dev/api/quote/{ticker}?range=3mo&interval={timeframe}&token=...` com o token do segredo `BRAPI_TOKEN`. Se a Brapi recusa o intervalo porque o plano do token não o libera (400 com `code: "INVALID_INTERVAL"` e `details.feature: "__historical_interval__"`, ver `functions/brapiError.js`), devolve a chamada à cota do usuário, até o limite de devoluções do item 3, e responde `failed-precondition` com `details.reason = "plan-interval"`. Se a devolução falha, a recusa segue para o app do mesmo jeito, e a chamada fica gasta. O app mostra a série do par que tem no Room, com o que a leitura do Firestore trouxe, marcada como desatualizada, ou, sem série, marca o par como falha. Não registra erro no Crashlytics, e até ser fechado não chama mais a função nem lê o Firestore para esse par (`model/RefusedPairs.kt`). Os demais erros da Brapi saem como `internal`.
5. Transforma os dados em objetos `{time, open, high, low, close, volume, fetchedAt}` (`functions/candles.js`). `fetchedAt` é o instante da consulta à Brapi, em ms epoch, igual em todas as velas da chamada. Item sem data válida ou sem um dos quatro preços não é vela: fica fora da gravação e da resposta, e o descarte vai para o log como aviso.
6. Persiste em `candlesticks/{ticker}/{timeframe}` no Firestore via batch, regravando os 3 meses. Assim, só a vela do período em andamento na consulta pode estar parcial (no intradiário, a penúltima, porque a última é a transitória), e o `fetchedAt` diz ao app se ela foi lida antes do fechamento. O documento da janela que a chamada não grava de novo sai, inclusive o do horário cujo item veio sem preço.
7. Retorna o array para o app, que então salva no Room.

O token da Brapi não vai para o log em nenhum nível: a função não registra o payload nem o objeto de erro do axios, que carrega o token nos parâmetros da requisição.

### listAssets

Chamada por `FirebaseAssetsProvider` para a seleção de ativos e a tela de cotações. Devolve `{stocks, complete, fetchedAt}`, cada ativo com `stock`, `name`, `close`, `change` e `logo`. O `fetchedAt` é o instante em que a 1ª página foi pedida à Brapi, em ms epoch, também quando a lista vem do cache da instância, e a tela de cotações o mostra como o horário do dado.

1. Só atende usuário logado; chamada sem login recebe `unauthenticated`. O payload é ignorado.
2. Busca todas as páginas do `/quote/list` da Brapi, de até 2.000 ativos, em ordem de nome, porque a ordem padrão, por volume, muda durante o pregão e faz um ativo trocar de página entre uma chamada e outra. Tira a entrada sem ticker e o ticker repetido (`functions/quoteList.js`). O token vai no cabeçalho `Authorization` e não entra no log.
3. A lista que para antes da última página sai com `complete: false`: a página depois da primeira que falha, que vem sem `stocks` ou vazia com `hasNextPage`, ou mais de 10 páginas. O papel e o seu fracionário têm o mesmo nome, e a Brapi não garante a ordem entre eles, então um deles pode faltar na virada da página: essa lista sai completa, com um aviso no log quando fica menor que o `totalCount` da Brapi. A falha da primeira página sai como `internal`.
4. A instância guarda a lista completa por 30 minutos, o intervalo de atualização da cotação no plano gratuito, segundo a página de preços da Brapi, e a falha, a lista incompleta ou a vazia por 1 minuto, e as chamadas simultâneas dividem uma só busca. Cada página tem 15 segundos, contados do início da requisição. A `listAssets` não conta na cota diária do usuário, mas cada página pedida à Brapi conta no teto diário comum; a lista servida pelo cache da instância não conta.
5. Quando o teto do dia acaba, a página não é pedida, e a resposta é `resource-exhausted`, com o mesmo `details` da recusa por cota da `updateCandlesticks`, na 1ª página ou depois dela: a lista parcial não vai ao app. A seleção de ativos abre com a última carga do aparelho, sem registrar erro no Crashlytics, e a tela de cotações fica vazia. A recusa fica guardada na instância por 1 minuto, como as demais falhas.

**Testes e lint** (na pasta `functions/`):

```bash
npm ci
npm test
npm run lint
```

**Implantação:**

```bash
firebase deploy --only firestore
firebase deploy --only functions
```

O Firestore vai primeiro, nesta ordem, porque a regra que esconde `rate_limits` do cliente precisa estar no ar antes de a função gravar ali. O mesmo deploy aplica o `firestore.indexes.json`, que liga a política de TTL no campo `expireAt` de `rate_limits`, o que vale também para o documento `global` do teto comum. O campo guarda a meia-noite UTC seguinte, e o Firestore apaga o documento depois que o dia acaba.

O deploy das funções roda antes o lint e os testes de `functions/` (`predeploy` do `firebase.json`) e para sem publicar se um deles falha. Os dois usam as dependências instaladas pelo `npm ci`, que precisa ter rodado antes do deploy.

---

## Internacionalização

O app oferece suporte completo a três idiomas:

| Locale | Pasta de recursos |
|--------|-------------------|
| Português (Brasil) | `app/src/main/res/values-pt-rBR/` |
| Inglês (EUA) | `app/src/main/res/values-en-rUS/` |
| Espanhol (Espanha) | `app/src/main/res/values-es-rES/` |

Os metadados dos padrões (nome, descrição, indicação) também são multilíngues: o `PatternItem` armazena versões nos três idiomas no Firestore e a UI seleciona a apropriada via `PatternItem.getLocalized(field)`.

Para adicionar um novo idioma:

1. Crie uma nova pasta `values-<locale>/` com `strings.xml` traduzido.
2. Atualize os documentos de `candlestick_patterns` no Firestore com os novos campos.
3. (Opcional) Traduza os SVGs do logotipo (`app_name_*.xml`).

---

## Testes

Os testes unitários ficam em `app/src/test/java/br/com/rodorush/chartpatterntracker/`.

`PatternDetectionTest.kt` cobre os **10 detectores** registrados, com casos positivos, casos negativos limítrofes e validação de boundary (entrada vazia / lista menor que o mínimo do padrão):

- Abandoned Baby Bearish
- Bearish Engulfing
- Bullish Doji Star
- Bullish Hammer
- Evening Doji Star
- Evening Star
- Harami Bullish
- Harami Cross
- Three Outside Down
- Three Outside Up

**Execução:**

```bash
./gradlew test
```

Os testes usam JUnit 4. Os instrumentados ficam em `app/src/androidTest` e rodam no aparelho: o `CandlestickDaoTest` confere o cache de velas no SQLite, com o banco em memória; o `StepChecksRestorationTest`, as marcações dos passos da varredura depois da recriação da tela; o `ScreenStateRestorationTest`, que login, cadastro, recuperação de senha e Perfil mantêm o texto digitado e o diálogo aberto depois da recriação, e que a senha volta vazia; o `ChartPayloadViewportTest`, que o enquadramento guardado do gráfico vai no JSON da página; o `SearchFieldTest`, que o Enter não quebra a linha do campo de busca; o `ChartShortMonthsTest`, os nomes dos meses do eixo do gráfico nos três idiomas; o `AuthenticationNavHostBackTest`, que a seta e o "Entrar" do cadastro voltam ao login sem empilhar outro e que o toque duplo não esvazia a pilha no voltar nem empilha ou fecha a tela que um link do login abre; o `AppNavHostDoubleTapTest`, que o toque duplo no aceite do aviso de risco e nos itens do menu abre uma tela só e não aciona o Sair; e o `PopBackStackFromTest`, que o Voltar do sistema desempilha a tela ainda em transição de entrada. Com o app instalado (`./gradlew installDebug`) e o aparelho no `adb`:

```bash
./gradlew assembleDebugAndroidTest
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w br.com.rodorush.chartpatterntracker.test/androidx.test.runner.AndroidJUnitRunner
```

O app segue instalado depois, com a sessão e o cache. O Compose Test sincroniza pela Espresso, que no Android 17 pede a `espresso-core` 3.7.0 ou mais nova: a 3.6.1 procura por reflexão o `InputManager.getInstance`, que o sistema removeu, e derruba todo teste de tela antes de ele começar.

---

## Identidade visual

| Elemento | Detalhes |
|----------|----------|
| Logotipo | `app/src/main/res/drawable/logo.xml` (variantes em `app_name_*.xml`) |
| Ícone do app | Castiçal de candlestick (`castical_*.xml`) |
| Cor primária | Ciano/turquesa |
| Cores semânticas | Verde para alta, vermelho para baixa, cinza neutro |
| Tipografia | Poppins (artefatos em `Padrões/Poppins/` no material do TCC) |
| Indicações de padrão | `reversao_altista`, `reversao_baixista`, `continuacao_alta`, `continuacao_baixa` |
| Tema | Material 3 com suporte automático a claro/escuro |

---

## Segurança e privacidade

- **Firebase Authentication** gerencia hashing/salt de senhas e tokens de sessão.
- **Firebase App Check** está integrado ao app (Play Integrity em release, Debug Provider em desenvolvimento).
- **WebClientId** fica em `local.properties`, **fora do versionamento**. O token da Brapi é segredo das Cloud Functions (`BRAPI_TOKEN`) e não vai no app.
- **Regras do Firestore e do Storage** (`firestore.rules` e `storage.rules`) exigem login para ler e bloqueiam toda escrita pelo cliente. No Firestore, a leitura vale só para `candlesticks` e `candlestick_patterns`. Quem grava é a Cloud Function, pelo Admin SDK.
- **Transporte HTTPS** automático via Firebase.
- **Dados coletados**, conforme a [Política de Privacidade](https://chartpatterntracker.web.app/privacy): e-mail e nome de exibição, provedor de login, relatórios de falha (Crashlytics), métricas de uso (Analytics) e identificadores de integridade (App Check). Cotações e candles em cache ficam só no aparelho (Room).

> **LGPD:** o usuário exclui a própria conta no app, em Configurações → Perfil → Excluir conta. Quem não consegue acessar o app pede a exclusão pelo e-mail de contato. Detalhes em [Exclusão de dados](https://chartpatterntracker.web.app/privacy#data-deletion).

---

## Limitações conhecidas

- Previews do Compose na IDE falham quando há fontes de dados externas envolvidas.

A lista completa, com prioridades e itens planejados, está em [`ROADMAP.md`](ROADMAP.md).

---

## Como contribuir

Contribuições são bem-vindas, e todas passam pela revisão do mantenedor.

- **Para onde o projeto vai:** [`ROADMAP.md`](ROADMAP.md).
- **O que está aberto a contribuição:** [issues](https://github.com/Rodorush/ChartPatternTracker/issues) com a etiqueta `help wanted` ou `good first issue` e sem responsável.
- **Como participar:** combine na issue antes de implementar e depois abra um Pull Request a partir de um fork. O passo a passo e as áreas reservadas ao mantenedor estão no [`CONTRIBUTING.md`](CONTRIBUTING.md).
- **Falha de segurança:** relate em privado, conforme o [`SECURITY.md`](SECURITY.md).

A convivência no projeto segue o [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md).

---

## Licença

Código sob a [Apache License 2.0](LICENSE): pode ser usado, modificado e redistribuído, inclusive comercialmente, mantidos os avisos de copyright e de licença.

O nome "Chart Pattern Tracker", o logotipo e a marca "Rodorush" **não** estão incluídos na licença: uma versão modificada precisa de nome e identidade visual próprios. Créditos de terceiros no [`NOTICE`](NOTICE).

O backend oficial (projeto Firebase, dados e token da Brapi) não faz parte do que é licenciado. Quem compila o app usa o próprio projeto Firebase e o próprio token. O uso do aplicativo oficial segue os [Termos de Uso](https://chartpatterntracker.web.app/terms).

---

## Autor

**Rodolfo Pereira de Andrade**
Especialista em Desenvolvimento de Sistemas para Dispositivos Móveis — IFSP São Carlos (orientador: Prof. Dr. Pedro Nobile)
Tecnólogo em Análise e Desenvolvimento de Sistemas — IFSP São Carlos (orientador: Prof. Danilo Moschetto)

- E-mail: rodolfop.andrade@gmail.com
- LinkedIn: [linkedin.com/in/rodorush](https://www.linkedin.com/in/rodorush)
- GitHub: [@Rodorush](https://github.com/Rodorush)

---

## Referências do TCC

Materiais complementares utilizados no desenvolvimento e na defesa do TCC:

- **Monografia** — `Rastreador-de-Padroes-Graficos.pdf`
- **Apresentação do tema** — `Apresentação do Tema de TCC.pdf` / `.pptx`
- **Roteiros da apresentação** — `Roteiro da Apresentação.md`, `Roteiro da Apresentação 1.md`, `Roteiro da Apresentação 2.md`
- **Diagramas**:
  - Fluxo de dados v1.0 e v1.1 (`Artefatos/Diagrama de fluxo de dados v1.*.md`)
  - Sequência Firebase v1.0 (`Artefatos/Diagrama de sequência Firebase v1.0.md`)
- **Notas de bugs e roteiro** — `Artefatos/Bugs e roteiro.txt`
- **Identidade visual** — `Artefatos/` (logos, ícones, paleta, tipografia Poppins)

> Os artefatos físicos do TCC não fazem parte deste repositório, mas inspiram diretamente o conteúdo desta documentação e do roadmap.
