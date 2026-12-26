# Rotas

App Android que diz **em que ordem passar por várias paradas** saindo de um ponto fixo e, quando o grupo não cabe num carro só, **como dividir as paradas entre os carros** para rodar menos.

Caso típico: cinco amigos saem da faculdade de Uber, cada um para sua casa, e precisam de dois carros. O Rotas diz quem vai em cada carro e em que ordem descer. Também serve para entregas simples (um entregador, várias casas).

O app não faz navegação curva a curva, não vê trânsito e não calcula preço de corrida. Ele entrega a ordem e a divisão, e você abre a rota no Google Maps ou no Uber, ou copia os endereços nessa ordem.

## Recursos

- **Mapa da sua cidade no celular**: baixado uma vez do OpenStreetMap (com Wi-Fi) e depois tudo funciona sem internet. Para cidades grandes, dá para escolher só uma área no mapa. O preparo continua em segundo plano, com o andamento na notificação, e usa um servidor reserva se o principal estiver fora do ar.
- **Busca de endereço offline**: rua, número e bairro numa linha só, mesmo com erro de digitação, com o pino ajustável no mapa.
- **Ponto de partida** por lugar salvo, endereço, toque no mapa ou sua localização.
- **Paradas** com nome opcional e quantas pessoas descem em cada uma.
- **Colar uma lista de endereços**, um por linha, conferindo e corrigindo o que foi encontrado antes de adicionar.
- **Lugares salvos** e **grupos salvos**: um conjunto de paradas, com nomes e pessoas, para usar de novo.
- **Divisão em carros** pela lotação (4 por padrão), com o número de carros calculado e editável, e **modo Entrega** (um carro, sem limite), com a opção de **voltar ao ponto de partida**, que entra na conta da melhor ordem.
- **Resultado exato** até 15 paradas (programação dinâmica), com as **três melhores soluções** para comparar; acima disso, uma boa aproximação, avisada na tela.
- **Ordem manual**: segure e arraste uma parada no resultado, no mesmo carro ou para outro; o app mostra quantos km aumentam em relação à melhor ordem e tem um botão para voltar a ela.
- **Abrir no Google Maps** com as paradas na ordem, em partes quando passam do limite do Google Maps, e **abrir no Uber** com partida e paradas.
- Trajeto de cada carro no mapa, **copiar endereços em ordem** com um botão só, para colar no Uber, e compartilhar o resumo (de todos ou de um carro).
- **Travas**: num carro, numa posição da ordem ou como última parada, com aviso quando elas se contradizem.
- Ruas de mão única respeitadas. O objetivo é a menor distância somada de todos os carros.
- Visual do [Open Design](https://github.com/AndrExAgris/OpenDesign), tema escuro com fundo cinza, ardósia ou OLED.
- Sem conta, sem anúncios e sem coleta de dados. A internet serve só para buscar a cidade e baixar o mapa; os endereços só saem do app quando você toca em Google Maps, Uber ou compartilhar.

## Como instalar (Obtainium)

1. Instale o [Obtainium](https://github.com/ImranR98/Obtainium) no Android.
2. Toque em **Adicionar app** e cole a URL deste repositório:
   `https://github.com/AndrExAgris/RotasMobile`
3. Instale. O Obtainium avisa quando sair uma versão nova.

Também dá para baixar o APK direto na página de [Releases](https://github.com/AndrExAgris/RotasMobile/releases).

## Quem faz

**André** idealiza e desenha o app, decide o conteúdo, tem as ideias e testa. A programação é feita pelo **Claude Code**.

## Dados do mapa

Os dados de ruas, endereços e bairros vêm do **OpenStreetMap**, © colaboradores do OpenStreetMap, disponíveis sob a [Open Database License (ODbL)](https://www.openstreetmap.org/copyright). O download usa a [Overpass API](https://overpass-api.de/), com o servidor da [Private.coffee](https://overpass.private.coffee/) como reserva, e a busca de cidades usa o [Nominatim](https://nominatim.openstreetmap.org/).

## Licença

[GPL-3.0](LICENSE).
