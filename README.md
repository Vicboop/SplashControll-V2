# SplashControll V2 — Aquatic Pro

Nova geração independente da aplicação Android **SplashControll** com identidade visual **Azul Olímpico**, construída em Kotlin + Jetpack Compose + Material 3 e 100% compatível com a base de dados Firebase e portal Cloudflare da V1.

## Destaques da V2

### Identidade Visual Azul Olímpico & 3 Temas
- **Ícone próprio Azul Olímpico** + **Splash animado com ondas fluidas** (`Canvas`).
- **Claro (Azul Olímpico)**, **Escuro (Abismo Noturno)** e **Piscina (Alto Contraste)** para sol direto à beira da piscina.

### Centro Técnico Pro
- **Rankings & Pódio AQUA (FINA)**: pódio interativo Top-3, pontos World Aquatics (`25m` e `50m`, Masculino e Feminino), ritmo `/100m` e diferença para o 1.º lugar.
- **Estafetas Inteligentes (`4×50m`, `4×100m`, `4×200m` Livres e `4×50m`/`4×100m` Estilos)**: algoritmo de otimização exata (suporta Masculino, Feminino, Aberto e **Misto 2M+2F**), troca manual de nadadores e partilha da formação.
- **Planos de Treino**: 4 modelos profissionais incluídos + construtor personalizado com volume total, duração estimada, barra de zonas e lançamento em **1 toque diretamente no Cronómetro Pro**.
- **Zonas CSS (Critical Swim Speed) & Conversor 25m ↔ 50m**: cálculo automático das 5 zonas de treino (`A1`, `A2`, `AT/CSS`, `VO2`, `AN`) e conversão entre piscina curta e longa com pontos AQUA.
- **Comparador de Atletas lado a lado** e **Calculadora de Ritmo & Parciais**.

### Cronómetro Pro de Piscina
- **Ecrã sempre ligado (`KEEP_SCREEN_ON`)**, **haptics** e **sinais sonoros (`ToneGenerator`)** para contagem em onda, parciais e fim de descanso.
- **Partida em Onda (`5s`/`10s`)**, **temporizador de descanso (`15s`–`60s`)**, **Modo Treino e Modo Prova**, **grelha de 2 colunas** para múltiplas pistas e **deteção de atleta duplicado**.
- **Análise automática de parciais** (`NEGATIVE SPLIT` / `RITMO UNIFORME` / `POSITIVE SPLIT`) e banner de **Plano de Treino Ativo**.

### Perfil de Atleta em 4 Separadores
- **Gráfico de evolução interativo** (toca em qualquer ponto para ver data, tempo, ritmo `/100m` e prova), **Melhor Pontuação AQUA**, **CSS estimado**, **Objetivos com barra de progresso automática** e histórico editável.
- **Atualizações automáticas via GitHub Releases** (ver [ATUALIZACOES-GUIA.md](ATUALIZACOES-GUIA.md)).

## Configuração local

1. Copia `env.example.properties` para `.env` e preenche as credenciais Firebase (e `GITHUB_UPDATE_REPO=Vicboop/SplashControll-V2`).
2. Abre no Android Studio e executa `:app`.
