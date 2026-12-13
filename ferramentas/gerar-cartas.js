// Gera o baralho em SVG (vetorial: fica nítido em qualquer tamanho de tela).
// Uso: npm run cartas   (grava em public/cartas/ e public/verso.svg)

const fs = require('fs');
const path = require('path');

const PASTA = path.join(__dirname, '..', 'public', 'cartas');
const W = 250;
const H = 350;

const VERMELHO = '#C8102E';
const PRETO = '#1B1B1B';

const NAIPES = [
    { nome: 'espadas', cor: PRETO },
    { nome: 'copas', cor: VERMELHO },
    { nome: 'ouros', cor: VERMELHO },
    { nome: 'paus', cor: PRETO },
];
const VALORES = ['A', '2', '3', '4', '5', '6', '7', '8', '9', '10', 'J', 'Q', 'K'];

// Desenho de cada naipe numa caixa de 100x100 (centro em 50,50)
const FORMA_NAIPE = {
    copas: `<path d="M50,92 C22,68 4,50 4,30 C4,15 16,5 30,5 C40,5 47,11 50,21 C53,11 60,5 70,5 C84,5 96,15 96,30 C96,50 78,68 50,92 Z"/>`,
    ouros: `<path d="M50,2 Q66,28 90,50 Q66,72 50,98 Q34,72 10,50 Q34,28 50,2 Z"/>`,
    espadas: `<path d="M50,4 C78,30 96,46 96,62 C96,76 85,85 72,85 C63,85 56,81 52.5,74 C53.5,84 57,91 65,97 L35,97 C43,91 46.5,84 47.5,74 C44,81 37,85 28,85 C15,85 4,76 4,62 C4,46 22,30 50,4 Z"/>`,
    paus: `<circle cx="50" cy="27" r="21"/><circle cx="26" cy="58" r="21"/><circle cx="74" cy="58" r="21"/>` +
        `<path d="M38,38 L62,38 L68,60 L32,60 Z"/>` +
        `<path d="M47.5,58 C47,77 43,89 35,97 L65,97 C57,89 53,77 52.5,58 Z"/>`,
};

// Desenha um naipe com centro em (x,y) e tamanho t; invertido = de cabeça para baixo
function naipe(nomeNaipe, x, y, t, invertido = false) {
    const escala = t / 100;
    const giro = invertido ? ' rotate(180 50 50)' : '';
    return `<g transform="translate(${(x - t / 2).toFixed(2)} ${(y - t / 2).toFixed(2)}) scale(${escala.toFixed(4)})${giro}">${FORMA_NAIPE[nomeNaipe]}</g>`;
}

// Índice do canto (valor + naipe), bem grande para ler de longe
function indice(valor, nomeNaipe) {
    const dez = valor === '10';
    const texto = `<text x="30" y="60" text-anchor="middle" font-family="Arial, Helvetica, Roboto, sans-serif" font-weight="bold" ` +
        `font-size="${dez ? 44 : 52}"${dez ? ' letter-spacing="-2"' : ''}>${valor}</text>`;
    const simbolo = naipe(nomeNaipe, 30, 86, 32);
    return `<g>${texto}${simbolo}</g>` +
        `<g transform="rotate(180 ${W / 2} ${H / 2})">${texto}${simbolo}</g>`;
}

// Posições clássicas dos naipes nas cartas numeradas
const X_ESQ = 86, X_CEN = W / 2, X_DIR = W - 86;
const Y_TOPO = 78, Y_BASE = H - 78;
const passo = (Y_BASE - Y_TOPO) / 3;
const LINHAS4 = [Y_TOPO, Y_TOPO + passo, Y_TOPO + 2 * passo, Y_BASE];
const Y_MEIO = H / 2;

const POSICOES = {
    2: [[X_CEN, Y_TOPO], [X_CEN, Y_BASE]],
    3: [[X_CEN, Y_TOPO], [X_CEN, Y_MEIO], [X_CEN, Y_BASE]],
    4: [[X_ESQ, Y_TOPO], [X_DIR, Y_TOPO], [X_ESQ, Y_BASE], [X_DIR, Y_BASE]],
    5: [[X_ESQ, Y_TOPO], [X_DIR, Y_TOPO], [X_CEN, Y_MEIO], [X_ESQ, Y_BASE], [X_DIR, Y_BASE]],
    6: [[X_ESQ, Y_TOPO], [X_DIR, Y_TOPO], [X_ESQ, Y_MEIO], [X_DIR, Y_MEIO], [X_ESQ, Y_BASE], [X_DIR, Y_BASE]],
    7: [[X_ESQ, Y_TOPO], [X_DIR, Y_TOPO], [X_CEN, (Y_TOPO + Y_MEIO) / 2], [X_ESQ, Y_MEIO], [X_DIR, Y_MEIO], [X_ESQ, Y_BASE], [X_DIR, Y_BASE]],
    8: [[X_ESQ, Y_TOPO], [X_DIR, Y_TOPO], [X_CEN, (Y_TOPO + Y_MEIO) / 2], [X_ESQ, Y_MEIO], [X_DIR, Y_MEIO],
        [X_CEN, (Y_MEIO + Y_BASE) / 2], [X_ESQ, Y_BASE], [X_DIR, Y_BASE]],
    9: [...LINHAS4.flatMap(y => [[X_ESQ, y], [X_DIR, y]]), [X_CEN, Y_MEIO]],
    10: [...LINHAS4.flatMap(y => [[X_ESQ, y], [X_DIR, y]]),
        [X_CEN, (LINHAS4[0] + LINHAS4[1]) / 2], [X_CEN, (LINHAS4[2] + LINHAS4[3]) / 2]],
};

// Ornamentos próprios das figuras (desenho original e simples)
const ORNAMENTO = {
    K: `<path d="M-38,22 L-42,-18 L-20,2 L0,-28 L20,2 L42,-18 L38,22 Z"/><rect x="-40" y="26" width="80" height="10" rx="3"/>` +
        `<circle cx="-42" cy="-22" r="6"/><circle cx="0" cy="-33" r="7"/><circle cx="42" cy="-22" r="6"/>`,
    Q: `<path d="M-36,22 L-36,-6 L-18,8 L0,-14 L18,8 L36,-6 L36,22 Z"/><rect x="-38" y="26" width="76" height="9" rx="3"/>` +
        `<circle cx="-36" cy="-12" r="6"/><circle cx="-18" cy="2" r="5"/><circle cx="0" cy="-20" r="7"/><circle cx="18" cy="2" r="5"/><circle cx="36" cy="-12" r="6"/>`,
    J: `<path d="M-34,24 C-34,-4 -14,-20 0,-20 C14,-20 34,-4 34,24 Z"/><rect x="-38" y="26" width="76" height="9" rx="3"/>` +
        `<path d="M10,-18 C24,-40 44,-40 50,-30 C38,-30 26,-24 18,-12 Z"/>`,
};

function centro(valor, nomeNaipe, cor) {
    if (valor === 'A') return naipe(nomeNaipe, W / 2, H / 2, 132);

    if (['J', 'Q', 'K'].includes(valor)) {
        // Moldura com fundo suave, ornamento, letra grande e naipe
        const fundo = cor === VERMELHO ? '#FCE8EB' : '#ECEFF3';
        return `<rect x="62" y="58" width="${W - 124}" height="${H - 116}" rx="12" fill="${fundo}" stroke="${cor}" stroke-width="3"/>` +
            `<g transform="translate(${W / 2} 112)">${ORNAMENTO[valor]}</g>` +
            `<text x="${W / 2}" y="222" text-anchor="middle" font-family="Georgia, 'Times New Roman', serif" font-weight="bold" font-size="92">${valor}</text>` +
            naipe(nomeNaipe, W / 2, 258, 38);
    }

    const t = valor === '10' || valor === '9' ? 40 : 48;
    return POSICOES[valor].map(([x, y]) => naipe(nomeNaipe, x, y, t, y > H / 2 + 1)).join('');
}

function carta(valor, { nome, cor }) {
    return `<svg xmlns="http://www.w3.org/2000/svg" width="${W}" height="${H}" viewBox="0 0 ${W} ${H}">` +
        `<rect x="1.5" y="1.5" width="${W - 3}" height="${H - 3}" rx="16" fill="#FFFFFF" stroke="#C9CDD2" stroke-width="3"/>` +
        `<g fill="${cor}">${indice(valor, nome)}${centro(valor, nome, cor)}</g>` +
        `</svg>\n`;
}

function verso() {
    return `<svg xmlns="http://www.w3.org/2000/svg" width="${W}" height="${H}" viewBox="0 0 ${W} ${H}">` +
        `<defs><pattern id="trama" width="16" height="16" patternUnits="userSpaceOnUse" patternTransform="rotate(45)">` +
        `<rect width="16" height="16" fill="#7A1426"/><path d="M0,8 H16 M8,0 V16" stroke="#A3233A" stroke-width="3"/></pattern></defs>` +
        `<rect x="1.5" y="1.5" width="${W - 3}" height="${H - 3}" rx="16" fill="#FFFFFF" stroke="#C9CDD2" stroke-width="3"/>` +
        `<rect x="14" y="14" width="${W - 28}" height="${H - 28}" rx="10" fill="url(#trama)"/>` +
        `<rect x="22" y="22" width="${W - 44}" height="${H - 44}" rx="7" fill="none" stroke="#FFFFFF" stroke-width="2.5" opacity="0.85"/>` +
        `<circle cx="${W / 2}" cy="${H / 2}" r="38" fill="#7A1426" stroke="#FFFFFF" stroke-width="3"/>` +
        `<g fill="#FFFFFF">${naipe('espadas', W / 2, H / 2, 44)}</g>` +
        `</svg>\n`;
}

// Nome dos arquivos: "A-espadas.svg", "10-copas.svg"...
function nomeArquivo(valor, nomeNaipe) {
    return `${valor}-${nomeNaipe}.svg`;
}

module.exports = { VALORES, NAIPES, nomeArquivo };

if (require.main === module) {
    fs.mkdirSync(PASTA, { recursive: true });
    let total = 0;
    for (const n of NAIPES) {
        for (const v of VALORES) {
            fs.writeFileSync(path.join(PASTA, nomeArquivo(v, n.nome)), carta(v, n));
            total++;
        }
    }
    fs.writeFileSync(path.join(PASTA, '..', 'verso.svg'), verso());
    console.log(`${total} cartas + verso gerados em public/`);
}
