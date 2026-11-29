# Sprites pixel art (4 lados) e novos comportamentos

## Sprites

Todos os personagens agora são **pixel art 16x16, com 4 direções** (frente, costas, esquerda, direita),
desenhados em 2x na tela (32x32 = tamanho da hitbox). Os PNGs ficam em `src/main/resources/sprites/`:

| Arquivo | Conteúdo |
| :--- | :--- |
| `paladino.png` | Paladino: elmo prateado com pluma, tabardo azul-marinho com cruz dourada, escudo e espada. Vira para onde o mouse mira e anda com ciclo de 2 passos. |
| `demonio.png` | Demônio: corpo vermelho robusto, chifres escuros, olhos âmbar, garras. |
| `morcego.png` | Morcego: núcleo violeta-claro, asas violeta, olhos rubros, presas. Asas batem em 3 frames. |
| `fantasma.png` | Espírito: corpo ciano translúcido, olhos brancos, barra ondulada. Flutua em 3 frames. |
| `bola_de_fogo.png` | Bola de Fogo do Demônio (3 frames de tremulação). |

Layout das folhas de personagem: **linhas** = `DOWN, LEFT, RIGHT, UP`; **colunas** = 3 frames
(parado / passo esquerdo / passo direito; ou asa para cima / aberta / para baixo). `LEFT` é o espelho de `RIGHT`.

Para editar a arte, altere os grids ASCII em `tools/gerar_sprites.py` e rode:

```bash
pip install pillow
python3 tools/gerar_sprites.py
```

O código que carrega e desenha os sprites é `rendering/SpriteAtlas.java`. Se algum PNG faltar, o
`Renderer` volta automaticamente para os desenhos vetoriais antigos.

## Comportamentos novos

| Inimigo | O que mudou |
| :--- | :--- |
| **Morcego** | Velocidade base de 135 para **250 px/s** (o Paladino corre a 200). Recálculo de rota a cada 0,18 s. Quando chega a menos de 120 px dá um **bote rasante** (x1,5 de velocidade por 0,4 s, recarga de 2,2 s), com rastro visual. |
| **Espírito** | **Atravessa paredes**, portões e pontes fechadas: não usa A*, voa em linha reta até o Paladino. Fica mais translúcido enquanto está dentro de uma parede. O Raio de Luz some ao bater em parede, então um espírito dentro dela só pode ser atingido no corpo a corpo. |
| **Demônio** | Atira **Bola de Fogo**: com linha de visão livre e distância entre 90 e 340 px, para por 0,55 s (um orbe cresce na frente dele como aviso) e lança a bola na direção do Paladino. Dano 15, velocidade 230 px/s (dá para desviar), recarga de 2,8 s. A bola some ao bater em parede. |

Todos os números de equilíbrio são constantes no topo de `Enemy.java` (`BAT_*`, `FIREBALL_*`),
`Fireball.java` (`SPEED`, `DAMAGE`, `RADIUS`, `MAX_RANGE`) e `EnemyArchetype.java` (velocidade base).

## Masmorra Sombria maior (40 x 30 tiles)

O primeiro bioma agora tem **40 x 30 tiles (1600 x 1200 px, 4x a área da tela)** e uma câmera que acompanha
o Paladino (`GameWorld.getCameraX/Y`). As Terras do Fogo (ex-Pico Nevado) também têm 40 x 30 e rolam com a câmera.

- **Layout**: 9 salas em grade 3 x 3 (A, B, C / W, G, E / D, F, H) ligadas por corredores de 2 tiles. Há piche,
  lama, pilares, um altar no salão central e 5 portões/portas que alternam sozinhos. Portal da Floresta na sala
  inicial e portal das Terras do Fogo na sala sudeste. O desenho está em `TileMap.buildDungeonMap()`.
- **16 inimigos** (antes eram 3): 8 Demônios, 4 Morcegos e 4 Espíritos, distribuídos pelas salas. A sala inicial é
  quase vazia e a dificuldade sobe no salão central e na sala do portal. Posições em `GameWorld.spawnDungeonEnemies()`.
- **Detecção por distância**: os inimigos vigiam o ponto onde nasceram e só perseguem quando o Paladino chega
  perto (Demônio 280 px, Espírito 320 px, Morcego 360 px) ou quando levam dano. Se o Paladino se afasta além de
  1,6x esse alcance, eles voltam para casa. Sem isso os 16 inimigos correriam atrás do Paladino desde o início.
  Nos outros biomas o alcance é infinito (comportamento de antes).
- **Mira com câmera**: a direção do golpe e do Raio de Luz converte a posição do mouse para coordenadas do mundo.

## Menus com mouse e como abrir sempre a versão nova

- **Mouse nos menus**: no menu inicial, no de pausa e nas configurações, passar o cursor sobre uma opção a seleciona
  e clicar a confirma (o teclado continua funcionando). O clique que escolhe "Iniciar jornada" não vira um golpe.
  A posição dos botões fica em `rendering/MenuLayout.java`, usada tanto para desenhar quanto para detectar o mouse.
- **Sprites embutidos**: além dos PNGs em `src/main/resources/sprites/`, uma cópia em Base64 fica em
  `rendering/SpriteData.java` (gerada por `tools/gerar_sprites.py`). Se os PNGs não forem encontrados, o jogo usa essa
  cópia. O console mostra `[SpriteAtlas] sprites pixel art carregados.` quando está tudo certo.
- **`jogar.sh` / `jogar.bat`**: quando a pasta `src/` existe, o jogo é recompilado a cada abertura. Antes, os scripts
  abriam um `fade-to-black.jar` antigo se ele já existisse, e o jogo subia na versão velha (personagens quadrados).

## Tela de game over

Quando a vida do Paladino chega a 0 o mundo congela, o cenário escurece em vermelho e aparece o painel
**"VOCÊ MORREU"** com duas opções (teclado ou mouse):

- **Tentar novamente**: reinicia a partida do começo (sala inicial da Masmorra, vida cheia, Fé zerada, todos os inimigos de volta).
- **Sair**: volta ao menu inicial; "Iniciar jornada" começa uma partida nova.

Os botões só respondem depois de 0,8 s, para que um clique ou tecla do combate não escolha uma opção sem querer.
O estado fica em `GameWorld.isGameOver()/restart()`, o fluxo em `GameEngine.handleGameOver()` e o desenho em
`Renderer.drawGameOver()`.

## Floresta Corrompida: agora é o primeiro bioma (40 x 30 tiles)

- **Ordem do jogo**: Floresta -> Masmorra -> Terras do Fogo. A partida começa no acampamento (sudoeste) da Floresta; o
  portal no extremo nordeste leva à Masmorra, e o portal do canto sudeste da Masmorra leva às Terras do Fogo. Os portais
  de volta também existem. "Tentar novamente" e "Novo jogo" recomeçam na Floresta.
- **Layout** (`TileMap.buildForestMap()`): rio vertical na coluna 20 com 3 pontes levadiças em fases diferentes,
  afluente na linha 15 com ponte própria, acampamento cercado por paliçada com porta deslizante, bosques sólidos,
  lamaçais e poças de piche.
- **13 inimigos** (5 Demônios, 4 Morcegos, 4 Espíritos) em `GameWorld.spawnForestEnemies()`, com a mesma detecção por
  distância da Masmorra. O acampamento inicial começa vazio.
- **Telemetria da IA sobre os monstros removida**: os cartões com estado, A* e custo de rota que ficavam acima da
  cabeça dos inimigos não aparecem mais. O painel de estado sobre o Paladino e as linhas de rota A* dos monstros
  também foram removidos; a HUD do topo continua, e a tecla [H] alterna o nível de detalhe dela.

## Terras do Fogo: substitui o Pico Nevado (40 x 30 tiles)

O terceiro bioma agora é uma caldeira vulcânica do mesmo tamanho da Masmorra e da Floresta (`MapType.LAVA`).

- **Terrenos novos** (`TerrainType`), com a mesma mecânica dos antigos: `BASALT_FLOOR` (piso normal, custo 1),
  `ASH` (cinzas, custo 3 e 35% de velocidade, no lugar da neve profunda), `OBSIDIAN` (obsidiana polida, 135% de
  velocidade e inércia, no lugar do gelo) e `LAVA` (no lugar do abismo; monstros só cruzam sobre ponte, e o Paladino pode pisar nela, ver abaixo).
- **Layout** (`TileMap.buildLavaMap()`): rio de lava horizontal nas linhas 14 e 15 com 3 pontes levadiças em fases
  diferentes, paredões de basalto nas colunas 22 (norte) e 14 (sul) com portas deslizantes, riacho de lava vertical na
  coluna 27 com 2 pontes protegendo a câmara do portal, poças de lava, pistas de obsidiana e campos de cinzas.
- **Portais**: chegada pelo portal da Masmorra no noroeste (o Paladino aparece no tile 4,5) e portal de volta à Floresta
  no extremo sudeste. O portal noroeste leva de volta à Masmorra.
- **15 inimigos comuns** (7 Demônios, 4 Morcegos, 4 Espíritos) em `GameWorld.spawnLavaEnemies()`, com a mesma
  detecção por distância dos outros biomas grandes, **mais o chefe final** (veja abaixo).
- A lava é desenhada com brilho pulsante no `Renderer.drawLavaTile()`.
- **Lava pisável pelo Paladino**: `Tile.isWalkableForPlayer()` aceita a lava, então `Player.checkCollision` deixa o
  Paladino entrar nela. Dentro dela ele anda a 60% (`TerrainType.LAVA`) e perde `Player.LAVA_DAMAGE_PER_SECOND` (15)
  de vida por segundo, com o brilho vermelho de dano aceso.
- **Demônios andam na lava**: `EnemyArchetype.canWalkOn` deixa o Demônio (e o Senhor do Fogo) pisar na lava à vontade,
  sem lentidão e sem dano. O A* recebe essa regra como predicado de passagem e a lava custa 1 para eles. Morcegos e
  Espíritos seguem evitando a lava (Espíritos atravessam tudo em linha reta); se o Paladino estiver nela, Morcegos
  perseguem até a margem mais próxima (`Enemy.nearestWalkableCell`). Bolas de Fogo, Raios de Luz e a linha de visão
  passam por cima da lava (`Tile.blocksProjectiles()`), então um Demônio dentro dela também consegue atirar.
- **Ninguém fica preso**: quando um portão, porta ou ponte fecha (ciclo automático ou tecla de interação),
  `GameWorld.ejectTrappedEntities` move o Paladino e os monstros que estiverem na área dele para o ponto livre mais
  próximo, fora do obstáculo e em chão seguro. Espíritos atravessam paredes e não são movidos. Uma ponte erguida sobre
  lava não prende o Paladino nem os Demônios (ambos pisam na lava), mas prende Morcegos, que são empurrados para fora.

## Chefe final e tela de vitória

- **Senhor do Fogo** (`Enemy.createBoss`): um Demônio gigante (56 px, o sprite do Demônio ampliado e com coroa
  dourada) com **500 de vida** (20 golpes do Paladino). Guarda o portal de saída, no canto sudeste das Terras do Fogo,
  e acorda quando o Paladino chega a 420 px. Só existe nesse mapa e volta com vida cheia sempre que o mapa é carregado.
- **Ataques**: dispara um leque de **3 Bolas de Fogo** (cooldown de 2,2 s, conjuração de 0,65 s com um orbe de aviso
  maior que o do Demônio comum) e é 12% mais rápido que um Demônio. Abaixo de **50% de vida** entra em **fúria**:
  leque de **5 bolas**, cooldown de 1,5 s, conjuração de 0,45 s e 30% mais rápido (a aura fica laranja).
- **Barra de vida**: aparece sob a barra superior da HUD enquanto o chefe persegue o Paladino
  (`GameHud.drawBossBar`).
- **Vitória**: quando o chefe morre, `GameWorld` marca `victory`, congela o mundo e limpa os projéteis. O
  `GameEngine` mostra a tela **"VOCÊ VENCEU!"** (`Renderer.drawVictory`) com "Jogar novamente" (recomeça na Floresta)
  e "Sair" (volta ao menu inicial), no mesmo fluxo da tela de game over.
- Todos os valores de equilíbrio do chefe são constantes públicas no topo de `Enemy` (`BOSS_HEALTH`, `BOSS_SIZE`,
  `BOSS_ENRAGE_RATIO`, `BOSS_FIREBALL_MAX_RANGE`).
