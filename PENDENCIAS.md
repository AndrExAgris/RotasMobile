# Pendências do Rotas

Itens adiados e ideias para depois.

## Candidatos ao Open Design

- **Mapa vetorial** (`app/.../mapa/`): mapa desenhado no Canvas a partir das ruas, com arrastar, zoom com os dedos, nomes das ruas, marcadores numerados e trajetos coloridos. Feito no app seguindo as cores e medidas do Open Design.
- **Campo de texto**: o Open Design 2.2.0 não tem campo de texto. O app usa o `OutlinedTextField` do Material 3 com as cores do Open Design (`CampoTexto`, em `ui/Comum.kt`).
- **Ícones**: os ícones de rua/mapa (pino, busca, localização, carro, rota, bandeira, cadeado aberto, mão, retângulo etc.) foram desenhados no app (`ui/Icones.kt`), no mesmo traço Tabler, porque a função de ícones do Open Design é privada.
- **Folha arrastável** (`ui/Folha.kt`, `TelaMapaFolha`): mapa em tela cheia com uma folha embaixo que se arrasta entre três alturas, cabeçalho e rodapé fixos (o botão principal sempre visível), rolagem encadeada com o arrastar.
- **Marcador numerado** (`NumeroParada` em `ui/Folha.kt` e o desenho em `mapa/Mapa.kt`): círculo com número grande, na cor do carro, com selo de trava ou de última parada; o ponto de partida/destino é um quadrado com letra.
- **Lista em forma de trajeto** (`ItemTrajeto` em `ui/Folha.kt`): os números ligados por uma linha vertical, com o início ou o fim em destaque.
- **Cor no botão de ícone**: `OdBotaoIcone` não aceita cor. No resultado, o cadeado travado e o aberto só se distinguem pelo desenho; com cor ficaria mais claro.

## Para depois

- **Ícone**: conferido só pelas medidas da zona segura. Vale olhar no celular de verdade e ajustar o desenho se quiser.
- **Carros manuais**: o número de carros é exato (cada carro com pelo menos uma parada), como combinado. Uma opção "até N carros" ficou de fora.
- **Restrições de conversão**: o cálculo respeita mão única, mas não as placas de "proibido virar à esquerda" do OpenStreetMap.
- **Trava num carro que não existe mais**: hoje o app avisa. A alternativa seria aumentar os carros sozinho.
- **Uber com várias paradas**: o link segue a documentação do Uber, mas ela não diz quantas paradas o app aceita e pede um cadastro (`client_id`) que o Rotas não usa. Precisa de teste no celular. Se não funcionar, tirar o botão ou abrir só com a primeira parada.
- **Servidor principal do mapa**: o wiki do OpenStreetMap desaconselha usar o `overpass-api.de` em aplicativos que só consomem os dados. Com poucos usuários não há problema; se o app crescer, pôr o servidor reserva como principal ou oferecer cidades já prontas para baixar.
- **Arrastar uma parada para outro carro**: hoje a ordem manual muda só dentro do carro. Para mudar de carro existe a trava.
- **Ditar a lista de endereços por voz**.
- **Partida no grupo salvo**: o grupo guarda só as paradas. Poderia guardar também a partida ou o destino.
