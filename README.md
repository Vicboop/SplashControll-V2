# SplashControll V2

Nova geração independente da aplicação Android **SplashControll** para treinadores e atletas de natação — construída em Kotlin + Jetpack Compose + Material 3, totalmente compatível com a base de dados Firebase e portal web Cloudflare da versão 1.

## Novidades da V2

- **3 Temas Visuais**: Claro, Escuro e **Modo Piscina (Alto Contraste)** otimizado para sol direto à beira da piscina.
- **Cronómetro Pro Multi-Pista**:
  - Ecrã sempre ligado (`KEEP_SCREEN_ON`) durante cronometragens.
  - Vibração tátil (*haptics*), toque direto nos números para marcar **Parcial**.
  - **Partida em Onda (`5s` / `10s`)** com contagem decrescente.
  - **Temporizador de Descanso (`15s`–`60s`)** com alerta visual *"PARTIR AGORA!"*.
  - Suporte a **Modo Treino** e **Modo Prova**, seletor de piscina **25m / 50m** e distâncias completas (`25m` até `1500m`).
- **Dashboard Interativo & Analytics Reais**: gráfico de volume real da semana (Seg–Dom) + tendência 4 semanas, treinos agendados com botão *Cronometrar* em 1 toque, recordes recentes e pull-to-refresh.
- **Comparador de Atletas lado a lado** por estilo/distância com diferença exata e ritmo `/100m`.
- **Calculadora de Ritmo & Parciais** para piscina de 25m e 50m.
- **Perfil de Atleta em 4 separadores**: Resumo com **gráfico de evolução temporal**, Recordes (treino e prova por época), **Objetivos com barra de progresso automática** face ao melhor tempo, e Histórico filtrável.
- **Atualizações automáticas dentro da app** via GitHub Releases (ver [ATUALIZACOES-GUIA.md](ATUALIZACOES-GUIA.md)).

## Configuração local

1. Copia `env.example.properties` para `.env` na raiz do projeto e preenche as credenciais do teu projeto Firebase (e opcionalmente `GITHUB_UPDATE_REPO`).
2. *(Opcional para builds de release)* Copia `keystore.example.properties` para `keystore.properties`.
3. Abre no Android Studio e executa o módulo `:app`.

> **Nota:** Usa `applicationId = "com.splashcontroll.app.v2"`, pelo que pode ser instalada lado a lado com o SplashControll V1 no mesmo telemóvel.
