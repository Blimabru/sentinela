# 🗡️ Project Fade to Black — Motor de Simulação, IA Clássica e Físicas 2D

> Um Action RPG 2D top-down desenvolvido em **Java 17 e JavaFX**, cujo núcleo é um sistema de **inteligência artificial clássica para agentes autônomos**: busca heurística informada (**A\***) com custos de terreno por criatura, **máquinas de estados finitos** táticas, **percepção por raio de detecção com histerese**, **linha de visão**, **replanejamento reativo** diante de portões e pontes que mudam em tempo de execução, *steering* direto para o espectro e **chefe com fases de comportamento**. Tudo roda em tempo real sobre três biomas de 40 × 30 tiles interligados por portais.
>
> **Sobre o tipo de IA:** o projeto usa IA simbólica e determinística (busca, regras e estados). **Não há aprendizado de máquina**: todo comportamento é explicável e depurável, e cada decisão pode ser rastreada até uma regra no código.

---

## 📑 Sumário

1. [Visão Geral e Demonstração Visual](#-visão-geral-e-demonstração-visual)
2. [Mapa das Técnicas de IA](#-mapa-das-técnicas-de-ia)
3. [Ciclo de Percepção, Decisão e Ação](#-ciclo-de-percepção-decisão-e-ação)
4. [Algoritmo de Busca Heurística A* (A-Star)](#-algoritmo-de-busca-heurística-a-a-star)
5. [Agentes Heterogêneos: Strategy sobre o Mesmo A*](#-agentes-heterogêneos-strategy-sobre-o-mesmo-a)
6. [Máquinas de Estados Finitos por Arquétipo](#-máquinas-de-estados-finitos-por-arquétipo)
7. [Percepção: Raio de Detecção, Histerese e Linha de Visão](#-percepção-raio-de-detecção-histerese-e-linha-de-visão)
8. [Replanejamento Reativo em Ambiente Dinâmico](#-replanejamento-reativo-em-ambiente-dinâmico)
9. [Espírito: Steering Direto em vez de Grafo](#-espírito-steering-direto-em-vez-de-grafo)
10. [Chefe Final: Comportamento em Fases](#-chefe-final-comportamento-em-fases)
11. [Ambiente como Grafo: TileMap, Terrenos e Colisões](#-ambiente-como-grafo-tilemap-terrenos-e-colisões)
12. [Topologia de Biomas e Portais](#-topologia-de-biomas-e-portais)
13. [Observabilidade da IA](#-observabilidade-da-ia)
14. [Limitações Conhecidas e Melhorias Futuras](#-limitações-conhecidas-e-melhorias-futuras)
15. [Arquitetura de Software e Game Loop](#-arquitetura-de-software-e-game-loop)
16. [Controles Operacionais e Instruções de Execução](#-controles-operacionais-e-instruções-de-execução)
17. [Deploy na Web via Docker, Portainer e NGINX UI](#-deploy-na-web-via-docker-portainer-e-nginx-ui)

---

## 📸 Visão Geral e Demonstração Visual

As imagens abaixo foram capturadas do motor gráfico em execução e mostram a IA trabalhando em cada bioma.


### 1. Floresta Corrompida — Rios, Pontes Levadiças e Pântano
O rio divide o mapa. Com a ponte norte abaixada (*ABERTO*) os agentes passam; com a ponte sul erguida (*FECHADO*) a travessia some do grafo e o A* é obrigado a recalcular o trajeto.
![Floresta Corrompida - Pontes e Terrenos](docs/screenshots/2_floresta_corrompida_pontes.png)
---

### 2. Masmorra Sombria — Perseguição Multi-Agente
Três agentes autônomos perseguem o Paladino ao mesmo tempo. Cada um calcula sua própria rota com o A*: o portão central trancado é contornado pelo corredor lateral aberto, e as poças de piche (custo alto) são evitadas sempre que existe alternativa.
![Masmorra Sombria - Busca A* Multi-Agente](docs/screenshots/1_masmorra_sombras_astar.png)



---

### 3. Terras do Fogo — Lava, Obsidiana, Cinzas e o Chefe Final
Mapa de 40 × 30 tiles. Aqui as regras de passagem **diferem por criatura**: o Demônio (e o chefe) anda sobre a lava como se fosse chão, enquanto Morcegos e Espíritos a evitam. Junto ao portal de saída, o **Senhor do Fogo** dispara leques de Bolas de Fogo e entra em fúria abaixo de 50% de vida.
![Terras do Fogo - Obsidiana, Cinzas e Rios de Lava](docs/screenshots/3_terras_do_fogo.png)

---


## 🧠 Mapa das Técnicas de IA

Resumo de tudo que o jogo usa e onde está no código:

| # | Técnica | Para que serve no jogo | Onde está |
| :-: | :--- | :--- | :--- |
| 1 | **Busca informada A\*** em grafo ponderado de grade 4-conexa | Rota de menor custo até o Paladino, ou de volta ao ponto de origem | `ai/AStarPathfinder`, `ai/Node` |
| 2 | **Heurística de Manhattan** (admissível e consistente) | Estimar o custo restante e podar a busca | `AStarPathfinder.calculateManhattanDistance` |
| 3 | **Fila de prioridade + conjunto fechado** com desempate por $H$ | Expandir primeiro o nó mais promissor; evitar reexplorar | `PriorityQueue<Node>`, `HashSet<Node>`, `Node.compareTo` |
| 4 | **Padrão Strategy** (`TerrainCostModifier` + `Predicate<Tile>`) | Um único A*, três "personalidades" de custo e de passagem | `AStarPathfinder`, `EnemyArchetype` |
| 5 | **Agentes heterogêneos** | Demônio, Morcego e Espírito percebem o mesmo mapa de formas diferentes | `EnemyArchetype.modifyTerrainCost`, `canWalkOn` |
| 6 | **Máquina de estados finitos (FSM)** | Decidir entre vigiar, perseguir, conjurar, dar bote, retornar | `Enemy.update` |
| 7 | **Percepção por raio de detecção com histerese** | Inimigos só reagem quando o Paladino chega perto e desistem se ele foge | `Enemy.updateAggro` |
| 8 | **Linha de visão** (amostragem de raio a cada 8 px) | Só atirar quando há visada livre | `Enemy.hasLineOfSight` |
| 9 | **Replanejamento periódico + reativo** (lookahead de 3 nós) | Reagir a portões e pontes sem recalcular a cada quadro | `Enemy.isCurrentPathBlocked`, `GameWorld` |
| 10 | **Seguimento de trajetória** (*waypoint steering*) | Converter nós discretos em movimento contínuo | `Enemy.followPath` |
| 11 | **Steering direto** (*seek* sem grafo) | O Espírito voa em linha reta, atravessando paredes | `Enemy.floatTowards` |
| 12 | **Tratamento de alvo inalcançável** (busca em anéis) | Paladino na lava: perseguir até a margem mais próxima | `Enemy.nearestWalkableCell` |
| 13 | **Controle tático de ataque** (recarga, aviso, leque) | Bola de Fogo com tempo de conjuração e dispersão angular | `Enemy.launchFireball` |
| 14 | **Comportamento em fases** | Chefe fica mais rápido e agressivo abaixo de 50% de vida | `Enemy.isEnraged` |
| 15 | **Instrumentação algorítmica** | Latência, nós explorados, $G$, $H$ e passos de cada busca | getters de `Enemy` e `AStarPathfinder` |

---

## 🔄 Ciclo de Percepção, Decisão e Ação

Cada inimigo executa o mesmo ciclo a cada quadro (`Enemy.update`): **perceber → decidir → agir**.

```mermaid
flowchart TD
    A["update(Δt)"] --> B["PERCEPÇÃO: distância ao Paladino e estado de alerta"]
    B --> C{"Em alerta?"}
    C -- Não --> D["Meta = ponto de origem<br/>VIGIANDO ou RETORNANDO"]
    C -- Sim --> E["Meta = posição do Paladino"]
    D --> F["DECISÃO (FSM): escolhe estado, velocidade e ataque"]
    E --> F
    F --> G{"É o Espírito?"}
    G -- Sim --> H["AÇÃO: voo direto até a meta"]
    G -- Não --> I{"Rota bloqueada nos próximos 3 nós<br/>ou timer do arquétipo expirou?"}
    I -- Sim --> J["Replaneja com A* usando custos do arquétipo"]
    I -- Não --> K["Mantém a rota atual"]
    J --> L["AÇÃO: segue os waypoints"]
    K --> L
```

---

## ⭐ Algoritmo de Busca Heurística A* (A-Star)

O **A\*** encontra o caminho de custo mínimo entre a posição do agente e o destino, equilibrando a distância já percorrida com a estimativa do que falta:

$$\mathbf{F(n) = G(n) + H(n)}$$

* **$G(n)$ — Custo real acumulado:** soma dos custos de travessia dos terrenos visitados:
  $$G(vizinho) = G(atual) + C_{terreno}(vizinho)$$
* **$H(n)$ — Heurística:** como o movimento é ortogonal (N, S, L, O), usa-se a **distância de Manhattan**:
  $$H(n) = |col_n - col_{alvo}| + |row_n - row_{alvo}|$$
* **$F(n)$ — Prioridade:** decide qual nó da fronteira é expandido primeiro. Em empate de $F$, vence o menor $H$ (mais perto do objetivo), reduzindo expansões laterais inúteis.

```mermaid
flowchart TD
    Start([Início da Busca]) --> Guards{"Origem e alvo válidos<br/>e alvo transitável?"}
    Guards -- Não --> NoPath([Retorna lista vazia])
    Guards -- Sim --> OpenInit[Insere nó inicial no OpenSet com G=0 e F=H]
    OpenInit --> LoopCheck{OpenSet vazio?}
    LoopCheck -- Sim --> NoPath2([Destino inacessível: lista vazia])
    LoopCheck -- Não --> PopMin[Extrai nó com menor F da PriorityQueue]
    PopMin --> AddClosed[Insere nó no ClosedSet]
    AddClosed --> GoalCheck{Nó == Alvo?}
    GoalCheck -- Sim --> Retrace[Reconstrói rota de trás para frente via Parent]
    Retrace --> End([Retorna lista ordenada de waypoints])
    GoalCheck -- Não --> ForNeighbors[Para cada vizinho: Norte, Sul, Leste, Oeste]
    ForNeighbors --> ValidCheck{"Vizinho no ClosedSet<br/>ou não passável para este agente?"}
    ValidCheck -- Sim --> Discard[Ignora vizinho]
    ValidCheck -- Não --> CalcG["Calcula G tentativo = G atual + custo do terreno<br/>(já ponderado pelo arquétipo, mínimo 1)"]
    CalcG --> BetterCheck{Nó novo na fronteira?}
    BetterCheck -- Sim --> UpdateNode[Define G, H Manhattan e Parent; insere no OpenSet]
    BetterCheck -- Não --> Discard
    UpdateNode --> LoopCheck
    Discard --> LoopCheck
```

### Garantias Teóricas
1. **Admissibilidade ($h(n) \le h^*(n)$):** como todo passo custa pelo menos 1 (o código força `stepCost >= 1`), Manhattan nunca superestima o custo real.
2. **Consistência:** $h(n) \le c(n, n') + h(n')$ vale para a grade 4-conexa com custos inteiros $\ge 1$, então um nó fechado já teve sua rota ótima descoberta.
3. **Conectividade 4-way de propósito:** além de combinar com a métrica de Manhattan, impede que o agente "corte quinas" e fique preso em diagonais coladas a paredes.

> Veja em [Limitações Conhecidas](#-limitações-conhecidas-e-melhorias-futuras) uma ressalva sobre a atualização de $G$ em nós que já estão na fronteira.

### Estruturas de Dados
- **`openSet`:** `java.util.PriorityQueue<Node>` ordenada por `Node.compareTo` ($F$, depois $H$); extração em $O(\log V)$.
- **`closedSet`:** `java.util.HashSet<Node>`, com `equals()`/`hashCode()` definidos só pelas coordenadas $(col, row)$; pertinência em $O(1)$ médio.
- **Retorno:** lista ordenada de `Node` (origem excluída). Lista **vazia** significa "sem rota" (alvo bloqueado, fora do mapa ou grafo desconexo).

---

## 🎭 Agentes Heterogêneos: Strategy sobre o Mesmo A*

Em vez de três algoritmos, o jogo tem **um único A\*** parametrizado por duas estratégias injetadas a cada busca:

```java
pathfinder.findPath(startCol, startRow, targetCol, targetRow,
        tile -> archetype.modifyTerrainCost(tile),   // TerrainCostModifier: quanto custa pisar aqui
        archetype::canWalkOn);                        // Predicate<Tile>: este agente pode pisar aqui?
```

- **`TerrainCostModifier`** muda o **peso** das arestas ($G$).
- **`Predicate<Tile>`** muda a **existência** das arestas (quais células são passáveis).

Com isso, o mesmo mapa vira **três grafos diferentes**, e as rotas divergem naturalmente:

```mermaid
classDiagram
    direction LR
    class EnemyArchetype {
        <<enumeration>>
        DEMON
        BAT
        GHOST
        +modifyTerrainCost(Tile) int
        +canWalkOn(Tile) boolean
        +calculateSpeedFactor(Tile) double
        +canPhaseThroughWalls() boolean
        +canShootFireballs() boolean
    }
    class AStarPathfinder {
        +findPath(..., TerrainCostModifier, Predicate~Tile~) List~Node~
    }
    class Enemy {
        -EnemyArchetype archetype
        -AStarPathfinder pathfinder
        -List~Node~ currentPath
        +update(double dt, double targetX, double targetY)
        +recalculatePath(double targetX, double targetY)
    }
    Enemy --> EnemyArchetype : parametrizado por
    Enemy --> AStarPathfinder : possui um motor próprio
```

| Arquétipo | Papel | Vel. base | Custo no A* | Passagem | Comportamento tático |
| :--- | :--- | :---: | :--- | :--- | :--- |
| **Demônio** *(Bruiser)* | Terrestre pesado | $95\text{ px/s}$ | Custo integral do terreno ($1.0\times$); **lava custa 1** | Anda **sobre a lava** sem lentidão nem dano | **Fúria melee** (+30% de velocidade) a menos de $160\text{ px}$; **Bola de Fogo** com visada livre entre $90$ e $340\text{ px}$ |
| **Morcego** *(Predador alado)* | Aéreo ágil | $250\text{ px/s}$ | Atenua penalidades pela metade: $C_{ef} = \max(1, \lfloor (C+1)/2 \rfloor)$ | Evita lava | Replaneja a cada $0.18\text{s}$; **bote rasante** ($\times 1.5$ por $0.4\text{s}$) a menos de $120\text{ px}$ |
| **Espírito** *(Espectro)* | Incorpóreo | $105\text{ px/s}$ | Não usa A* | Atravessa paredes, portões e pontes fechadas | **Seek** em linha reta até o Paladino (veja [Espírito](#-espírito-steering-direto-em-vez-de-grafo)) |

O Paladino corre a $200\text{ px/s}$, então o Morcego é o único mais rápido que ele.

> **Planejamento ≠ execução.** O custo $G$ do A* e a velocidade física são desacoplados, mas coerentes: `modifyTerrainCost` alimenta a busca e `calculateSpeedFactor` alimenta o movimento, de modo que o agente não planeja por um terreno que o atrasaria de um jeito diferente do que a busca presumiu.

---

## 🚦 Máquinas de Estados Finitos por Arquétipo

O comportamento tático de cada criatura é uma **FSM** dentro de `Enemy.update`. O estado atual é exposto em `getAiState()`.

### Demônio

```mermaid
stateDiagram-v2
    state "FÚRIA MELEE" as FURIA
    state "CONJURANDO FOGO" as CONJURA

    [*] --> VIGIANDO
    VIGIANDO --> PERSEGUINDO : Paladino a ≤ 280 px ou Demônio ferido
    PERSEGUINDO --> FURIA : distância < 160 px
    FURIA --> PERSEGUINDO : distância ≥ 160 px
    PERSEGUINDO --> CONJURA : recarga pronta, 90–340 px e linha de visão livre
    FURIA --> CONJURA : recarga pronta, ≥ 90 px e linha de visão livre
    CONJURA --> PERSEGUINDO : bola lançada após 0,55 s
    PERSEGUINDO --> RETORNANDO : Paladino além de 1,6 × alcance
    FURIA --> RETORNANDO : Paladino além de 1,6 × alcance
    RETORNANDO --> PERSEGUINDO : Paladino volta ao alcance
    RETORNANDO --> VIGIANDO : chegou ao ponto de origem
```

Durante `CONJURANDO FOGO` o Demônio **para e olha para o Paladino** por $0.55\text{s}$: é um aviso proposital (*telegraph*) que dá tempo de reação. A bola sai mirada no centro do Paladino no instante do disparo (sem predição de movimento), voa a $230\text{ px/s}$ e causa $15$ de dano, o que permite desviar. Recarga de $2.8\text{s}$.

### Morcego

```mermaid
stateDiagram-v2
    state "ECO-CAÇADA" as ECO
    state "BOTE RASANTE" as BOTE

    [*] --> VIGIANDO
    VIGIANDO --> ECO : Paladino a ≤ 360 px ou Morcego ferido
    ECO --> BOTE : distância < 120 px e recarga pronta
    BOTE --> ECO : após 0,4 s (recarga de 2,2 s)
    ECO --> RETORNANDO : Paladino além de 1,6 × alcance
    RETORNANDO --> ECO : Paladino volta ao alcance
    RETORNANDO --> VIGIANDO : chegou ao ponto de origem
```

### Espírito

```mermaid
stateDiagram-v2
    state "ATRAVESSANDO PAREDE" as FASE

    [*] --> VIGIANDO
    VIGIANDO --> FLUTUANDO : Paladino a ≤ 320 px ou Espírito ferido
    FLUTUANDO --> FASE : centro entra em tile intransponível
    FASE --> FLUTUANDO : volta a tile transitável
    FLUTUANDO --> RETORNANDO : Paladino além de 1,6 × alcance
    RETORNANDO --> VIGIANDO : chegou ao ponto de origem
```

---

## 👁️ Percepção: Raio de Detecção, Histerese e Linha de Visão

### Raio de detecção com histerese
Sem percepção, todos os inimigos de um mapa com 13 a 16 criaturas correriam atrás do Paladino desde o primeiro quadro. Por isso cada um **vigia o ponto onde nasceu** e só reage ao entrar no alcance (ou ao ser ferido):

| Arquétipo | Alcance de detecção |
| :--- | :---: |
| Demônio | $280\text{ px}$ |
| Espírito | $320\text{ px}$ |
| Morcego | $360\text{ px}$ |
| Senhor do Fogo (chefe) | $420\text{ px}$ |

A transição usa **histerese**: entra em alerta a $\le$ alcance, mas só desiste quando o Paladino passa de $\text{alcance} \times 1.6$ (`LEASH_FACTOR`). Isso evita que o inimigo "pisque" entre perseguir e voltar quando o jogador anda na borda do raio. Ao desistir, ele usa o próprio A* para **retornar ao ponto de origem** (`RETORNANDO`) e volta a `VIGIANDO`.

Atacar um inimigo o **provoca** (`provoked = true`), alertando-o mesmo fora do raio.

### Linha de visão
Antes de conjurar, o Demônio verifica se há visada livre: o segmento entre os centros dos dois é amostrado **a cada 8 px**, e a conjuração é cancelada se alguma célula bloquear projéteis (`Tile.blocksProjectiles()`: paredes, portões e pontes fechadas). A lava não bloqueia projéteis, então um Demônio dentro dela também consegue atirar.

---

## 🔁 Replanejamento Reativo em Ambiente Dinâmico

O mundo tem **portões de ferro, portas deslizantes e pontes levadiças** que abrem e fecham sozinhos (ou pela tecla `ESPAÇO`), mudando a conectividade do grafo no meio da perseguição.

```mermaid
stateDiagram-v2
    [*] --> Fechado
    Fechado --> Abrindo : Temporizador expira ou tecla [ESPAÇO]
    Abrindo --> Aberto : Transição gráfica atinge 1.0
    Aberto --> Fechando : Temporizador expira ou tecla [ESPAÇO]
    Fechando --> Fechado : Transição gráfica atinge 0.0

    state Aberto {
        [*] --> OverrideWalkable : dynamicOverride = BRIDGE_PLANK ou null
        OverrideWalkable --> AStarNotice : Notifica agentes de IA (recalcular rota)
    }

    state Fechado {
        [*] --> OverrideBlocked : dynamicOverride = GATE_BARRIER ou null
        OverrideBlocked --> AStarInvalidate : Invalida nós ativos
    }
```

A IA combina **três gatilhos de replanejamento**, evitando tanto agentes cegos quanto picos de CPU:

1. **Periódico (escalonado por arquétipo):** o A* roda a cada $0.35\text{s}$ (Demônio), $0.18\text{s}$ (Morcego) ou $0.32\text{s}$ (Espírito, que não usa A*). Isso distribui a carga de busca e modela o **tempo de reação** de cada criatura.
2. **Reativo por *lookahead*:** a cada quadro o agente inspeciona os **próximos 3 waypoints**; se algum virou intransponível (portão fechou à frente), recalcula **no mesmo quadro**, sem esperar o timer.
3. **Por notificação do mundo:** quando `TileMap.update` informa que um obstáculo mudou de estado, o `GameWorld` chama `requestReplan()` em todos os inimigos, que replanejam já no próximo `update`, com o destino correto (Paladino ou ponto de origem).

**Casos-limite tratados:**
- **Rota inexistente:** se os obstáculos desconectam o grafo, o A* devolve lista vazia e o agente simplesmente espera, retomando assim que algo reabre.
- **Alvo na lava:** o A* rejeita destino intransponível, então para Morcegos (que não pisam na lava) o agente persegue até a **margem mais próxima**, achada por busca em anéis de raio crescente (até 6 células) em `nearestWalkableCell`.
- **Ninguém fica preso:** quando um portão ou ponte fecha sobre alguém, `GameWorld.ejectTrappedEntities` move o Paladino e os monstros afetados para o ponto livre mais próximo (Espíritos, que atravessam paredes, não são movidos).

---

## 👻 Espírito: Steering Direto em vez de Grafo

O Espírito é a prova de que **nem todo agente precisa de busca**. Ele ignora o `TileMap` como grafo e usa um comportamento de **seek**: a cada quadro calcula o vetor até a meta e avança em linha reta, limitado ao tamanho da área de jogo.

$$\vec{p}_{t+\Delta t} = \vec{p}_t + \hat{d} \cdot \min(v \cdot \Delta t,\ \lVert \vec{d} \rVert), \qquad \hat{d} = \frac{\vec{meta} - \vec{p}_t}{\lVert \vec{meta} - \vec{p}_t \rVert}$$

Isso cria uma ameaça **qualitativamente diferente** dos agentes por A*: não adianta fechar um portão contra ele. O contraponto está no combate: o Raio de Luz some ao bater em parede, então um Espírito dentro dela só pode ser atingido no corpo a corpo. O jogo fica interessante justamente por **misturar duas estratégias de navegação** (planejamento por grafo e controle reativo).

---

## 👑 Chefe Final: Comportamento em Fases

O **Senhor do Fogo** (`Enemy.createBoss`) reutiliza a IA do Demônio (mesmo A*, mesma FSM, mesma lava pisável) com parâmetros de uma **máquina de fases** acionada pela vida restante:

| Parâmetro | Fase 1 (> 50% de vida) | Fase 2 — **Fúria** (≤ 50%) |
| :--- | :---: | :---: |
| Velocidade | $1.12\times$ a do Demônio | $1.30\times$ |
| Conjuração (aviso) | $0.65\text{s}$ | $0.45\text{s}$ |
| Recarga entre ataques | $2.2\text{s}$ | $1.5\text{s}$ |
| Bolas de Fogo por ataque | 3 (leque) | 5 (leque) |
| Alcance máximo do ataque | $420\text{ px}$ | $420\text{ px}$ |

O leque é gerado **rotacionando o vetor de mira** em passos de $0.30\text{ rad}$ centrados no Paladino:

$$\theta_i = \left(i - \frac{n-1}{2}\right) \cdot 0.30, \qquad \vec{d}_i = R(\theta_i)\,\vec{d}$$

Dessa forma o jogador aprende a ler o aviso, escolher o intervalo entre as bolas e a fase de fúria sobe a pressão sem mudar as regras. O chefe tem $500$ de vida, $56\text{ px}$ de lado e acorda quando o Paladino chega a $420\text{ px}$.

---

## 🗺️ Ambiente como Grafo: TileMap, Terrenos e Colisões

O mundo é uma **matriz de células de $40 \times 40\text{ px}$**. Cada bioma tem **$40 \times 30$ tiles** ($1600 \times 1200\text{ px}$); a tela mostra $20 \times 15$ tiles e uma câmera acompanha o Paladino. A mesma matriz cumpre três papéis:

1. **Camada de renderização:** texturas e detalhes de pixel art.
2. **Camada física:** define o que é transitável ou sólido.
3. **Grafo de navegação:** cada célula é um nó; os 4 vizinhos ortogonais são as arestas; o terreno de destino dá o peso da aresta.

### Custo de busca × velocidade física por terreno

O motor separa o **custo para a IA** da **velocidade real**:

$$\text{Velocidade Efetiva} = \text{Velocidade Base} \times \mu_{terreno}$$

| Terreno | Identificador | Custo $G$ no A* | Multiplicador $\mu$ | Efeito |
| :--- | :---: | :---: | :---: | :--- |
| **Pedra / Grama / Basalto** | `STONE_FLOOR` / `GRASS` / `BASALT_FLOOR` | **1** | $1.00\times$ | Atrito nominal. |
| **Lamaçal Denso** | `MUD` | **2** | $0.50\times$ | Redução moderada de velocidade. |
| **Piche Viscoso** | `TAR` | **4** | $0.25\times$ | Atolamento extremo; a IA tende a contornar. |
| **Cinzas Vulcânicas** | `ASH` | **3** | $0.35\times$ | Resistência densa; induz desvios. |
| **Obsidiana Polida** | `OBSIDIAN` | **1** | $1.35\times$ | Superfície lisa com derrapagem inercial. |
| **Muralhas / Água** | `WALL` / `WATER` | $\infty$ | $0.00\times$ | Intransponível (`walkable = false`). |
| **Lava** | `LAVA` | $\infty$ (A* genérico) | $0.60\times$ (Paladino) | Bloqueada para Morcegos e Espíritos; o Paladino pisa a $60\%$ e perde $15$ de vida/s; **Demônios pisam sem lentidão e sem dano (custo 1)**. |

Como os custos são pesos inteiros, o A* **prefere um desvio longo por chão firme a um trecho curto de piche** quando isso compensa. É isso que faz o Demônio contornar poças e o Morcego (que atenua a penalidade) cortar caminho por lama.

### Colisão AABB desacoplada por eixos
A caixa delimitadora de uma entidade de largura $W$ e altura $H$ é testada contra a matriz em 4 vértices:

$$(\lfloor x / S \rfloor, \lfloor y / S \rfloor),\ (\lfloor (x + W - \epsilon) / S \rfloor, \lfloor y / S \rfloor),\ (\lfloor x / S \rfloor, \lfloor (y + H - \epsilon) / S \rfloor),\ (\lfloor (x + W - \epsilon) / S \rfloor, \lfloor (y + H - \epsilon) / S \rfloor)$$

com $S = 40$ e $\epsilon = 0.01$. O teste é feito **separadamente em $Y$ e em $X$**, permitindo deslizar nas paredes em movimentos diagonais.

### Inércia na obsidiana (física do Paladino)
$$\mathbf{v}_{t + \Delta t} = (\mathbf{v}_t + \mathbf{a}_{input} \cdot \Delta t) \cdot \mu_{atrito}^{\Delta t \cdot 60}, \quad \mu_{atrito} = 0.94,\ \mathbf{a}_{input} = 600\text{ px/s}^2$$

---

## 🌀 Topologia de Biomas e Portais

Três biomas formam um anel, e a IA tem composição própria em cada um:

```mermaid
flowchart LR
    Forest["🌲 Floresta Corrompida<br/>• 13 inimigos<br/>• Rio e pontes levadiças<br/>• Lamaçais e piche"]
    Dungeon["🏰 Masmorra Sombria<br/>• 16 inimigos<br/>• 9 salas, 5 portões/portas<br/>• Piche e pilares"]
    Lava["🌋 Terras do Fogo<br/>• 15 inimigos + chefe<br/>• Rios de lava e pontes<br/>• Obsidiana e cinzas"]

    Forest <-->|Portal| Dungeon
    Dungeon <-->|Portal| Lava
    Lava <-->|Portal| Forest
```

A jornada começa na **Floresta**, segue para a **Masmorra** e termina nas **Terras do Fogo**, onde o chefe guarda o portal de saída. Ao cruzar um portal (com *cooldown* de $1.5\text{s}$ para evitar vai-e-vem), o novo mapa é instanciado, cada inimigo recebe seu próprio `AStarPathfinder` ligado ao novo `TileMap` e a **dificuldade sobe por posicionamento**: a sala inicial é quase vazia e a densidade cresce em direção às salas centrais e ao portal.

---

## 📊 Observabilidade da IA

Cada agente **mede suas próprias buscas** (`System.nanoTime()`), e esses números ficam disponíveis por getters em `Enemy` e `AStarPathfinder`:

| Métrica | O que mede |
| :--- | :--- |
| `astarLatencyMs` | Tempo gasto em `findPath()` na última busca, em ms. |
| `nodesExplored` | Nós retirados da fila de prioridade (custo do espaço de busca). |
| `pathCost` ($G$) | Custo real da rota encontrada. |
| `heuristicDistance` ($H$) | Estimativa de Manhattan no início da busca. |
| `stepsRemaining` | Waypoints ainda pendentes. |
| `aiState` | Estado atual da FSM (`VIGIANDO`, `PERSEGUINDO`, `FÚRIA MELEE`, `CONJURANDO FOGO`, `ECO-CAÇADA`, `BOTE RASANTE`, `FLUTUANDO`, `RETORNANDO`…). |
| `currentSpeed`, `currentSlowPercent`, `currentTerrainName` | Velocidade real, lentidão e terreno sob os pés. |

Na versão atual, os cartões de telemetria sobre a cabeça dos monstros e as linhas de rota A* foram **removidos da tela** para deixar a interface mais limpa; as métricas continuam sendo calculadas. A barra superior mostra **FPS, $\Delta t$ e o número de agentes de IA ativos**, e a tecla **`H`** alterna o nível de detalhe da HUD. A barra de vida do chefe aparece enquanto ele persegue o Paladino.

Para estudar o algoritmo, os getters acima são o ponto de partida; religar um painel por inimigo basta ler esses valores no `Renderer`.

---

## ⚠️ Limitações Conhecidas e Melhorias Futuras

Registro honesto do que a IA **não** faz ou faz de forma simplificada:

- **Sem aprendizado de máquina.** É IA clássica: regras, estados e busca. O comportamento é igual a cada partida, a menos de diferenças de posição e de tempo.
- **Atualização de $G$ na fronteira.** Os vizinhos são criados como novos objetos `Node`; se uma célula já está no `openSet`, o custo descoberto depois **não substitui** o primeiro (não há *decrease-key*). Em terrenos de custo variável isso pode, em casos raros, produzir uma rota válida porém não estritamente ótima, o que enfraquece na prática a garantia de otimalidade teórica do A*. A correção é manter um mapa `gScore` (`Map<Node, Integer>`) e reinserir o nó quando um caminho mais barato for achado.
- **`openSet.contains` é $O(n)$** em `PriorityQueue`; o mesmo mapa `gScore` resolveria em $O(1)$.
- **Mira sem predição.** A Bola de Fogo é mirada na posição do Paladino no instante do disparo, e o aviso de $0.55\text{s}$ é o que a torna evitável.
- **Sem coordenação entre agentes.** Cada inimigo decide sozinho; não há flanqueio, formação ou separação entre criaturas.
- **Alvo e origem são células discretas.** Rotas partem do tile sob o centro do agente e chegam ao tile do Paladino.
- **Possíveis evoluções:** *Jump Point Search* ou *Theta\** para rotas mais diretas, mapa de influência/perigo, predição de movimento na mira, comportamento de grupo (*boids*) e árvores de comportamento no lugar das FSMs.

---

## ⚙️ Arquitetura de Software e Game Loop

O motor adota um **Game Loop desacoplado** com `javafx.animation.AnimationTimer`.

```mermaid
classDiagram
    direction TB
    class GameEngine {
        -GameWorld gameWorld
        -Renderer renderer
        -InputManager inputManager
        +handle(long now)
        +update(double deltaTime)
        +render(double deltaTime)
    }

    class GameWorld {
        -Player player
        -List~Enemy~ enemies
        -TileMap tileMap
        +update(double deltaTime, InputManager input)
        +changeMap(MapType type, int col, int row)
        +toggleNearestObstacle()
    }

    class Renderer {
        -GraphicsContext gc
        +render(GameWorld world, double deltaTime)
    }

    GameEngine --> GameWorld : atualiza lógica e IA
    GameEngine --> Renderer : despacha renderização
    GameWorld --> TileMap : orquestra malha espacial
    GameWorld --> Enemy : atualiza agentes de IA
```

Ordem de um quadro em `GameWorld.update`: atualização do `TileMap` (obstáculos) → Paladino → combate → portais → **IA dos inimigos** (com `requestReplan()` se algum obstáculo mudou) → Bolas de Fogo → contato e dano.

### Desacoplamento temporal ($\Delta t$)
Todo deslocamento é integrado multiplicando pelo delta de tempo, o que mantém a simulação idêntica a 60 Hz, 144 Hz ou com quedas de quadro:

$$x_{t + \Delta t} = x_t + v_x \cdot \Delta t, \qquad y_{t + \Delta t} = y_t + v_y \cdot \Delta t$$

Um limite rígido ($\Delta t_{max} = 0.1\text{ s}$) protege contra a *spiral of death* e o *tunneling* através de paredes.

---

## 🎮 Controles Operacionais e Instruções de Execução

### Tabela de Comandos

Use **↑/↓** e **Enter** para navegar pelo menu inicial e pelas configurações. Durante a jornada, **Esc** (padrão) abre a pausa; nela é possível continuar, iniciar um novo jogo, ajustar controles ou voltar ao menu. Os atalhos de teclado podem ser remapeados em **Configurações**.

| Tecla | Ação | Descrição Técnica |
| :---: | :--- | :--- |
| **`W`, `A`, `S`, `D`** ou **Setas** | Movimentação | Aplica vetor de deslocamento com checagem de colisão AABB desacoplada. |
| **`ESPAÇO`** (padrão) | Acionamento Mecânico | Inverte o estado de abertura/fechamento do obstáculo dinâmico a até 100 px. |
| **Botão esquerdo do mouse** | Golpe corpo a corpo | Ataca em curto alcance na direção (cima, baixo, esquerda ou direita) em que o cursor está em relação ao Paladino. Cada acerto em um inimigo gera **+20 de Fé na Luz** (errar não gera). |
| **`Q`** (padrão) | Magia de Cura | Custa **50 de Fé** e restaura 30 de vida. Não gasta Fé se a vida já está cheia. |
| **`E`** (padrão) | Raio de Luz | Custa **20 de Fé**; dispara um projétil de longo alcance na direção do cursor. |
| *(passivo)* | Dano de contato | Encostar em qualquer inimigo tira **20 de vida** (1 s de imunidade após cada dano). Ao zerar a vida, o Paladino desperta no início do bioma com vida cheia e Fé zerada. |
| **`H`** | Alternar HUD de Diagnóstico | Alterna ciclicamente o nível de detalhe da HUD (FPS, Δt e agentes de IA ativos na barra superior). |
| **`T`** | Teletransporte Imediato | Transita ciclicamente entre os 3 biomas do jogo para testes de rotas. |
| **`F12`** | Captura de Tela | Exporta instantaneamente um frame rasterizado em PNG de alta definição para `docs/screenshots/`. |

---

### Como Executar o Projeto

O projeto utiliza o **Maven Wrapper** embarcado, eliminando a necessidade de instalar ferramentas de compilação adicionais na máquina hospedeira.

#### Pré-requisitos
- **Java (JRE ou JDK) 17** ou superior instalado e disponível no terminal (`JAVA_HOME` ou no `PATH`).

---

### 📦 Tutorial: Compilação e Distribuição do Executável Standalone (JAR)

O projeto foi estruturado para que você possa gerar uma distribuição compilada única e autônoma (**Fat JAR / Uber JAR**). Esse arquivo empacota todo o código compilado da aplicação, os recursos gráficos e o runtime completo do OpenJFX em um único arquivo de aproximadamente ~9.1 MB (`fade-to-black.jar`).

---

#### 1. Como Compilar o Jogo (Gerar o `fade-to-black.jar`)

Para compilar do zero e gerar o arquivo executável final, execute o comando abaixo no terminal na pasta raiz do projeto:

**No Windows (PowerShell / CMD):**
```powershell
.\mvnw.cmd clean package -DskipTests
```

**No Linux ou macOS (Bash):**
```bash
./mvnw clean package -DskipTests
```

> **O que o Maven faz nos bastidores?**  
> 1. Compila todas as classes em bytecode compativel com Java 17 (`target/classes`);
> 2. Executa o `maven-assembly-plugin` (versão 3.7.1) com o descritor `jar-with-dependencies`;
> 3. Descompacta e embute os binários gráficos do JavaFX (`javafx-controls` e `javafx-graphics`);
> 4. Insere no manifesto `META-INF/MANIFEST.MF` a diretiva `Main-Class: cloud.plataformatech.fadetoblack.app.Launcher`;
> 5. Gera o arquivo final pronto para distribuição: `target/fade-to-black.jar` (e cópia opcional na raiz `fade-to-black.jar`).

---

#### 2. Como Abrir o Jogo via Duplo Clique no `.jar`

**Sim! Você pode abrir o jogo dando apenas um duplo clique diretamente no arquivo `fade-to-black.jar`.**

Como o manifesto do JAR já aponta para a classe `Launcher`, o Windows identifica o arquivo como uma aplicação executável e invoca o `javaw.exe` automaticamente.

##### ⚠️ O que fazer se o duplo clique abrir o WinRAR/7-Zip ou não fizer nada?
Em algumas máquinas Windows, programas descompactadores (como WinRAR ou 7-Zip) sequestram a extensão `.jar` para si, abrindo o jogo como se fosse um arquivo compactado, ou o Windows não tem o `-jar` configurado no registro. Caso isso aconteça, você tem três opções simples:

* **Opção A (Mais Fácil):** Dê um duplo clique no arquivo **[`jogar.bat`](jogar.bat)** (ou execute `./jogar.sh` no Linux/macOS). O script garante a execução com o comando `java -jar` correto em 100% dos computadores.
* **Opção B (Configurar Duplo Clique Permanente no Windows):**
  1. Clique com o **botão direito** no arquivo `fade-to-black.jar` $\to$ **Abrir com** $\to$ **Escolher outro aplicativo**;
  2. Procure por `Java(TM) Platform SE binary` ou navegue até `C:\Arquivos de Programas\Java\...\bin\javaw.exe`;
  3. Marque a caixa de seleção: **"Sempre usar este aplicativo para abrir arquivos .jar"** e clique em OK.
* **Opção C (Via Terminal):**
  ```powershell
  java -jar fade-to-black.jar
  ```

---

#### 3. Como Rodar em Qualquer Computador (com apenas o JRE 17+)
Para enviar o jogo para outra pessoa ou testar em outro computador:
1. Copie apenas o arquivo **`fade-to-black.jar`** (e opcionalmente o script `jogar.bat`);
2. O computador de destino só precisa ter o **Java 17 (JRE ou JDK)** instalado;
3. Não é necessário ter Maven, Git, Eclipse, VS Code ou qualquer SDK configurado. O jogo roda instantaneamente!

---

### 🛠️ Execução em Modo de Desenvolvimento (Maven Wrapper)

Caso queira executar diretamente a partir do código-fonte utilizando o Maven Wrapper embarcado:

#### Execução Interativa:

**No Windows (PowerShell / Prompt de Comando):**
```powershell
.\mvnw.cmd clean javafx:run
```

**No Linux ou macOS (Bash):**
```bash
./mvnw clean javafx:run
```

#### Exportação Autônoma de Capturas de Tela:
O motor possui uma rotina automatizada que simula os biomas, recalcula o A* e regrava as 5 imagens de demonstração técnica:
```powershell
.\mvnw.cmd javafx:run "-Djavafx.args=--capture-screenshots"
```

---

## 🐳 Deploy na Web via Docker, Portainer e NGINX UI

O projeto inclui suporte nativo a contêineres Docker com **Web-Streaming gráfico em tempo real** através do **noVNC + Xvfb**. Isso permite que o jogo em JavaFX seja executado em um servidor Linux e jogado diretamente em qualquer navegador Web (Chrome, Edge, Firefox, Safari ou celular), sem que o jogador precise instalar nada.

```mermaid
flowchart LR
    User["🌐 Jogador no Navegador\n(PC, Tablet ou Celular)"]
    NginxUI["🛡️ NGINX UI / Proxy Host\n(SSL HTTPS + WebSockets)"]
    Docker["📦 Container Docker (fade-to-black-game)\n• noVNC (Porta 8080)\n• Xvfb (Display Virtual :0)\n• JavaFX (fade-to-black.jar)"]

    User -->|HTTPS :443 / WSS| NginxUI
    NginxUI -->|Proxy Reverso :18088| Docker
```

---

### 1. Passo a Passo no Portainer

Como o projeto utiliza um [`Dockerfile`](Dockerfile) próprio (*Multi-stage Build*), a compilação precisa ter acesso ao código-fonte e ao `pom.xml`. Há três maneiras recomendadas de realizar o deploy no **Portainer**:

#### Opção A: Padrão `/srv/stacks` + Build Automático pelo Web Editor do Portainer (Recomendado)
> **Pré-requisito único no Portainer:**  
> Para que o **Web Editor** do Portainer enxergue o `Dockerfile` e compile automaticamente a partir da sua pasta física, o contêiner do próprio **Portainer** deve possuir o mapeamento de volume **`/srv/stacks:/srv/stacks`** configurado em sua inicialização.

1. **No servidor Docker, clone o repositório para a pasta da stack:**
   ```bash
   cd /srv/stacks
   git clone https://github.com/Blimabru/sentinela.git fade-to-black
   ```

2. **No Portainer (`Stacks` $\to$ `Add stack` $\to$ `Web editor`):**  
   Cole o conteúdo do [`docker-compose.yml`](docker-compose.yml) (já incluindo o bloco `build:` apontando para `${APP_VOLUME:-/srv/stacks/fade-to-black}`):

   ```yaml
   services:
     fade-to-black-game:
       build:
         context: ${APP_VOLUME:-/srv/stacks/fade-to-black}
         dockerfile: Dockerfile
       image: fade-to-black-game:latest
       container_name: fade-to-black-game
       restart: unless-stopped
       ports:
         - "${HOST_IP:-10.100.2.101}:${HOST_PORT:-18088}:8080"
       environment:
         - DISPLAY_WIDTH=${DISPLAY_WIDTH:-1600}
         - DISPLAY_HEIGHT=${DISPLAY_HEIGHT:-1200}
         - TZ=${TZ:-America/Bahia}
       volumes:
         - "${APP_VOLUME:-/srv/stacks/fade-to-black}/screenshots:/app/docs/screenshots"
       healthcheck:
         test: ["CMD-SHELL", "pgrep -x Xvfb >/dev/null && pgrep -f '[j]ar /app/fade-to-black.jar' >/dev/null && python3 -c 'import urllib.request; urllib.request.urlopen(\"http://127.0.0.1:8080/\", timeout=2)' >/dev/null 2>&1"]
         interval: 15s
         timeout: 5s
         retries: 3
         start_period: 20s
       logging:
         driver: "json-file"
         options:
           max-size: "10m"
           max-file: "3"
   ```

3. **Cadastre as variáveis na seção *Environment variables* do Portainer** (veja a tabela abaixo) e clique em **Deploy the stack**.  
   *(Quando precisar atualizar o jogo posteriormente, consulte a seção **[4. Passo a Passo para Atualizar o Deploy no Servidor](#4-passo-a-passo-para-atualizar-o-deploy-no-servidor)** abaixo.)*

#### Opção B: Via Git Repository no Portainer (Sem Pasta Física Prévia)
1. No Portainer, vá em **Stacks** $\to$ **Add stack**;
2. Dê um nome à stack (ex: `fade-to-black`) e selecione o método **Repository**;
3. Insira a URL `https://github.com/Blimabru/sentinela.git` e selecione a branch `main`;
4. Em **Compose path**, mantenha `docker-compose.yml` *(nota: caso não exista a pasta em `/srv/stacks` no host, informe `APP_VOLUME=.` ou altere `context: .`)*;
5. Configure as variáveis desejadas em **Environment variables** e clique em **Deploy the stack**.

#### Opção C: Via Docker Compose Direto na Pasta (`/srv/stacks/fade-to-black`)
Se preferir subir diretamente via terminal na VM:
```bash
cd /srv/stacks/fade-to-black
sudo docker compose up -d --build
```

---

#### 📋 Variáveis de Ambiente para Configurar no Portainer

Na tela de criação/edição da Stack no Portainer, role até **Environment variables** e cadastre as variáveis abaixo (todas possuem valores padrão de *fallback* definidos via `:-`, tornando o preenchimento flexível):

| Variável | Valor Padrão | Exemplo | Descrição Técnica |
| :--- | :--- | :--- | :--- |
| **`HOST_IP`** | `10.100.2.101` | `10.100.2.101` | Endereço IP privado da interface de rede da VM Docker onde a porta será vinculada. Use `0.0.0.0` caso deseje escutar em todas as interfaces. |
| **`HOST_PORT`** | `18088` | `18088` | Porta TCP exposta no servidor host e consumida pelo Proxy Reverso (NGINX UI). |
| **`APP_VOLUME`** | `/srv/stacks/fade-to-black` | `/srv/stacks/fade-to-black` | Pasta raiz da stack no servidor host onde será gravada a subpasta persistente `screenshots/` (capturas da tecla `F12`). |
| **`DISPLAY_WIDTH`** | `1600` | `1600` | Largura em pixels do framebuffer Xvfb (padrão HiDPI 2x = `1600` para escalonamento vetorial nítido). |
| **`DISPLAY_HEIGHT`** | `1200` | `1200` | Altura em pixels do framebuffer Xvfb (padrão HiDPI 2x = `1200`). |
| **`TZ`** | `America/Bahia` | `America/Bahia` | Fuso horário padrão do sistema operacional interno do contêiner para registros e timestamps. |

> **Dica (Colagem Rápida no Portainer):** Clique em **Advanced mode** dentro da seção *Environment variables* do Portainer e cole diretamente o bloco abaixo ajustando os seus valores:
> ```env
> HOST_IP=10.100.2.101
> HOST_PORT=18088
> APP_VOLUME=/srv/stacks/fade-to-black
> DISPLAY_WIDTH=1600
> DISPLAY_HEIGHT=1200
> TZ=America/Bahia
> ```

---

### 2. Configuração no NGINX UI

Como o **noVNC** utiliza conexões persistentes via **WebSockets** para transmitir os quadros do Canvas e os eventos de teclado em tempo real, o Proxy Reverso deve obrigatoriamente encaminhar os cabeçalhos de *Upgrade*.

1. Acesse o painel do **NGINX UI** e vá em **Sites** (ou **Web Sites**) $\to$ **Add Site**;
2. Configure o domínio desejado (ex: `fadetoblack.seudominio.com`), ative o certificado **SSL (Let's Encrypt)** e configure o bloco **`location /`** com Proxy Reverso:

```nginx
location / {
    # Se estiverem na mesma rede Docker, use http://fade-to-black-game:8080;
    # Se o NGINX UI estiver no host ou em outra VM, use http://IP_DO_SERVIDOR:18088;
    proxy_pass http://10.100.2.101:18088;

    # Obrigatório para WebSockets (noVNC / websockify)
    proxy_http_version 1.1;
    proxy_set_header Upgrade $http_upgrade;
    proxy_set_header Connection "upgrade";

    # Cabeçalhos padrão de Proxy Reverso
    proxy_set_header Host $host;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto $scheme;

    # Evita desconexão durante pausas sem movimento
    proxy_read_timeout 86400s;
    proxy_send_timeout 86400s;
}
```

> **Dica (se estiver usando Nginx Proxy Manager / NPM):** Ao criar o *Proxy Host*, aponte para a porta `18088` (ou `fade-to-black-game:8080` na mesma rede Docker), ative a chave **Websockets Support** (`[x]`) e habilite o SSL na aba correspondente.

---

### 3. Acessando e Jogando no Navegador

Ao acessar `https://fadetoblack.seudominio.com` no seu navegador:
- A página se conecta instantaneamente ao servidor via WebSocket;
- O jogo ajusta a resolução do canvas automaticamente ao tamanho da janela do navegador;
- Os comandos de teclado (`WASD`, `Q`, `E`, `H`, `T` e mouse) respondem com baixa latência em 60 FPS direto na aba da web!

---

### 4. Passo a Passo para Atualizar o Deploy no Servidor

Como a imagem `fade-to-black-game:latest` é compilada localmente a partir do [`Dockerfile`](Dockerfile), apenas clicar em **Recreate** ou **Update the stack** no Portainer reutiliza a imagem antiga em cache. Siga os passos abaixo sempre que houver código novo no GitHub:

#### Etapa 1 — Enviar as alterações do seu PC para o GitHub
No computador de desenvolvimento:
```powershell
git push origin main
```

#### Etapa 2 — Baixar o código e recompilar a imagem na VM Docker
Conecte-se via SSH ao servidor onde está o diretório da stack e execute:
```bash
cd /srv/stacks/fade-to-black
sudo git pull
sudo docker compose build --no-cache
```
> *O parâmetro `--no-cache` força o Docker a copiar os arquivos atualizados e recompilar o `fade-to-black.jar` do zero.*

#### Etapa 3 — Reiniciar o contêiner com a imagem nova
Escolha de acordo com a forma como você gerencia suas variáveis de ambiente:

- **Se você usa as *Environment variables* dentro do Portainer (Recomendado para Portainer):**
  1. No Portainer, acesse **Stacks** $\to$ **`fade-to-black`** $\to$ aba **Editor**;
  2. Confira em **Environment variables** se `DISPLAY_WIDTH` (`1600`), `DISPLAY_HEIGHT` (`1200`), `HOST_IP` e `HOST_PORT` estão corretos *(valores antigos salvos no Portainer sobrescrevem o padrão do Compose)*;
  3. Clique em **Update the stack** — **não** marque *"Re-pull image and redeploy"* (a imagem é local e acabou de ser compilada na Etapa 2) — ou vá no contêiner `fade-to-black-game` e clique em **Recreate**.

- **Se você gerencia tudo via arquivo `.env` e terminal na VM:**
  ```bash
  cd /srv/stacks/fade-to-black
  sudo docker compose up -d --force-recreate
  ```
  *(Não execute esse comando pelo terminal sem um `.env` caso suas portas como `HOST_PORT` existam apenas na interface do Portainer, senão o Compose aplicará os valores padrão do YAML.)*

#### Etapa 4 — Validar logs e limpar cache do navegador
1. Confira na VM se o contêiner subiu usando a nova imagem e resolução esperada:
   ```bash
   sudo docker logs fade-to-black-game --tail 25
   ```
   Verifique a presença de linhas como `[1/4] Iniciando Display Virtual Xvfb (:0) 1600x1200x24 (Escala 2.00x)...`.
2. No navegador, pressione **Ctrl + F5** para limpar o cache do cliente Web (`noVNC`) e carregar a nova sessão.

---

*Project Fade to Black — IA Clássica para Agentes Autônomos (A\*, FSM, Percepção), Engenharia de Software e Simulação Física 2D.*
