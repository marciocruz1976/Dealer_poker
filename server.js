const express = require('express');
const cors = require('cors');
const fs = require('fs');
const path = require('path');

const app = express();
const PORT = 3000;

app.use(cors());

let Jogadoresliberados = false;

// Middleware para servir os arquivos estáticos na pasta "public"
app.use(express.static(path.join(__dirname, 'public')));

// Rota para servir o arquivo mesa.html
app.get('/mesa.html', (req, res) => {
    res.sendFile(path.join(__dirname, 'public', 'mesa.html'));
});

let baralho = [];
let cartasdosjogadores = [];

// Inicializa o array mesa com 5 cartas "verso.png"
//let mesa = Array(5).fill('verso.png');
let mesa = [];
let rodadaLiberada = false;
let numeroDeJogadores = 0;

// Rota para alterar o número de jogadores
app.put('/alterar-numero-jogadores/:numero', (req, res) => {
    const novoNumero = parseInt(req.params.numero);

    if (isNaN(novoNumero) || novoNumero < 0 || novoNumero > 10) {
        res.status(400).send('O número de jogadores deve ser um valor entre 0 e 10.');
        return;
    }

    numeroDeJogadores = novoNumero;
    res.send(`O número de jogadores foi alterado para ${numeroDeJogadores}.`);
});


// Função para ler as cartas do diretório e preencher o baralho
function carregarBaralho() {
    const cartasDir = path.join(__dirname, 'public', 'cartas');

    fs.readdir(cartasDir, (err, files) => {
        if (err) {
            console.error('Erro ao ler diretório de cartas:', err);
            return;
        }

        baralho = files.filter(file => file.endsWith('.png'));
    });
}

// Embaralha o array de cartas (baralho) usando Array.sort() com a função de comparação aleatória
function embaralharCartas(array) {
    return array.sort(() => Math.random() - 0.5);
}

// Carregar baralho ao iniciar o servidor e embaralhar as cartas
carregarBaralho();
embaralharCartas(baralho);

// Rota para alterar o status da rodada
app.put('/liberar-rodada', (req, res) => {
    rodadaLiberada = !rodadaLiberada;
    if (rodadaLiberada) {
        Jogadoresliberados = true;
    }
    res.send(`A rodada foi ${rodadaLiberada ? 'liberada' : 'bloqueada'}.`);
});


// Rota para visualizar o baralho
app.get('/ver-baralho', (req, res) => {
    res.json(baralho);
});


let contadorRequisicao = 0;

// Rota para pegar 2 cartas do baralho
app.get('/pegar-duas-cartas', (req, res) => {
    if (!rodadaLiberada) {
        res.status(400).send('A rodada não está liberada.');
        return;
    }

    if (!Jogadoresliberados) {
        res.status(400).send('A distribuição da cartas já encerrou.');
        return;
    }


    if (contadorRequisicao >= numeroDeJogadores) {
        res.status(400).send('Limite de requisições atingido.');
        return;
    }

    if (baralho.length < 2) {
        res.status(400).send('Não há cartas suficientes no baralho');
        return;
    }

    embaralharCartas(baralho);
    const cartas = baralho.splice(0, 2);
    cartasdosjogadores.push(...cartas);
    
    contadorRequisicao++;

    res.json(cartas);
});



// Rota para pegar 3 cartas do baralho
app.get('/pegar-tres-cartas', (req, res) => {
    if (!rodadaLiberada) {
        res.status(400).send('A rodada não está liberada.');
        return;
    }

    if (baralho.length < 3) {
        res.status(400).send('Não há cartas suficientes no baralho');
        return;
    }

    bloqueiajogadores = true;
    embaralharCartas(baralho);
    const cartas = baralho.splice(0, 3);
    cartasdosjogadores.push(...cartas);
    mesa.push(...cartas); // Adiciona as cartas à mesa 

    res.json(cartas);
 
});


// Rota para pegar 1 carta do baralho
app.get('/pegar-uma-carta', (req, res) => {
    if (!rodadaLiberada) {
        res.status(400).send('A rodada não está liberada.');
        return;
    }

    if (baralho.length < 1) {
        res.status(400).send('Não há cartas suficientes no baralho');
        return;
    }

    embaralharCartas(baralho);
    const carta = baralho.shift();
    cartasdosjogadores.push(carta);
    mesa.push(carta); // Adiciona as cartas à mesa 

    res.json([carta]);

});

// Rota para obter as cartas dos jogadores
app.get('/cartas-dos-jogadores', (req, res) => {
    res.json(cartasdosjogadores);
});

app.post('/bloquear-jogadores', (req, res) => {
    Jogadoresliberados = false;
    res.status(200).send('Jogadores bloqueados com sucesso.');
});


// Rota para mostrar as cartas na mesa
app.get('/mostrar-mesa', (req, res) => {
    res.json(mesa);
});

// Rota para restaurar as configurações originais
app.post('/restaurar-configuracoes', (req, res) => {
    // Limpar baralho
    baralho = [];
    carregarBaralho();
    embaralharCartas(baralho);

    // Limpar outras variáveis ​​e estados conforme necessário
    mesa = [];
    rodadaLiberada = false;
    numeroDeJogadores = 0;
    cartasdosjogadores = [];
    contadorRequisicao = 0;

    res.send('As configurações originais foram restauradas.');
});

// Middleware para servir o gerenciador
app.get('/gerenciador', (req, res) => {
    res.sendFile(path.join(__dirname, 'public', 'gerenciador.html'));
});

// Middleware para manipulação de erros
app.use((err, req, res, next) => {
  console.error(err.stack);
  res.status(500).send('Ocorreu um erro interno no servidor.');
});


// Inicia o servidor para ouvir conexões em todas as interfaces de rede
app.listen(PORT, '0.0.0.0', () => {
    console.log(`Servidor rodando na porta ${PORT}`);
});
