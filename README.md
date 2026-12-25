# Rotas

App Android que diz **em que ordem passar por várias paradas** saindo de um ponto fixo e, quando o grupo não cabe num carro só, **como dividir as paradas entre os carros** para rodar menos.

Caso típico: cinco amigos saem da faculdade de Uber, cada um para sua casa, e precisam de dois carros. O Rotas diz quem vai em cada carro e em que ordem descer. Também serve para entregas simples (um entregador, várias casas).

O app não faz navegação curva a curva, não vê trânsito e não calcula preço de corrida. Ele entrega a ordem e a divisão, e você digita as paradas no Uber (ou em outro app) nessa ordem.

## Recursos

- **Mapa da sua cidade no celular**: baixado uma vez do OpenStreetMap (com Wi-Fi) e depois tudo funciona sem internet. Para cidades grandes, dá para escolher só uma área no mapa.
- **Busca de endereço offline**: rua, número e bairro numa linha só, mesmo com erro de digitação, com o pino ajustável no mapa.
- **Ponto de partida** por lugar salvo, endereço, toque no mapa ou sua localização.
- **Paradas** com nome opcional e quantas pessoas descem em cada uma.
- **Lugares salvos** para o grupo de sempre.
- **Divisão em carros** pela lotação (4 por padrão), com o número de carros calculado e editável, e **modo Entrega** (um carro, sem limite).
- **Resultado exato** até 15 paradas (programação dinâmica), com as **três melhores soluções** para comparar; acima disso, uma boa aproximação, avisada na tela.
- Trajeto de cada carro no mapa, **copiar endereços em ordem** com um botão só, para colar no Uber, e compartilhar o resumo (de todos ou de um carro).
- **Travar uma parada num carro** e recalcular.
- Ruas de mão única respeitadas. Sem volta ao ponto de partida: o objetivo é a menor distância somada de todos os carros.
- Visual do [Open Design](https://github.com/AndrExAgris/OpenDesign), tema escuro com fundo cinza, ardósia ou OLED.
- Sem conta, sem anúncios e sem coleta de dados.

## Como instalar (Obtainium)

1. Instale o [Obtainium](https://github.com/ImranR98/Obtainium) no Android.
2. Toque em **Adicionar app** e cole a URL deste repositório:
   `https://github.com/AndrExAgris/RotasMobile`
3. Instale. O Obtainium avisa quando sair uma versão nova.

Também dá para baixar o APK direto na página de [Releases](https://github.com/AndrExAgris/RotasMobile/releases).

## Quem faz

**André** idealiza e desenha o app, decide o conteúdo, tem as ideias e testa. A programação é feita pelo **Claude Code**.

## Dados do mapa

Os dados de ruas, endereços e bairros vêm do **OpenStreetMap**, © colaboradores do OpenStreetMap, disponíveis sob a [Open Database License (ODbL)](https://www.openstreetmap.org/copyright). O download usa a [Overpass API](https://overpass-api.de/) e a busca de cidades usa o [Nominatim](https://nominatim.openstreetmap.org/).

## Licença

[GPL-3.0](LICENSE).
