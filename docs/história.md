# Sentinela Medieval - Temática e identidade

## Identidade do jogo

- **Nome:** Sentinela Medieval
- **Gênero e perspectiva:** exploração 2D top-down em fantasia medieval
- **Protagonista:** guerreiro em armadura de aço, com elmo, escudo e espada
- **Perseguidores:** lobos, zumbis, feiticeiros e um dragão voador

O guerreiro atravessa masmorras, florestas e picos nevados interligados por portais. Portões, pontes e terrenos difíceis criam rotas alternativas para a navegação A*.

## Arquétipos perseguidores

### Lobo

Predador terrestre ágil, com velocidade alta e perseguição direta.

### Zumbi

Perseguidor terrestre lento, que mantém a aproximação continuamente.

### Feiticeiro

Perseguidor terrestre de velocidade moderada. Aproxima-se do guerreiro e tenta manter algum espaço quando chega perto; não lança magias nem projéteis.

### Dragão

Predador alado com animação de asas. Seu voo ignora os modificadores de velocidade e custo de terrenos caminháveis, mas mantém a navegação A* e respeita paredes, água e outros tiles intransponíveis.

## Representação e direção

Os personagens são desenhados por formas vetoriais no `Canvas` JavaFX, sem imagens externas. Cada entidade guarda uma direção cardinal (`UP`, `DOWN`, `LEFT`, `RIGHT`); o renderer escolhe vistas frontais, traseiras e laterais de acordo com o último deslocamento, preservando as hitboxes originais de 32 x 32 pixels.

O escopo atual não inclui ataques, combate, dano, vida ou tela de Game Over. Os perseguidores apenas se movimentam pelo mapa e seguem o guerreiro.
