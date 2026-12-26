# Plano: Rotas (RotasMobile)

Este plano manda o Claude Code criar o app Android Rotas do zero até uma release instalável pelo Obtainium. André idealiza, desenha, decide o conteúdo e testa; o Claude Code programa.

O plano tem três partes: as **Instruções gerais**, a seção específica do app (**Rotas**) e o **Roteiro de execução** no final.

---

## Instruções gerais

### Nomes

Os três apps da mesma leva:

- **Rotas**: pasta e repositório RotasMobile, nome exibido "Rotas"
- **Racha Conta**: pasta e repositório RachaConta, nome exibido "Racha Conta"
- **Assistente de Trabalho**: pasta e repositório AssistenteTrabalho, nome exibido "Assistente de Trabalho"

Para trocar um nome, basta mudar esta lista antes de começar.

### Pasta de trabalho

- O app fica nesta pasta (`RotasMobile`), dentro de Code, ao lado de OpenDesign, KitFerramentasMobile, JogosMobile e AssistenteTabuleiro.
- Antes de começar, ler o KitFerramentasMobile e o OpenDesign e seguir os mesmos padrões de projeto, estrutura, tema, assinatura e release.

### Tecnologia

- Kotlin com Jetpack Compose e Room para os dados salvos. Mesmas versões de JDK, Gradle, Android SDK e minSdk do KitFerramentasMobile.
- Precisa rodar no Galaxy S20 FE e no Galaxy A24.
- Tudo em português do Brasil, valores no formato R$ 1.234,56 e datas em dd/mm/aaaa.
- Sem conta, sem anúncios e sem coleta de dados. Dos três apps, só o Rotas tem permissão de internet, usada apenas para baixar o mapa da cidade. Desde a 0.4.0, a rota também abre no Google Maps e no Uber, quando a pessoa toca no botão.
- Toda lógica de cálculo tem testes unitários.

### Open Design

- O Open Design 2.0 em `../OpenDesign` é a fonte única do visual. Nada de Brasa.
- No início de cada tarefa, comparar o arquivo de versão do OpenDesign com a versão registrada no app e aplicar o changelog se houver atualização.
- Tema escuro, com as opções de fundo cinza neutro, cinza azulado e OLED.
- Se o app precisar de um componente que o Open Design ainda não tem (por exemplo, o mapa do Rotas), criar no próprio app seguindo as regras do Open Design e anotar em `PENDENCIAS.md` como candidato a entrar no design system.

### Repositório, README e créditos

- Rodar `gh auth status`. Se não estiver logado, pedir que André rode `gh auth login`.
- Criar o repositório público `AndrExAgris/RotasMobile` com `gh repo create`, licença GPL-3.0 e `.gitignore` de Android.
- README em português: o que o app faz, lista de recursos, como instalar pelo Obtainium (URL do repositório) e licença. O README diz claramente que André idealiza e desenha o app, decide o conteúdo, tem as ideias e testa, e que a programação é feita pelo Claude Code.
- Tela Sobre com "Idealização e design: André", versão e licença.

### Chaves de assinatura (fase de testes)

- As chaves são temporárias, só para a fase antes da Play Store, e vão ser trocadas na publicação. Elas só precisam não se perder durante os testes, porque o Obtainium só atualiza um app assinado sempre com a mesma chave.
- Gerar um keystore para o app, com senha aleatória, sem perguntar nada ao André.
- Guardar em `Documentos/Backup/ChavesApps/RotasMobile/`, dentro da pasta Documentos real do usuário (criar as pastas se não existirem): o arquivo do keystore e um `senhas.txt` com alias e senhas. Nunca dentro do repositório.
- Enviar o keystore em base64, as senhas e o alias como secrets do repositório com `gh secret set`.

### Release

- Copiar o fluxo de release do KitFerramentasMobile. Se ele não tiver um, criar: ao enviar uma tag `v*`, o GitHub Actions compila o APK de release assinado e publica um GitHub Release com o APK anexado.
- A primeira release é v0.1.0, e o versionCode sobe a cada release.

### Como trabalhar

- Um commit por etapa.
- O Claude Code pode perguntar ao André qualquer coisa que dependa dele (gosto, conteúdo, uma decisão que mude o app), de preferência juntando tudo numa mensagem só antes de começar. No resto, decide pelo caminho mais simples e coerente com este plano.
- Itens adiados ou ideias para depois vão para `PENDENCIAS.md` na raiz do repositório.

---

## Rotas

O Rotas diz em que ordem passar por várias paradas saindo de um ponto fixo e, quando o grupo não cabe num carro só, como dividir as paradas entre os carros para gastar menos. Caso típico: cinco amigos saem da UDESC de Uber, cada um para sua casa, e precisam de dois carros. Também serve para entregas simples (um entregador, várias casas).

**O que o app não faz:** navegação curva a curva, trânsito em tempo real e preço da corrida. Ele entrega a ordem e a divisão, e a pessoa digita as paradas no Uber (ou em outro app) nessa ordem.

### Preparar cidade (uma vez, com internet)

1. Na primeira abertura, o app pede uma cidade. A pessoa busca pelo nome (ex.: Joinville) e confirma o município.
2. Botão **Preparar cidade**, com aviso de usar Wi-Fi. O app baixa da Overpass API, numa consulta só, pelo limite oficial do município: as vias por onde carro passa (com nome, mão única e tipo de via), os endereços com número (`addr:housenumber` e `addr:street`) e os bairros.
3. Para metrópoles, há a opção **Escolher área no mapa**: a pessoa desenha um retângulo e só aquela região é baixada.
4. Mandar um User-Agent que identifique o app e respeitar a política de uso da Overpass (um download por cidade, com nova tentativa só depois de espera em caso de erro 429).
5. Processar no próprio celular, em segundo plano, com barra de progresso:
   - montar o grafo dirigido, com um nó por cruzamento, o comprimento de cada trecho em metros e a mão única respeitada;
   - manter só a maior parte fortemente conectada do grafo, para nenhum ponto cair numa rua isolada;
   - criar um índice em grade para achar rápido o trecho de rua mais próximo de um ponto;
   - criar o índice de ruas por nome normalizado (sem acento, minúsculo) e por bairro, com os números de casa conhecidos de cada rua;
   - guardar a geometria das ruas para desenhar o mapa.
6. Salvar tudo num arquivo binário compacto por cidade e apagar o download bruto. Meta: Joinville preparada em até uns 2 minutos e ocupando poucos MB.
7. Nas Configurações: lista de cidades preparadas, com tamanho, data, Atualizar e Apagar. Mais de uma cidade pode ficar salva.

Depois de preparada a cidade, tudo funciona offline.

### Mapa

- Desenhado pelo próprio app, a partir das ruas da cidade preparada (sem servidor de mapas e sem biblioteca de mapas pesada), com as cores do Open Design: vias principais mais destacadas, arrastar e dar zoom com os dedos, nomes das ruas principais quando houver zoom suficiente.
- Marcadores numerados para as paradas e uma cor por carro no resultado.
- Crédito fixo no canto: "© colaboradores do OpenStreetMap", exigido pela licença ODbL dos dados. A tela Sobre repete o crédito com o link da licença.

### Paradas

- **Ponto de partida:** um lugar salvo, um endereço, um toque no mapa ou "Minha localização" (pede permissão de localização só quando a pessoa toca nessa opção).
- **Paradas:** cada uma com nome opcional ("Casa do João") e quantas pessoas descem ali (padrão 1).
- **Lugares salvos:** qualquer parada pode ser salva com nome e reaparece como atalho. É o que resolve o grupo de amigos de sempre.
- **Busca de endereço offline:** a pessoa digita rua e número e pode escolher o bairro para desempatar ruas com o mesmo nome. Para achar o ponto do número:
  1. se a rua tiver números conhecidos no OpenStreetMap, interpolar entre eles;
  2. se não tiver, usar a regra métrica comum no Brasil (o número é a distância em metros desde o início da rua) como palpite, orientando a rua pelos números conhecidos quando houver;
  3. sem nenhuma pista, colocar o pino no meio da rua.
- Toda parada pode ter o pino arrastado para o lugar certo. O app não precisa ser exato, porque o Uber corrige o endereço depois.

### Carros e objetivo

- Lotação padrão de 4 passageiros por carro, editável.
- Número de carros calculado pelo total de pessoas dividido pela lotação (arredondado para cima), editável.
- **Modo Entrega:** um carro só, sem limite de lotação.
- No modo Entrega, a volta ao ponto de partida é opcional (desde a 0.4.0) e entra na conta; nos outros modos não há volta. O objetivo é a menor distância total somada de todos os carros, que é o que mais pesa no preço. Trânsito e tempo não entram.

### Algoritmo

1. Encaixar cada parada no trecho de rua mais próximo.
2. Rodar um Dijkstra a partir de cada ponto (partida e paradas), parando quando todos os outros pontos tiverem sido alcançados, e montar a matriz de distâncias em metros. A matriz é assimétrica por causa das ruas de mão única, e isso é o esperado. Guardar os predecessores para reconstruir os caminhos.
3. Rodar Held-Karp (programação dinâmica sobre subconjuntos) a partir da partida, com caminho aberto, guardando o custo do melhor caminho para cada subconjunto de paradas.
4. Dividir entre os carros com uma segunda programação dinâmica sobre subconjuntos: para cada forma de separar as paradas em grupos que respeitem a lotação (contando as pessoas de cada parada), somar os custos do passo 3 e ficar com a menor soma. Os carros são iguais, então evitar contar a mesma divisão duas vezes.
5. Guardar as 3 melhores soluções diferentes, para mostrar alternativas.
6. Até 15 paradas, o resultado é exato. Acima disso, usar vizinho mais próximo seguido de 2-opt e Or-opt, e avisar na tela que o resultado é uma aproximação.
7. Testes: grafos pequenos montados à mão com resposta conhecida, e comparação com força bruta (todas as ordens e todas as divisões) em casos de até 8 paradas.

**Meta de desempenho:** com 10 paradas numa cidade como Joinville, o resultado sai em menos de 1 segundo.

### Resultado

- Um cartão por carro: ordem das paradas, quem desce em cada uma e distância do carro. No topo, a distância total.
- O trajeto de cada carro desenhado no mapa, na cor do carro.
- Abas ou setas para ver as alternativas 2 e 3, com a diferença de distância em relação à melhor.
- Botão **Copiar endereços em ordem** em cada carro, para colar no Uber, e botão de compartilhar o resumo em texto.
- Possibilidade de travar uma parada num carro específico e recalcular.

### Telas

- **Início:** mapa da cidade preparada, lista de paradas embaixo (com partida no topo), botão Adicionar parada, controles de carros e lotação, botão Calcular.
- **Lugares salvos:** lista com editar, renomear e apagar.
- **Configurações:** cidades preparadas, aparência (fundos do Open Design), lotação padrão.
- **Sobre:** créditos do André e do OpenStreetMap.
- A última lista de paradas fica salva até ser limpa.

**Lógica com testes deste app (etapa 4 do roteiro):** preparação da cidade, Dijkstra, Held-Karp e divisão em carros.

---

## Roteiro de execução

### Etapas

O app só termina com a v0.1.0 publicada.

1. **Perguntas**: ler este plano e juntar numa mensagem só o que precisar do André. Se não houver nada, seguir direto.
2. **Base**: repositório, projeto Android, Open Design aplicado, navegação principal, Configurações, Sobre, README e licença. Pronto quando o app abre no tema certo e o primeiro push está no GitHub.
3. **Release**: workflow, keystore na pasta de backup e secrets. Pronto quando uma tag de teste gera um Release com APK assinado (a tag de teste pode ser apagada depois).
4. **Lógica com testes**: preparação da cidade, Dijkstra, Held-Karp e divisão em carros (item indicado no fim da seção do app). Pronto quando todos os testes passam.
5. **Telas completas**: tudo o que a seção do app descreve.
6. **Acabamento**: backup de dados, ícone do app, estados vazios, mensagens de erro e revisão dos textos em português.
7. **Publicação**: subir o versionCode, criar a tag v0.1.0 e conferir que o Release saiu com o APK.

### Mensagem final para o André

Só depois da v0.1.0 publicada, uma única mensagem neste formato:

```
O Rotas está pronto. Pode colar o link no Obtainium e baixar para testar:
https://github.com/AndrExAgris/RotasMobile

Chave salva em: <caminho da pasta ChavesApps/RotasMobile>
O que testar primeiro: <um ou dois pontos>
Pendências: <o que ficou no PENDENCIAS.md, se houver>
```

### Prompt de início

Para começar este app, abrir esta pasta no VS Code e colar no Claude Code:

```
Leia o PLANO.md desta pasta e execute o plano inteiro: crie o app Rotas do zero até a release v0.1.0, pronta para o Obtainium.
- Antes de começar, leia o KitFerramentasMobile e o OpenDesign em ../ e siga os mesmos padrões de projeto, tema, assinatura e release.
- Faça toda a configuração sozinho: repositório no GitHub, workflow, keystore (guardado em Documentos/Backup/ChavesApps/RotasMobile) e secrets. Só me chame se o gh pedir login.
- Pode me perguntar o que depender de mim, juntando as perguntas numa mensagem só antes de começar. Fora isso, não pare para pedir confirmação entre etapas.
- Um commit por etapa. Itens adiados vão para o PENDENCIAS.md.
- No fim, me mande só a mensagem descrita em "Mensagem final para o André".
```
