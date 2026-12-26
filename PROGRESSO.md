# Progresso: 15 ciclos de crítica e melhoria

Início: 25/12/2026, 13:34 UTC (10:34 em Brasília). Para voltar ao que era: tag `pre-melhorias`.

## Ponto de partida (Joinville real, na JVM do servidor)

- Preparação 6433 ms, salvar 536 ms, carregar 210 ms, arquivo 2,07 MB.
- 10 paradas, 3 carros: 67 a 93 ms. 15 paradas, 4 carros: 870 ms.
- Testes do núcleo todos passando; não havia teste de tela.

## Como verificar

- `./gradlew :nucleo:test :app:testDebugUnitTest`
- Imagens das telas: `./gradlew :app:testDebugUnitTest --tests '*FotosTest' -Pfotos=/pasta [-PcidadePronta=/arquivo.rotas]`
- Medição com cidade real: `./gradlew :nucleo:test --tests '*CidadeRealTest*' -Drotas.cidade=/arquivo.json [-Drotas.saida=/arquivo.rotas]`

## Plano dos ciclos

1 algoritmo exato e nº de carros · 2 aproximação (mais de 15 paradas) · 3 preparar cidade · 4 arquivo da cidade · 5 busca de endereço ·
6 nova parada e lugares salvos · 7 lista de paradas · 8 mapa: desempenho · 9 mapa: legibilidade · 10 modo, carros e lotação · 11 travas ·
12 resultado e copiar endereços · 13 compartilhar · 14 configurações e backup · 15 folha, acessibilidade e telas pequenas

## Ciclos

1. **Algoritmo exato e número de carros.** 15 paradas em 4 carros: 870 → 94 ms (só calcula grupos que cabem num carro e só as divisões que levam à resposta). Bug corrigido: o número automático de carros dividia pessoas por lugares e recusava grupos como 3+3+2 em carros de 4; agora acha o menor número em que o grupo cabe de verdade. Próxima: aproximação.
2. **Aproximação (mais de 15 paradas).** Busca nova, com trocas entre carros cheios (antes só movia uma parada para carro com vaga). Contra o exato, com carros cheios: média de +1,66% → 0,00%, pior caso +8,78% → 0,00%; 40 paradas em 10 carros: 49,9 → 46,4 km. Corrigido: listas possíveis eram recusadas quando os carros enchiam justo. Próxima: preparar cidade.
3. **Preparar cidade.** Bugs corrigidos: Cancelar não parava de verdade (a tela de preparo podia voltar sozinha e a conexão ficava presa); a busca de cidade oferecia estados inteiros e a mesma cidade duas vezes; voltar da confirmação apagava a busca. A tela não apaga durante o preparo, a barra só anda para a frente e diz o passo (1 de 2, 2 de 2). A troca do arquivo ao atualizar ficou protegida de cancelamento no meio. Ligar os 106 mil endereços às ruas ficou mais rápido. Próxima: arquivo da cidade.
4. **Arquivo da cidade.** Joinville: 2,07 → 0,77 MB (formato novo, com coordenadas em decímetros e diferenças). As cidades já preparadas continuam abrindo no formato antigo e passam ao novo quando forem atualizadas. Teste compara os dois formatos e as distâncias. Próxima: busca de endereço.
5. **Busca de endereço.** Rua, número e bairro numa linha só ("blumenau 500 centro"). Acha com erro de digitação ("otto bohem"), número por extenso ou romano (XV = 15 = quinze) e tipo trocado (rua/avenida). Com nomes iguais, vem antes a rua que tem o número e a mais conhecida. Bugs corrigidos: digitar o número junto não achava nada; rua partida em pedaços usava o pedaço sem o número. Próxima: tela de nova parada.
6. **Nova parada e lugares salvos.** Uma parada por endereço sai de uns 7 toques para 4: a busca, os lugares salvos, o mapa e a localização ficam na mesma tela, e o mapa com o pino já tem nome, pessoas e o Adicionar. Lugar salvo entra (e sai) com um toque, vários de uma vez. Bugs corrigidos: salvar o mesmo lugar duas vezes criava repetido; a localização criava uma linha de execução que nunca terminava e dependia só do GPS; girar o celular perdia o que estava sendo adicionado; "Nenhuma rua" piscava antes de a busca terminar. Próxima: lista de paradas.
7. **Lista de paradas.** O botão principal é sempre o próximo passo (escolher a partida, adicionar parada, calcular) e o "+ Parada" fica ao lado do Calcular, sem precisar abrir a lista. Bugs corrigidos: o cálculo novo herdava a lotação e o número de carros do anterior; Desfazer não devolvia essas escolhas e deixava a pessoa na tela de tipo; os botões do mapa e o copiar não tinham nome para leitor de tela. Próxima: desempenho do mapa.
8. **Desempenho do mapa.** As ruas são desenhadas fora da linha principal, num quadro maior que a tela; arrastar e aproximar só move esse quadro. Custo por quadro na linha principal (medido no computador, 1080x2340): cidade inteira 107 → 3 ms; bairro 28 → 4 ms. Arrastar a folha não refaz mais a tela a cada passo. O mapa desliza ao soltar o dedo e aproxima com toque duplo; os nomes das ruas não pulam mais de lugar ao arrastar. Próxima: legibilidade do mapa.
9. **Legibilidade do mapa.** Nomes dos bairros com o mapa afastado, setas do sentido nos trajetos e larguras diferentes onde dois carros passam pela mesma rua. Com a lista vazia, o mapa abre na área urbana, e não no município inteiro. Tocar e segurar no mapa adiciona uma parada ali. Próxima: modo, carros e lotação.
10. **Modo, carros e lotação.** O aviso de que o grupo não cabe nos carros aparece já na lista, com o que fazer, e não só depois de calcular (a regra é conferida contra força bruta em 400 casos). Tocar no resumo "5 paradas · 6 pessoas · 2 carros" leva direto aos carros e lugares. No cálculo novo, o tipo usado por último vem marcado. Próxima: travas.
11. **Travas.** Bugs corrigidos: uma parada travada no carro 3, com 2 carros, aparecia como travada no 2 (agora mostra o número certo e o aviso); a escolha do carro aparecia mesmo com um carro só. Novo: "Soltar as travas" no fim da lista, com Desfazer. Com um carro que não existe mais, continua avisando em vez de aumentar os carros sozinho. Próxima: resultado e copiar.
12. **Resultado e copiar.** Um botão fixo copia sempre o próximo endereço na ordem, carro por carro. Tocar num carro deixa só ele no mapa (e no botão). Bugs corrigidos: no mesmo destino não dava para copiar o destino; se o Android fechasse o app enquanto a pessoa estava no Uber, perdia-se o resultado, a alternativa e o que já tinha sido copiado (agora volta por até 3 horas); a mensagem "copiada" cobria os botões do rodapé; endereço sem nome aparecia cortado. Próxima: compartilhar.
13. **Compartilhar.** O resumo tem o endereço da partida (ou o destino no fim de cada carro) e quantas pessoas vão em cada um; com um carro em destaque, compartilha só ele, para mandar a quem vai nele. Texto conferido por teste. Próxima: configurações e backup.
14. **Configurações e backup.** Bugs corrigidos: importar um backup trocava a lista de paradas sem avisar (agora pergunta: só os lugares ou tudo); um arquivo estragado podia ser importado pela metade (agora é conferido inteiro antes de mudar qualquer coisa). Linha da lotação padrão alinhada. Próxima: telas pequenas, acessibilidade e revisão final.
15. **Telas pequenas, acessibilidade e revisão final.** Num celular pequeno com letra grande, a folha do meio escondia a lista inteira e o mapa do pino ficava com uma faixa: agora a folha se ajusta ao conteúdo e o mapa do pino nunca fica com menos de 40% da altura. Botões de copiar com 48 dp. Testes de tela pequena com letra grande de ponta a ponta.

## Entrega

Versão 0.3.0 (versionCode 4). Medido de novo nas mesmas condições (Joinville, JVM do servidor): preparação 3222 → 2341 ms, arquivo 2,07 → 0,77 MB, carregar 155 → 159 ms, 10 paradas 45 a 111 → 42 a 92 ms. 83 testes passando.

# Rodada de dezembro de 2026 (versão 0.4.0)

Ponto de volta: tag local `antes-rodada-dez-2026` (e566e2d, versão 0.3.0). Open Design 2.2.0, igual ao clone.

## O que foi descoberto antes de programar

- **Google Maps**: o link oficial aceita até 9 paradas no meio no app e só 3 quando abre no navegador do celular, com no máximo 2.048 caracteres. Fonte: https://developers.google.com/maps/documentation/urls/get-started
- **Uber**: a documentação diz "You can provide multiple drop parameters to enable multi-stop" (`pickup` e `drop[0]`, `drop[1]`... em JSON). Não diz quantas paradas aceita e pede um `client_id`, que exige cadastro: o app não manda. Fonte: https://developer.uber.com/docs/riders/ride-requests/tutorials/deep-links/introduction (a página ao vivo respondeu 404 à leitura automática; foi lida a cópia de 23/11/2026 no web.archive.org). Só testando no celular.
- **Servidor principal** (overpass-api.de): aceita até umas 10.000 consultas e 1 GB por dia por pessoa, mas o wiki desaconselha o uso em aplicativos que só consomem os dados. Fontes: https://dev.overpass-api.de/overpass-doc/en/preface/commons.html e https://wiki.openstreetmap.org/wiki/Overpass_API
- **Servidor reserva escolhido**: overpass.private.coffee, mundial, sem limite de consultas, liberado para qualquer projeto. Pede User-Agent com o nome e um contato do projeto, uma consulta por vez e que o app cite a política de privacidade dele. Fonte: https://overpass.private.coffee/ . Descartados: VK Maps (Rússia; sem termos claros), ovp.dresel.systems (servidor particular pequeno) e os que pedem chave.

## Itens

- [x] Núcleo: volta à partida, posição travada (exato e aproximado), avisos de travas incompatíveis, ordem manual, links, leitura da lista colada. Conferido contra força bruta.
- [x] Banco versão 3 (posição travada, grupos), backup versão 2
- [x] Voltar ao ponto de partida (Entrega) nas telas
- [x] Posição travada nas telas
- [x] Ordem manual (arrastar)
- [x] Google Maps e Uber
- [x] Grupos salvos
- [x] Colar lista de endereços
- [x] Preparo em segundo plano e servidor reserva
- [x] Rodadas 1 a 5 (detalhes abaixo)
- [x] Entrega 0.4.0

## Rodadas de autocrítica

### Rodada 1: pedido e regras

Conferido item por item com o pedido. Contas: volta, posições, última parada e destino batem com a força bruta (testes do núcleo); no app, volta, limite de 9 paradas, partes que se emendam e km a mais conferidos por teste de tela. Achado e corrigido:

- Na volta, o endereço da partida só era copiado pelo botão de baixo; a linha da volta ganhou o próprio botão de copiar.
- Na Entrega, a trava de última falava em "o carro que tiver esta parada"; agora diz "A entrega termina nela".
- Se o preparo da primeira cidade começasse sem a tela dele aberta, aparecia a tela de boas-vindas no lugar do andamento.
- Com uma parada só, o grupo "Travas" aparecia vazio no mesmo destino.
- Diferente do pedido: a ordem manual arrasta dentro do mesmo carro. Trocar de carro continua pela trava de carro.

### Rodada 2: erros e dados

Testes novos: girar a tela no meio da lista colada, das partes do Google Maps e do nome do grupo; backup com grupo estragado ou valores fora da faixa; migração das versões 1 e 2 do banco; preparo cancelado, com erro, com dados truncados e interrompido pelo Android; ordem manual gravada estragada; texto enorme colado. Achado e corrigido:

- Celular sem espaço durante o download: o app culpava os servidores e baixava tudo de novo da reserva. Agora fala do espaço livre e para.
- Um texto corrido enorme colado como uma linha só deixava a busca lenta: cada linha é limitada a 300 letras.
- Mapas de um preparo interrompido ficavam ocupando espaço: são apagados ao abrir o app, sem tocar nos que estão em uso.
- O aviso "Grupo salvo", com botão, ficava por cima dos botões do resultado se a pessoa calculasse em seguida: virou um aviso curto, sem botão.

### Rodada 3: uso e aparência

Vistas em imagem as telas novas e as alteradas no tamanho do A24, em 320 x 640 dp com letra 1,3, deitado (780 x 360 dp) e com letra 2,0 (sem celular nem emulador: Robolectric). Os mesmos fluxos são tocados do começo ao fim em cada tamanho. Achado e corrigido:

- Deitado, o botão Colar ficava escondido embaixo do campo: agora vem antes dele.
- Um grupo grande listava todas as paradas e empurrava Usar, Renomear e Apagar para fora: mostra as primeiras e "e mais N".
- A explicação das partes do Google Maps tomava metade da tela pequena: ficou com duas frases.
- "Passo 1 de 2" desalinhado com letra grande.
- O leitor de tela não dizia o efeito de mover uma parada: agora anuncia "Sua ordem" e a diferença em km.
- Fica como está: com letra muito grande, "2ª +300 m" perde o "m" no seletor (componente do Open Design).

### Rodada 4: desempenho

Medido no servidor, com outros programas rodando (serve para comparar, não é o tempo do celular):

- Posições travadas com 40 paradas era o caso mais lento: 2,0 a 2,3 s → 1,0 a 1,2 s, com a mesma distância final (42,7 e 51,9 km). Sem travas de posição: 15 paradas em 43 a 132 ms; 40 paradas em 66 a 654 ms.
- Mover uma parada à mão com 40 paradas na Joinville real: 6 ms na linha principal.
- Arrastar refazia a lista inteira a cada quadro: agora só move as linhas já prontas.
- Com letra grande, a diferença em km ficava espremida ao lado do botão: agora fica em cima dele (visto na rodada 3, corrigido aqui).
- Preparo: a memória é a mesma de antes, e o processador só fica acordado enquanto o preparo dura (limite de 45 minutos). Nada roda com o app parado.
- APK de release: 3.659.843 → uns 3.718.000 bytes (+1,6%).

### Rodada 5: revisão final

- Teste novo de uma pessoa que acabou de instalar: prepara a cidade, escolhe a Entrega e a partida, cola quatro endereços, liga a volta, salva o grupo, calcula e copia tudo até o fim.
- Código sem uso apagado (cinco funções e um ícone de rodadas antigas).
- README, CLAUDE.md, PLANO.md, PENDENCIAS.md, notas da versão e tela Sobre relidos: servidores com os links das políticas, o que sai do celular e quando.
- Sem travessão nos textos; lint sem erros.
- Um teste falhava às vezes ao encerrar (o banco era fechado com uma leitura ainda terminando): corrigido no encerramento dos testes, sem mudança no app.

## Entrega 0.4.0

Versão 0.4.0 (versionCode 5). 162 testes passando e 1 pulado (68 do núcleo, sendo o pulado um que só roda com o arquivo de uma cidade real; 95 do app), lint sem erros, APK de release montado. Falta só o que depende do celular: Google Maps e Uber de verdade, notificação com a tela apagada e o arrastar com o dedo.
