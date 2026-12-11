const express = require('express');
const crypto = require('crypto');
const os = require('os');
const path = require('path');

const app = express();
const PORT = process.env.PORT || 3000;

// PIN do gerenciador: defina DEALER_PIN para escolher um fixo.
// Se não definir, um PIN aleatório de 4 dígitos é gerado a cada início do servidor.
const PIN = process.env.DEALER_PIN || String(crypto.randomInt(0, 10000)).padStart(4, '0');

app.use(express.json());
app.use(express.static(path.join(__dirname, 'public')));

// ---------------------------------------------------------------------------
// Baralho
// ---------------------------------------------------------------------------

// Nome legível de cada imagem (carta1.png = 10♥, carta2.png = A♦, ...).
// Usado só no painel do gerenciador.
const NOMES_CARTAS = [
    '10♥', 'A♦', 'A♠', 'A♥', 'A♣', '5♥', '5♠', '5♦', '5♣', 'Q♥', 'Q♠', 'Q♦', 'J♣',
    'Q♣', '10♠', '10♦', '10♣', '2♥', '2♠', '2♦', '2♣', '9♥', '9♠', '9♦', '9♣', '8♥',
    '8♠', '8♦', '8♣', '4♥', '4♠', '4♦', '4♣', 'K♥', 'K♠', 'K♦', 'K♣', '6♥', '6♠',
    '6♦', '6♣', '7♥', '7♠', '7♦', '7♣', '3♥', '3♠', '3♦', '3♣', 'J♥', 'J♠', 'J♦',
];
const BARALHO_COMPLETO = NOMES_CARTAS.map((_, i) => `carta${i + 1}.png`);

function nomeDaCarta(arquivo) {
    const n = parseInt(arquivo.replace(/\D/g, ''), 10);
    return NOMES_CARTAS[n - 1] || arquivo;
}

// Embaralhamento Fisher–Yates com gerador criptográfico: todas as ordens
// têm a mesma chance (o antigo sort(() => Math.random() - 0.5) era viciado).
function embaralhar(array) {
    for (let i = array.length - 1; i > 0; i--) {
        const j = crypto.randomInt(i + 1);
        [array[i], array[j]] = [array[j], array[i]];
    }
    return array;
}

// ---------------------------------------------------------------------------
// Estado da mão
// ---------------------------------------------------------------------------
// Fases: aguardando -> distribuindo -> pre-flop -> flop -> turn -> river

let estado;

function novaMao() {
    estado = {
        maoId: crypto.randomUUID(),
        fase: 'aguardando',
        numeroJogadores: 0,
        baralho: embaralhar([...BARALHO_COMPLETO]), // embaralhado uma vez por mão
        mesa: [],
        queimadas: [],
        jogadores: new Map(), // token do jogador -> [carta, carta]
    };
}
novaMao();

function erro(res, status, mensagem) {
    return res.status(status).json({ erro: mensagem });
}

const TOKEN_VALIDO = /^[A-Za-z0-9-]{8,64}$/;

// ---------------------------------------------------------------------------
// Rotas públicas (jogadores e mesa)
// ---------------------------------------------------------------------------

// Estado para a tela do jogador. O token identifica o celular, então ao
// recarregar a página o jogador vê as mesmas cartas em vez de perdê-las.
app.get('/api/jogador', (req, res) => {
    const token = String(req.query.token || '');
    res.json({
        maoId: estado.maoId,
        fase: estado.fase,
        cartas: estado.jogadores.get(token) || [],
        vagasRestantes: Math.max(0, estado.numeroJogadores - estado.jogadores.size),
    });
});

app.post('/api/pegar-cartas', (req, res) => {
    const token = String((req.body && req.body.token) || '');
    if (!TOKEN_VALIDO.test(token)) return erro(res, 400, 'Identificação do jogador inválida.');

    // Quem já pegou recebe as mesmas cartas de novo (não ganha cartas extras).
    if (estado.jogadores.has(token)) return res.json({ cartas: estado.jogadores.get(token) });

    if (estado.fase !== 'distribuindo') {
        return erro(res, 400, estado.fase === 'aguardando'
            ? 'A rodada ainda não foi liberada.'
            : 'A distribuição das cartas já encerrou.');
    }
    if (estado.jogadores.size >= estado.numeroJogadores) {
        return erro(res, 400, 'Todos os jogadores já pegaram suas cartas.');
    }

    const cartas = estado.baralho.splice(0, 2);
    estado.jogadores.set(token, cartas);
    res.json({ cartas });
});

// Só as cartas comunitárias — nunca as cartas dos jogadores.
app.get('/api/mesa', (req, res) => {
    res.json({ maoId: estado.maoId, fase: estado.fase, mesa: estado.mesa });
});

// ---------------------------------------------------------------------------
// Rotas do gerenciador (exigem o PIN no cabeçalho "x-pin")
// ---------------------------------------------------------------------------

function exigirPin(req, res, next) {
    const enviado = Buffer.from(String(req.get('x-pin') || ''));
    const correto = Buffer.from(PIN);
    if (enviado.length !== correto.length || !crypto.timingSafeEqual(enviado, correto)) {
        return erro(res, 401, 'PIN incorreto.');
    }
    next();
}

const admin = express.Router();
admin.use(exigirPin);

admin.get('/estado', (req, res) => {
    res.json({
        maoId: estado.maoId,
        fase: estado.fase,
        numeroJogadores: estado.numeroJogadores,
        jogadoresComCartas: estado.jogadores.size,
        mesa: estado.mesa,
        // Detalhes para conferência (painel escondido, Alt+Q)
        baralho: estado.baralho.map(nomeDaCarta),
        queimadas: estado.queimadas.map(nomeDaCarta),
        maos: [...estado.jogadores.values()].map(c => c.map(nomeDaCarta).join(' ')),
    });
});

admin.post('/resetar', (req, res) => {
    novaMao();
    res.json({ mensagem: 'Nova mão pronta.' });
});

admin.post('/liberar', (req, res) => {
    const n = parseInt(req.body && req.body.numeroJogadores, 10);
    if (isNaN(n) || n < 1 || n > 10) return erro(res, 400, 'O número de jogadores deve ser entre 1 e 10.');
    if (estado.fase !== 'aguardando') return erro(res, 400, 'A rodada já foi liberada. Resete para começar outra mão.');

    estado.numeroJogadores = n;
    estado.fase = 'distribuindo';
    res.json({ mensagem: `Rodada liberada para ${n} jogador(es).` });
});

admin.post('/bloquear', (req, res) => {
    if (estado.fase !== 'distribuindo') return erro(res, 400, 'A distribuição não está aberta.');
    estado.fase = 'pre-flop';
    res.json({ mensagem: 'Distribuição encerrada.' });
});

// Abre as cartas comunitárias na ordem certa, queimando uma carta antes de cada etapa.
function abrirMesa(faseAtual, proximaFase, quantidade) {
    return (req, res) => {
        const permitidas = Array.isArray(faseAtual) ? faseAtual : [faseAtual];
        if (!permitidas.includes(estado.fase)) {
            return erro(res, 400, `Não é possível abrir o ${proximaFase} agora (fase atual: ${estado.fase}).`);
        }
        if (estado.baralho.length < quantidade + 1) return erro(res, 400, 'Não há cartas suficientes no baralho.');

        estado.queimadas.push(estado.baralho.shift());
        const cartas = estado.baralho.splice(0, quantidade);
        estado.mesa.push(...cartas);
        estado.fase = proximaFase;
        res.json({ cartas });
    };
}

// O flop também encerra a distribuição, caso o gerenciador esqueça de bloquear.
admin.post('/flop', abrirMesa(['distribuindo', 'pre-flop'], 'flop', 3));
admin.post('/turn', abrirMesa('flop', 'turn', 1));
admin.post('/river', abrirMesa('turn', 'river', 1));

app.use('/api/admin', admin);

app.get('/gerenciador', (req, res) => res.sendFile(path.join(__dirname, 'public', 'gerenciador.html')));

app.use((err, req, res, next) => {
    console.error(err.stack);
    erro(res, 500, 'Ocorreu um erro interno no servidor.');
});

// ---------------------------------------------------------------------------
// Início
// ---------------------------------------------------------------------------

function enderecosNaRede() {
    return Object.values(os.networkInterfaces())
        .flat()
        .filter(i => i && i.family === 'IPv4' && !i.internal)
        .map(i => i.address);
}

app.listen(PORT, '0.0.0.0', () => {
    const ips = enderecosNaRede();
    const base = ips.length ? `http://${ips[0]}:${PORT}` : `http://localhost:${PORT}`;
    console.log(`Servidor rodando na porta ${PORT}`);
    console.log(`  Jogadores:   ${base}/jogador.html`);
    console.log(`  Mesa:        ${base}/mesa.html`);
    console.log(`  Gerenciador: ${base}/gerenciador`);
    if (ips.length > 1) console.log(`  (outros IPs desta máquina: ${ips.slice(1).join(', ')})`);
    console.log(`  PIN do gerenciador: ${PIN}`);
});
