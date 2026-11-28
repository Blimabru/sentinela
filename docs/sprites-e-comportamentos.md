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
