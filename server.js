const express = require('express');
const crypto = require('crypto');
const os = require('os');
const path = require('path');
const QRCode = require('qrcode');

const app = express();
const PORT = process.env.PORT || 3000;

// Em hospedagens na nuvem (Render etc.) o servidor fica atrás de um proxy HTTPS;
// isso faz o link de convite sair com https:// nesses casos.
app.set('trust proxy', true);

// PIN do gerenciador: defina DEALER_PIN para escolher um fixo.
// Se não definir, um PIN aleatório de 4 dígitos é gerado a cada início do servidor.
const PIN = process.env.DEALER_PIN || String(crypto.randomInt(0, 10000)).padStart(4, '0');

app.use(express.json());
app.use(express.static(path.join(__dirname, 'public')));

// ---------------------------------------------------------------------------
// Baralho
// ---------------------------------------------------------------------------

// Imagens em public/cartas/ ("A-espadas.svg", "10-copas.svg"...), geradas por
// ferramentas/gerar-cartas.js (npm run cartas)
const { VALORES, NAIPES, nomeArquivo } = require('./ferramentas/gerar-cartas');
const BARALHO_COMPLETO = NAIPES.flatMap(n => VALORES.map(v => nomeArquivo(v, n.nome)));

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
// Convite: link e QR Code para os jogadores entrarem
// ---------------------------------------------------------------------------

// Monta o endereço do jogador a partir de como esta página foi aberta.
// Se foi pelo "localhost" (no próprio PC), troca pelo IP da rede, que é o
// que os celulares conseguem acessar.
function linkJogador(req) {
    const local = ['localhost', '127.0.0.1', '::1', '[::1]'].includes(req.hostname);
    if (local) {
        const ip = enderecosNaRede()[0];
        if (ip) return `http://${ip}:${PORT}/jogador.html`;
    }
    return `${req.protocol}://${req.get('host')}/jogador.html`;
}

app.get('/api/convite', (req, res) => {
    res.json({ url: linkJogador(req) });
});

app.get('/api/convite-qrcode.svg', (req, res, next) => {
    QRCode.toString(linkJogador(req), { type: 'svg', margin: 1, errorCorrectionLevel: 'M' })
        .then(svg => {
            res.type('image/svg+xml').set('Cache-Control', 'no-store').send(svg);
        })
        .catch(next);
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
        // Só a quantidade: nem o gerenciador vê a ordem do baralho ou as mãos,
        // porque o dealer também joga.
        cartasNoBaralho: estado.baralho.length,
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

// Placas de rede virtuais (VirtualBox, VMware, WSL, Docker, VPN...) têm IPs
// que os celulares não alcançam, então ficam por último.
const REDE_VIRTUAL = /virtual|vmware|vbox|vethernet|wsl|hyper-v|docker|br-|veth|tun|tap|utun|zerotier|tailscale|hamachi|loopback/i;

function enderecosNaRede() {
    let interfaces;
    try {
        interfaces = os.networkInterfaces();
    } catch (e) {
        // Em alguns Android (Termux) o sistema não deixa ler as placas de rede
        return [];
    }
    const lista = [];
    for (const [nome, enderecos] of Object.entries(interfaces)) {
        for (const i of enderecos || []) {
            if (i.family !== 'IPv4' && i.family !== 4) continue;
            if (i.internal) continue;
            const virtual = REDE_VIRTUAL.test(nome);
            const residencial = /^(192\.168\.|10\.|172\.(1[6-9]|2\d|3[01])\.)/.test(i.address);
            // Prioridade: placa real com IP de rede doméstica > placa real > virtual
            const peso = (virtual ? 2 : 0) + (residencial ? 0 : 1);
            lista.push({ endereco: i.address, peso });
        }
    }
    return lista.sort((a, b) => a.peso - b.peso).map(i => i.endereco);
}

app.listen(PORT, '0.0.0.0', () => {
    const ips = enderecosNaRede();
    const base = ips.length ? `http://${ips[0]}:${PORT}` : `http://localhost:${PORT}`;
    console.log(`Servidor rodando na porta ${PORT}`);
    console.log(`  Jogadores:   ${base}/jogador.html`);
    console.log(`  Mesa:        ${base}/mesa.html`);
    console.log(`  Gerenciador: ${base}/gerenciador`);
    if (ips.length) {
        console.log(`  Na TV: abra marciocruz1976.github.io/Dealer_poker e digite ${ips[0].split('.').pop()}`);
    }
    if (ips.length > 1) console.log(`  (outros IPs desta máquina: ${ips.slice(1).join(', ')})`);
    console.log(`  PIN do gerenciador: ${PIN}`);
});
