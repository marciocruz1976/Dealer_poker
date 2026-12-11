# Dealer Poker

Dealer eletrônico de **Texas Hold'em** para jogar em casa. Cada jogador recebe as cartas no próprio celular, as cartas comunitárias aparecem numa TV ou monitor, e o organizador controla a mão por um painel.

Tudo roda na rede Wi-Fi local. Ninguém precisa instalar nada além do servidor.

## Como rodar

Você precisa do [Node.js](https://nodejs.org) 16 ou mais novo.

```bash
npm install
npm start
```

O terminal mostra os endereços e o PIN do gerenciador, por exemplo:

```
Servidor rodando na porta 3000
  Jogadores:   http://192.168.1.113:3000/jogador.html
  Mesa:        http://192.168.1.113:3000/mesa.html
  Gerenciador: http://192.168.1.113:3000/gerenciador
  PIN do gerenciador: 4821
```

O PIN muda a cada vez que o servidor inicia. Para usar um PIN fixo:

```bash
DEALER_PIN=1234 npm start          # Linux / macOS
set DEALER_PIN=1234 && npm start   # Windows (cmd)
```

## Telas

| Tela | Onde abrir | Para quê |
|---|---|---|
| `jogador.html` | Celular de cada jogador | Pegar e ver as 2 cartas da mão |
| `mesa.html` | TV / monitor | Mostrar flop, turn e river |
| `gerenciador` | Computador ou celular do organizador | Controlar a mão (pede o PIN) |

## Uma mão, passo a passo

1. **Gerenciador:** informe o número de jogadores e clique em **Liberar rodada**.
2. **Jogadores:** cada um toca em **Pegar cartas** no celular.
3. **Gerenciador:** **Bloquear jogadores** encerra a distribuição. O flop também encerra, se você esquecer.
4. **Gerenciador:** **Flop**, **Turn** e **River**, nessa ordem. Uma carta é queimada antes de cada etapa, como na mesa real.
5. **Nova mão (resetar)** embaralha de novo e limpa as telas de todos.

No gerenciador, **Alt+Q** mostra um painel de conferência com o baralho restante, as mãos dos jogadores e as cartas queimadas.

## Regras que o servidor garante

- O baralho é embaralhado uma vez por mão, com Fisher–Yates e gerador criptográfico.
- Cada celular recebe no máximo 2 cartas por mão. Se o jogador recarregar a página, as mesmas cartas aparecem de novo.
- A mesa e os jogadores **não** conseguem ver as cartas dos outros. Só o gerenciador, com o PIN, vê tudo.
- Flop, turn e river só podem ser abertos na ordem certa.

## Rotas da API

Públicas:
- `GET /api/jogador?token=...`: fase da mão e cartas deste jogador
- `POST /api/pegar-cartas` `{ token }`: recebe as 2 cartas
- `GET /api/mesa`: cartas comunitárias

Gerenciador (cabeçalho `x-pin`):
- `GET /api/admin/estado`
- `POST /api/admin/resetar`
- `POST /api/admin/liberar` `{ numeroJogadores }`
- `POST /api/admin/bloquear`
- `POST /api/admin/flop` · `/turn` · `/river`
