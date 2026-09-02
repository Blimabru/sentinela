# Documentação Técnica — Navegação e Inteligência Artificial (*Project Fade to Black*)

Este documento apresenta os aspectos técnicos referentes à conversão do mapa em estrutura navegável, à função heurística adotada, ao modelo de movimentação dos agentes autônomos, aos procedimentos de execução e teste, bem como aos integrantes responsáveis pela implementação do projeto.

---

## 1. Conversão do *Tilemap* em Estrutura Navegável

No projeto, o ambiente bidimensional é gerenciado pela classe `TileMap`, que representa cada bioma (`FOREST`, `DUNGEON` e `LAVA`, catalogados no enum `MapType`) como uma matriz discreta de dimensões `40 × 30` células (`Tile[cols][rows]`), em que cada célula possui tamanho lógico quadrado fixo de `40 × 40` pixels (`TILE_SIZE = 40`, totalizando `1600 × 1200` pixels por cenário).

Cada elemento `Tile` da matriz armazena:
- **Coordenadas discretas imutáveis** `(col, row)`;
- **Camada geológica permanente (`baseType`)**, tipada pelo enum `TerrainType`;
- **Camada transitória opcional (`dynamicOverride`)**, controlada por instâncias de `DynamicObstacle` (portões de ferro, portas deslizantes e pontes levadiças), resolvida em tempo real por `Tile.getEffectiveType()`.

Para a navegação dos agentes autônomos, o motor de busca `AStarPathfinder` interpreta essa matriz diretamente como um **grafo ponderado em grade ortogonal (4-conexa)**, sem necessidade de duplicar estruturas de dados:

1. **Vértices (`Node`):** cada célula `(col, row)` do `TileMap` corresponde a um vértice (`Node`), o qual encapsula suas coordenadas matriciais, os custos $G(n)$ e $H(n)$, o índice sequencial de passo (`stepIndex`) e a referência ao nó antecessor (`parent`) para reconstrução da rota.
2. **Arestas e pesos dinâmicos (Padrão *Strategy*):** a existência e o peso das arestas de entrada em cada célula são determinados dinamicamente durante a busca por meio de duas estratégias injetadas por `EnemyArchetype`:
   - **Regra de passabilidade (`Predicate<Tile>`):** células sólidas (`WALL`, `WATER` e `GATE_BARRIER`) não possuem arestas navegáveis (`walkable = false`). A lava (`LAVA`) é bloqueada para o algoritmo padrão e para o Morcego, mas é considerada transitável para o Demônio e para o chefe final (`EnemyArchetype.DEMON.canWalkOn`), criando grafos distintos sobre o mesmo cenário.
   - **Função de custo (`TerrainCostModifier`):** define o peso inteiro $C(n) \ge 1$ da travessia conforme o terreno efetivo:
     - Piso neutro (`STONE_FLOOR`, `GRASS`, `BASALT_FLOOR`, `OBSIDIAN`, `PORTAL` e `BRIDGE_PLANK`): custo **1**;
     - Lamaçal Denso (`MUD`): custo **2**;
     - Cinzas Vulcânicas (`ASH`): custo **3**;
     - Piche Viscoso (`TAR`): custo **4**.
     - O arquétipo **Morcego (`BAT`)** atenua penalidades pela metade: $C_{ef} = \max\left(1, \left\lfloor \frac{C + 1}{2} \right\rfloor\right)$.
     - O arquétipo **Demônio (`DEMON`)** atribui custo **1** à `LAVA`.
3. **Mapeamento entre espaço contínuo e discreto:** em `Enemy.recalculatePath`, as posições contínuas em pixels do agente e do alvo são convertidas para coordenadas da matriz dividindo o centro da *hitbox* por `TILE_SIZE`. Caso o alvo esteja sobre um *tile* inacessível ao arquétipo (por exemplo, o jogador sobre a lava sendo perseguido por um Morcego), o método `nearestWalkableCell` realiza uma busca em anéis concêntricos (raio de 1 a 6 células) para definir como destino a margem transitável mais próxima.
4. **Atualização em ambiente dinâmico:** quando portões ou pontes mudam de estado em `TileMap.update`, o `GameWorld` notifica os agentes (`requestReplan()`). Adicionalmente, o método `Enemy.isCurrentPathBlocked()` verifica os próximos 3 *waypoints* da rota atual a cada quadro (*lookahead*), disparando o replanejamento imediato em caso de obstrução repentina.

---

## 2. Função Heurística Utilizada

A busca informada implementada em `AStarPathfinder` utiliza a função de avaliação clássica do algoritmo **A\***:

$$F(n) = G(n) + H(n)$$

em que:
- **$G(n)$** representa o custo real acumulado da origem até o nó $n$, somando os pesos de terreno atribuídos ao arquétipo em cada transição;
- **$H(n)$** corresponde à **Distância de Manhattan**, calculada pelo método `AStarPathfinder.calculateManhattanDistance(Node a, Node b)`:

$$H(n) = |\text{col}_n - \text{col}_{\text{alvo}}| + |\text{row}_n - \text{row}_{\text{alvo}}|$$

### Propriedades e Critério de Desempate
- **Admissibilidade e consistência:** como a grade permite apenas deslocamentos ortogonais e o algoritmo garante custo mínimo de passo `stepCost >= 1`, a Distância de Manhattan jamais superestima o custo real restante até o objetivo, preservando a admissibilidade e a consistência da heurística.
- **Ordenação e desempate:** a fronteira de busca (`openSet`) é mantida em uma `PriorityQueue<Node>` ordenada por `Node.compareTo`. Em caso de empate no valor de $F(n)$, prioriza-se o nó com **menor valor de $H(n)$** (geometricamente mais próximo do alvo), reduzindo expansões laterais redundantes. O conjunto de nós já avaliados (`closedSet`) utiliza `HashSet<Node>` indexado exclusivamente por `(col, row)` para consultas em tempo constante médio $O(1)$.

---

## 3. Movimentos Permitidos ao Agente

A movimentação dos agentes autônomos distingue o **planejamento discreto no grafo** da **execução contínua no espaço 2D**, variando conforme o arquétipo:

### 3.1. Movimentos no Grafo de Busca (A\*)
Na etapa de planejamento (`AStarPathfinder.getNeighbors`), são permitidos **exclusivamente 4 movimentos cardeais (conectividade ortogonal / 4-way)**:
- **Norte:** $(\Delta \text{col} = 0,\ \Delta \text{row} = -1)$
- **Sul:** $(\Delta \text{col} = 0,\ \Delta \text{row} = +1)$
- **Oeste:** $(\Delta \text{col} = -1,\ \Delta \text{row} = 0)$
- **Leste:** $(\Delta \text{col} = +1,\ \Delta \text{row} = 0)$

Movimentos diagonais na grade são intencionalmente vedados para manter compatibilidade estrita com a métrica de Manhattan e evitar que os agentes efetuem corte de quinas e colidam ou fiquem presos em vértices de paredes adjacentes.

### 3.2. Execução Contínua e Comportamento por Arquétipo
- **Demônio (`DEMON`) e Chefe Final (`Senhor do Fogo`):** convertem a sequência de nós retornada pelo A\* em deslocamento vetorial contínuo (*waypoint steering* em `Enemy.followPath`), alinhando o centro do agente ao centro de cada *tile* da rota com tolerância de chegada de `3.0 px`. Podem caminhar sobre `LAVA` sem penalidade de velocidade, aceleram em `FÚRIA MELEE` (`+30%` de velocidade abaixo de `160 px`) e interrompem o deslocamento temporariamente durante `CONJURANDO FOGO` (`0,55 s` no Demônio comum; `0,65 s` ou `0,45 s` no chefe) quando possuem linha de visão livre (`hasLineOfSight`).
- **Morcego (`BAT`):** utiliza o A\* ortogonal (evitando `LAVA`, `WALL`, `WATER` e obstáculos fechados, com atenuação de custos para lama, piche e cinzas) aliado ao *waypoint steering* contínuo, executando também rajadas de velocidade (`BOTE RASANTE`, fator `1,5x` por `0,40 s`) quando se aproxima a menos de `120 px` do jogador.
- **Espírito (`GHOST`):** exceção incorpórea que não utiliza o grafo A\* (`canPhaseThroughWalls() == true`). Desloca-se por **vetores contínuos diretos (*seek* em linha reta)** em direção ao alvo (`Enemy.floatTowards`), atravessando paredes, rios, portões e pontes fechadas, respeitando apenas os limites externos do mapa.

Todos os agentes iniciam em estado `VIGIANDO` e passam a perseguir o jogador apenas quando este ingressa no raio de detecção (`280 px` para Demônio, `320 px` para Espírito, `360 px` para Morcego e `420 px` para o chefe) ou quando sofrem dano, retornando ao ponto de origem (`RETORNANDO`) caso o jogador se afaste além de `1,6×` esse alcance (histerese).

---

## 4. Como Executar e Testar a Funcionalidade

### 4.1. Pré-requisitos
- **Java JDK ou JRE 17** (ou superior) instalado e configurado no `PATH` / `JAVA_HOME`.
- O projeto embarca o **Maven Wrapper** (`mvnw.cmd` para Windows e `mvnw` para Linux/macOS), dispensando a instalação prévia do Apache Maven.

### 4.2. Execução Direta pelo Código-Fonte (Modo Desenvolvimento)
Na pasta raiz do repositório, execute:

- **Windows (PowerShell ou CMD):**
  ```powershell
  .\mvnw.cmd clean javafx:run
  ```
- **Linux ou macOS:**
  ```bash
  ./mvnw clean javafx:run
  ```

### 4.3. Compilação e Execução via Executável Standalone (*Fat JAR*)
1. Para compilar e empacotar a aplicação com as dependências do JavaFX em `target/fade-to-black.jar`:
   ```powershell
   .\mvnw.cmd clean package -DskipTests
   ```
   *(Em Linux/macOS: `./mvnw clean package -DskipTests`)*
2. Para executar o pacote gerado:
   ```powershell
   java -jar target/fade-to-black.jar
   ```
   Alternativamente, podem ser utilizados os scripts auxiliares **`jogar.bat`** (Windows) ou **`./jogar.sh`** (Linux/macOS), que recompilam automaticamente o projeto quando a pasta `src/` está presente e inicializam o JAR.

### 4.4. Procedimentos de Teste e Validação
1. **Testes Interativos de Navegação e Replanejamento:**
   - **Movimentação (`W`, `A`, `S`, `D` ou Setas):** deslocar o protagonista pelos diferentes terrenos (lama, piche, cinzas, obsidiana e lava) para observar o desvio de rotas entre Demônio, Morcego e Espírito.
   - **Obstáculos Dinâmicos (`ESPAÇO`):** próximo a portões, portas deslizantes ou pontes levadiças (até `100 px`), alternar manualmente o estado de passagem e verificar o recálculo imediato das rotas A\*.
   - **Troca Rápida de Biomas (`T`):** alternar ciclicamente entre *Floresta Corrompida*, *Masmorra Sombria* e *Terras do Fogo* para validar os três mapas de `40 × 30` *tiles* e a arena do chefe final.
   - **Telemetria na HUD (`H`):** alternar o nível de exibição de métricas na barra superior (FPS, $\Delta t$ e quantidade de agentes ativos).
   - **Captura de Tela (`F12`):** exportar registros visuais em PNG para `docs/screenshots/`.
2. **Simulação Automatizada Determinística (`--capture-screenshots`):**
   - Execute o comando abaixo para rodar cenários pré-configurados em memória nos três biomas, acionar o A\* com alternância de obstáculos dinâmicos e exportar as 5 capturas técnicas em `docs/screenshots/`:
     ```powershell
     .\mvnw.cmd javafx:run "-Djavafx.args=--capture-screenshots"
     ```
3. **Observação sobre Testes Unitários:** embora o `pom.xml` declare as dependências do JUnit 5 (`5.10.2`), não há suíte de testes unitários automatizados em `src/test` nesta versão; a verificação funcional é realizada pela execução interativa e pelo modo de simulação determinística descrito acima.

---

## 5. Integrantes Participantes da Implementação

De acordo com o histórico de contribuições registrado no repositório Git do projeto, participaram do desenvolvimento:

- **Bruno Lima** (`bru.no@outlook.com.br`) — Estruturação inicial do projeto, *game loop* em JavaFX, construção do `TileMap`, sistema de colisões AABB, implementação e instrumentação do algoritmo `AStarPathfinder`, arquétipos de inimigos (`EnemyArchetype`), obstáculos dinâmicos, biomas/portais, pipeline de renderização HiDPI, empacotamento Maven/*Fat JAR*, ambiente Docker/noVNC e documentação técnica.
- **Gabriel** (`gabrielhferrazz` / `ferrazcoelhorodrigo@gmail.com`) — Implementação do sistema de combate, sprites e comportamentos dos inimigos, expansão do mapa da masmorra, tela de *game over*, fase de lava e ajustes finais.
- **Claudio Pales** (`Claudio Pales` / `claudio.palles.costa@gmail.com`) — Implementação do sistema de combate, interface/HUD e integração de funcionalidades via *pull requests*.
- **Raian Rocha** (`Raianrocha`) — Conversão temática para fantasia medieval e ajustes de animação.
