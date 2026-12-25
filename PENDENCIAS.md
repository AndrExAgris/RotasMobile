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

- **Preparo em segundo plano**: hoje a preparação da cidade precisa do app aberto até terminar (o download leva de 1 a 2 minutos). Com um serviço em primeiro plano (ou WorkManager), ela continuaria com a tela desligada ou o app fechado.
- **Servidor de mapas reserva**: o download usa só o `overpass-api.de` (tenta de novo sozinho quando ele está ocupado). Se ele ficar fora do ar por muito tempo, dá para cair para outro servidor Overpass.
- **Ícone**: conferido só pelas medidas da zona segura. Vale olhar no celular de verdade e ajustar o desenho se quiser.
- **Carros manuais**: o número de carros é exato (cada carro com pelo menos uma parada), como combinado. Uma opção "até N carros" ficou de fora.
- **Abrir o Uber já com as paradas**: o Uber aceita um link com partida, destino e até 5 paradas extras. Pouparia o copiar e colar, mas muda o fluxo; decidir antes.
- **Colar uma lista de endereços** (do WhatsApp, por exemplo) ou ditar por voz, criando várias paradas de uma vez.
- **Restrições de conversão**: o cálculo respeita mão única, mas não as placas de "proibido virar à esquerda" do OpenStreetMap.
- **Trava num carro que não existe mais**: hoje o app avisa. A alternativa seria aumentar os carros sozinho.
