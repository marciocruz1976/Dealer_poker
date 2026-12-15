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
| `gerenciador` | Computador ou celular do organizador | Controlar a mão (pede o PIN) e jogar também |

## Convidando os jogadores

Há duas formas, e nenhuma depende de saber o IP:

- **QR Code na mesa:** enquanto os jogadores podem entrar, a `mesa.html` mostra um QR Code grande no meio, com o link embaixo. Cada um aponta a câmera do celular e entra direto. Quando o gerenciador bloqueia os jogadores (ou abre o flop), o QR Code some e a mesa fica livre para as cartas.
- **Link pelo gerenciador:** na área **Convidar jogadores**, use **Copiar link**, **Enviar no WhatsApp** ou **Mostrar QR Code**.

O link é montado na hora, então continua certo mesmo se o IP do PC mudar. Se o PC tiver placas de rede virtuais (VirtualBox, WSL, VPN), o servidor prefere o IP do Wi-Fi ou do cabo de rede.

## Abrindo a mesa na TV sem digitar o endereço todo

Digitar `http://192.168.1.113:3000/mesa.html` com o controle da TV é chato. Por isso existe uma tela de entrada publicada no GitHub:

**https://marciocruz1976.github.io/Dealer_poker/**

1. Abra esse endereço no navegador da TV uma vez e salve nos favoritos.
2. Digite só o **final do IP**, que o terminal mostra (ex.: `113`), e aperte OK. A tela monta o endereço e abre a mesa.
3. Da próxima vez, ela já mostra o botão **Abrir de novo**, com o último IP.

Ela também entende o IP inteiro sem pontos (`1921681113`) ou com pontos. Se a sua rede não começa com `192.168.1.`, mude em **Ajustes**.

Outro atalho: digitar só `IP:3000` (ex.: `192.168.1.113:3000`) abre um menu com Mesa, Jogador e Gerenciador.

## App da mesa para tablet Android

Para usar um tablet como mesa sem navegador e sem serviços do Google, existe o app **Mesa Poker** (pasta `android/`). Ele funciona do Android 4.2 em diante, então roda em tablets antigos como o Dell Venue 8.

- Pede o final do IP, como a tela de entrada da TV, e abre a mesa em **tela cheia**, deitada
- Mantém a **tela sempre acesa** durante o jogo
- Lembra o último IP e **abre sozinho** depois de 3 segundos; toque no campo para trocar
- O botão **voltar** sai da mesa para a tela do IP

**Como instalar:** baixe o `public/app/MesaPoker.apk` no PC, copie para o tablet pelo cabo USB, ative *Configurações → Segurança → Fontes desconhecidas* e toque no arquivo para instalar.

O APK é compilado automaticamente pelo GitHub Actions sempre que algo muda na pasta `android/`.

## Apps extras para o tablet: Leitor de PDF e Vídeos

Na pasta `tablet/` ficam dois apps simples para o tablet antigo (Android 4.2 ou mais novo, como o Dell Venue 8), **sem internet e sem serviços do Google**:

- **Leitor de PDF** (`public/app/LeitorPDF.apk`): acha sozinho todos os PDFs do tablet e do cartão SD, mostra os abertos por último primeiro e lembra a página onde você parou. As páginas rolam para cima e para baixo; o zoom é com dois dedos (pinça) ou com os botões − e +. Toque no número da página para pular direto para outra.
- **Vídeos** (`public/app/Videos.apk`): mostra todos os vídeos do tablet em grade, com miniatura. Toca em tela cheia, lembra onde parou e, no fim, passa para o próximo. Toca os formatos que o próprio tablet aceita (MP4 com H.264 é o mais garantido).

Nos dois apps, o botão **Pastas** abre um navegador para achar um arquivo em qualquer pasta. **Toque e segure** num arquivo, na lista ou nas pastas, para marcar ou desmarcar como favorito. O botão **☆ Favoritos** mostra só os favoritos. Em celulares com Android 11 ou mais novo, o Leitor de PDF pede o "acesso a todos os arquivos" (sem ele o Android esconde os PDFs).

Para instalar, siga o mesmo caminho do Mesa Poker: copie os APKs pelo cabo USB e toque em cada um. Os PDFs e vídeos também vão pelo cabo, para qualquer pasta. Depois, toque em **Atualizar** no app.

## Uma mão, passo a passo

1. **Gerenciador:** informe o número de jogadores e clique em **Liberar rodada**.
2. **Jogadores:** cada um toca em **Pegar cartas** no celular.
3. **Gerenciador:** **Bloquear jogadores** encerra a distribuição. O flop também encerra, se você esquecer.
4. **Gerenciador:** **Flop**, **Turn** e **River**, nessa ordem. Uma carta é queimada antes de cada etapa, como na mesa real.
5. **Nova mão (resetar)** embaralha de novo e limpa as telas de todos.

### O dealer também joga

O gerenciador tem a área **Minhas cartas**, que funciona igual ao celular de um jogador. Lembre de **se contar** no número de jogadores (3 amigos + você = 4). Suas cartas aparecem viradas; toque nelas ou em **Mostrar** para ver e esconda de novo depois. A cada nova mão elas voltam a ficar viradas.

## Regras que o servidor garante

- O baralho é embaralhado uma vez por mão, com Fisher–Yates e gerador criptográfico.
- Cada celular recebe no máximo 2 cartas por mão. Se o jogador recarregar a página, as mesmas cartas aparecem de novo.
- Ninguém vê as cartas dos outros nem a ordem do baralho, nem mesmo o gerenciador, porque o dealer também joga.
- Flop, turn e river só podem ser abertos na ordem certa.

## Rotas da API

Públicas:
- `GET /api/jogador?token=...`: fase da mão e cartas deste jogador
- `POST /api/pegar-cartas` `{ token }`: recebe as 2 cartas
- `GET /api/mesa`: cartas comunitárias
- `GET /api/convite`: link para os jogadores entrarem
- `GET /api/convite-qrcode.svg`: QR Code desse link

Gerenciador (cabeçalho `x-pin`):
- `GET /api/admin/estado`
- `POST /api/admin/resetar`
- `POST /api/admin/liberar` `{ numeroJogadores }`
- `POST /api/admin/bloquear`
- `POST /api/admin/flop` · `/turn` · `/river`

## Cartas

As cartas são desenhos vetoriais (SVG), nítidos em qualquer tamanho de tela, com índices grandes nos cantos para ler de longe. Elas são geradas pelo script `ferramentas/gerar-cartas.js`. Para mudar cores ou desenhos, edite o script e rode:

```bash
npm run cartas
```
