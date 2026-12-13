# Ciclo 2: plataforma, API 36 e 16 KB

Registro de execução. Quadro: https://trello.com/b/7RGMFlGW, etiqueta `C2 Plataforma`. Cartão do ciclo: https://trello.com/c/ynITatIe

## Resultado

| Início | Fim | Cartões | Pontos | Horas do usuário | Horas por ponto |
|---|---|---|---|---|---|
| 12/12/2026 | 13/12/2026 | 4/4 | 10/10 | 3 | 0,30 |

Pontos por semana: 50,6.

| Semana | Cartões | Pontos | Horas | Burnup |
|---|---|---|---|---|
| 2026-S50 | 4 | 10 | 3 | 10/10 |

| Quem | Cartões | Pontos | Horas do usuário |
|---|---|---|---|
| Claude | 4 | 10 | 3 |

## Cartões

| Cartão | Quem | Pts | Horas | Concluído em |
|---|---|---|---|---|
| [Subir compileSdk e targetSdk para 36](https://trello.com/c/YgDkMEAB) | Claude | 2 | 0,5 | 12/12 08:55 |
| [Revisar mudanças do Android 16](https://trello.com/c/MJKt2Ciu) | Claude | 3 | 1 | 13/12 08:59 |
| [Testar em tablet](https://trello.com/c/5LtEQMNZ) | Claude | 3 | 1 | 13/12 16:35 |
| [Verificar compatibilidade com 16 KB](https://trello.com/c/S6AHqx6M) | Claude | 2 | 0,5 | 13/12 18:00 |

Horários no fuso de Brasília (UTC−3).

## Como ler estes números

- **Escopo:** o ciclo abriu com 4 cartões e 10 pontos e fechou com os mesmos, sem cartão novo e sem estimativa alterada.
- **Horas:** são só as do usuário. O tempo do Claude não é medido; os cartões do Claude trazem as horas que o usuário informou para eles.
- **Tempo de ciclo:** a média é de 0,22 dia. O mais longo, com 0,57 dia, é o "Revisar mudanças do Android 16", que percorreu as telas nos dois temas e nas duas navegações.
- **Pontos por semana:** o ciclo durou 1,4 dia corrido, e a projeção para a semana infla o número. Para comparar ritmo, use as horas por ponto.

## Achados

- **API 36** ([PR #154](https://github.com/Rodorush/ChartPatternTracker/pull/154)): `compileSdk` e `targetSdk` foram para 36, com a plataforma `android-36` instalada no SDK.
- **Android 16** ([PR #156](https://github.com/Rodorush/ChartPatternTracker/pull/156)): com o edge-to-edge imposto e a volta preditiva, houve cinco defeitos, todos corrigidos:
  - Configurações passava da tela sem rolar;
  - no Perfil, o Voltar encostava na barra;
  - no Login em tema claro, os ícones da barra de status ficavam invisíveis;
  - a seta do cadastro empilhava outro login;
  - o toque duplo no voltar deixava a tela em branco.

  As regras de insets e de voltar estão no `CLAUDE.md`.
- **Tablet** ([PR #157](https://github.com/Rodorush/ChartPatternTracker/pull/157) e [#158](https://github.com/Rodorush/ChartPatternTracker/pull/158)): o Android 16 ignora o `portrait` em tela a partir de 600dp, e o giro recria a Activity. Antes da correção:
  - o giro perdia o texto digitado, os diálogos, as buscas, o menu de Configurações e o zoom do gráfico;
  - o WebView do gráfico nunca era liberado;
  - em paisagem, o conteúdo ficava sob o recorte da câmera.

  As regras do giro, do recorte e do WebView estão no `CLAUDE.md`.
- **16 KB** ([PR #159](https://github.com/Rodorush/ChartPatternTracker/pull/159)): o pacote já estava pronto. As únicas `.so` são do AndroidX e vêm alinhadas.
- **Substitutos nos critérios de fechamento.** A bancada não tem emulador, e o usuário aceitou um substituto para cada critério:
  - para a API 36, o S26 FE com Android 17, onde valem as mudanças de comportamento do Android 16 para o `targetSdk 36`;
  - para o tablet, o S26 FE com `adb shell wm density 280` (largura mínima de 617dp), nas duas orientações;
  - para o emulador 16 KB, a verificação estática do pacote: `zipalign -c -P 16`, o alinhamento ELF de cada `.so` e o alinhamento de 16 KB pedido no AAB.
- **Não verificado:**
  - um aparelho com Android 16;
  - um tablet físico;
  - um aparelho com página de 16 KB;
  - a recarga do gráfico com dados novos, que só acontece com o pregão aberto.
