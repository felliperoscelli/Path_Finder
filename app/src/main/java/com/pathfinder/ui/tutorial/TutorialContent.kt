package com.pathfinder.ui.tutorial

/** Uma página do tutorial: título e os parágrafos curtos (um por item). */
data class TutorialPage(val topic: TutorialTopic, val title: String, val items: List<String>)

/** Assunto de cada página (escolhe o ícone). */
enum class TutorialTopic { WELCOME, MAP, OFFLINE, ZOOM, CREATE, EDIT, NAVIGATE, GROUP, COORDINATOR, CHECKLIST, TIPS }

/** Texto do tutorial "Como usar o app", na ordem em que as coisas são feitas antes de um evento. */
object TutorialContent {
    val pages = listOf(
        TutorialPage(
            TutorialTopic.WELCOME,
            "Bem-vindo ao Path Finder",
            listOf(
                "App de pistas de orientação para clubes: o coordenador cria a pista e os monitores navegam com alerta de desvio.",
                "Funciona sem internet: os mapas são baixados antes e os celulares conversam entre si por Bluetooth e Wi-Fi Direct. Onde houver sinal, dá para usar também a internet (4G, Wi-Fi ou Starlink).",
                "Primeiro passo: em Configurações, coloque seu nome e escolha o perfil (Coordenador, Monitor ou Repetidor).",
                "Quando o app pedir, aceite a localização e as notificações: é com elas que o GPS e os avisos funcionam durante a pista. Deixe também a localização do celular ligada (barra de cima): sem ela, nem o GPS nem a rede local funcionam.",
            ),
        ),
        TutorialPage(
            TutorialTopic.MAP,
            "Mapa",
            listOf(
                "O botão Mapa mostra onde você está, em tempo real: o ponto azul é você e a seta indica para onde está indo.",
                "Botões à direita: camadas, bússola (toque para deixar o norte para cima) e minha localização. Gire o mapa com dois dedos.",
                "Camadas: curvas de nível (relevo, trilhas e rios) ou satélite. Com internet o satélite é nítido (dá para ver casas, estradas de terra e árvores); sem internet, só onde foi baixado no dia.",
                "Toque em \"Trilhas\" para escolher quais trilhas aparecem. Dá para mostrar várias ao mesmo tempo, cada uma com uma cor.",
                "A bandeira verde marca o início da pista e a quadriculada, o fim. Toque num ponto para abrir a trilha ou navegar.",
            ),
        ),
        TutorialPage(
            TutorialTopic.OFFLINE,
            "Baixar o mapa para usar sem internet",
            listOf(
                "Sem internet o mapa só mostra o que foi baixado. Baixe com Wi-Fi, antes de sair para a pista.",
                "No Mapa, toque no ícone de download (no alto, à direita) para abrir Mapas offline.",
                "Enquadre a área: o botão \"Trilha\" mostra a pista inteira com uma folga em volta, e \"Minha posição\" leva o mapa até você. Também dá para arrastar o mapa. O que aparece na tela é o que será baixado.",
                "Curvas de nível: escolha os zooms e toque em \"Baixar área visível\". Ficam guardadas no celular por 1 ano; dá para baixar na semana do evento.",
                "Satélite nítido: toque em \"Baixar satélite nítido\" no dia do evento. Ele só vale 24 horas (regra do fornecedor da imagem, a Esri); depois disso, sem internet, aparece um satélite menos nítido.",
                "As áreas baixadas aparecem na lista \"Áreas baixadas\": toque para ver no mapa, ou na lixeira para apagar.",
            ),
        ),
        TutorialPage(
            TutorialTopic.ZOOM,
            "Níveis de zoom",
            listOf(
                "O zoom diz de quão longe até quão perto o mapa fica guardado. Cada nível a mais mostra a área 2 vezes mais de perto.",
                "Zoom 13: a cidade inteira. Zoom 16: quadras e ruas (escala de uns 300 m). Zoom 17: casas e estradas de terra (uns 100 m). Zoom 19: o mais perto (uns 40 m).",
                "Cada nível a mais tem 4 vezes mais imagens para baixar. Se a área for grande demais, o app avisa: aproxime o mapa da pista ou baixe até um zoom menor.",
                "Para a pista: curvas de nível até o 17 (o máximo delas) e satélite até o 19 só na área da pista.",
                "Aproximando além do que foi baixado, o mapa só amplia a imagem: fica suave, mas sem detalhe novo.",
            ),
        ),
        TutorialPage(
            TutorialTopic.CREATE,
            "Criar uma trilha",
            listOf(
                "Jeito mais rápido: no Mapa, toque em \"Gravar\", dê um nome e saia andando. O app grava o caminho pelo GPS e, quando você para, pergunta \"Marcar ponto aqui?\". Enquanto grava, o botão mostra \"Gravando\" e leva de volta à gravação.",
                "Para criar sem gravar (ou importar um arquivo .gpx ou .json): no Mapa, Trilhas → Gerenciar → Nova trilha. No mapa de uma trilha que já existe, \"Gravar\" continua a gravação nela.",
                "\"Marcar ponto\" usa a posição atual do GPS. O botão de teclado deixa digitar as coordenadas (UTM ou latitude/longitude).",
                "Para pôr um ponto em qualquer lugar, toque e segure no mapa: aparece um pino laranja com as coordenadas e a distância até o último ponto. Toque e segure o pino para arrastá-lo e, quando estiver no lugar certo, toque em \"Adicionar ponto\".",
            ),
        ),
        TutorialPage(
            TutorialTopic.EDIT,
            "Editar, imprimir e enviar",
            listOf(
                "O lápis liga o modo edição: arraste os pontos para mudá-los de lugar e toque num ponto para renomear, apagar ou corrigir as coordenadas.",
                "Para mudar a ordem, toque no ponto e escolha outro \"Número na pista\": o 3 virando 2 faz o antigo 2 virar 3. As distâncias e azimutes são refeitos.",
                "A lista de pontos mostra distâncias e azimutes, gera a ficha em PDF e exporta a trilha.",
                "Em \"Enviar trilha\" o coordenador manda a pista para os monitores pela rede local.",
                "Em editar trilha: limites do alerta de desvio, hora limite, modo desafio e declinação.",
            ),
        ),
        TutorialPage(
            TutorialTopic.NAVIGATE,
            "Navegar",
            listOf(
                "Toque na bússola da trilha (no perfil Monitor, basta tocar na trilha). Informe o grupo e comece.",
                "A tela mostra o próximo ponto em verde, a distância, o azimute e uma seta que aponta para ele.",
                "Ao chegar perto do ponto (15 m) o celular toca e vibra. Se o grupo ficar fora da rota por muito tempo, toca o alarme de desvio.",
                "No modo desafio o monitor não vê distância nem direção: o app só avisa a chegada e o desvio.",
            ),
        ),
        TutorialPage(
            TutorialTopic.GROUP,
            "Grupo e rede local",
            listOf(
                "Em Grupo, ligue a rede local: os celulares se conectam sem internet, com alcance de 100 a 200 m em campo aberto (menos na mata).",
                "Use o mesmo código do evento em todos os celulares (Configurações → Evento).",
                "Com a rede ligada, cada celular manda a sua posição para os outros, mesmo sem seguir uma trilha: no Mapa, quem está navegando aparece com a cor da situação e quem não está aparece em azul (\"Sem trilha\").",
                "As mensagens passam de celular em celular e ficam guardadas até alguém chegar perto, então quem está longe também recebe.",
                "Repetidor: um celular deixado no meio da pista, ligado a um power bank, só para repassar as mensagens.",
                "Internet (opcional): em Configurações → Rede, ligue \"Usar também a internet\" e aceite o aviso. Precisa do código do evento. Com sinal, posições, mensagens, alertas e emergências também vão pelo servidor: o coordenador acompanha os grupos de longe, até da cidade.",
                "Basta um celular com sinal: ele leva para a internet o que recebe dos vizinhos pela rede local e traz de volta o que chega de lá. Se o sinal cair, o que ficou guardado sai quando ele voltar.",
                "Em Grupo, o cartão da rede mostra \"Internet: conectada\" ou \"aguardando sinal\". Com muitos celulares, um \"Intervalo de envio de posição\" maior (Configurações → Rede) economiza bateria e dados.",
            ),
        ),
        TutorialPage(
            TutorialTopic.COORDINATOR,
            "Painel, mensagens e emergência",
            listOf(
                "O coordenador acompanha os grupos no Painel (Grupo → Painel do coordenador): verde na rota, laranja afastado, vermelho fora da rota, cinza sem notícias.",
                "Mensagens vão para todos ou para um grupo. O monitor tem alertas rápidos, como \"Precisamos de ajuda\".",
                "Emergência: o monitor toca o botão e o coordenador recebe um alarme repetido até tocar \"Ciente\".",
                "O coordenador pode mandar um grupo voltar à base. No fim, o Resultado (troféu na lista de pontos) mostra os tempos de cada grupo. Se for competição, ligue \"Classificação por tempo\" para ver 1º, 2º, 3º (também no PDF).",
            ),
        ),
        TutorialPage(
            TutorialTopic.CHECKLIST,
            "Antes do evento",
            listOf(
                "Na semana: crie a pista, confira a ordem dos pontos e baixe as curvas de nível da área (botão \"Trilha\" em Mapas offline).",
                "Em todos os celulares: nome, perfil e o mesmo código do evento. Envie a trilha aos monitores. Se for usar a internet, ligue-a em todos (Configurações → Rede).",
                "Faça um ensaio em casa com os celulares na mesa: ligue \"Permitir ensaio com caminhada simulada\" em Configurações e use \"Ensaiar\" na navegação.",
                "No dia, com Wi-Fi: baixe o satélite nítido da área da pista (vale 24 h) e carregue todos os celulares até 100%.",
            ),
        ),
        TutorialPage(
            TutorialTopic.TIPS,
            "Durante e depois do evento",
            listOf(
                "Bateria: com o GPS ligado e a tela acesa, o celular gasta uns 10% por hora. Leve power bank nas pistas longas.",
                "Para ler no sol, ligue o alto contraste em Configurações. Para poupar bateria, desligue \"Manter a tela acesa durante a navegação\": os avisos tocam mesmo com a tela apagada.",
                "Depois do evento: Configurações → Diagnóstico de campo → \"Exportar (.csv)\" e mande o arquivo de cada celular para quem cuida do app. Ele ajuda a ajustar alarmes e bateria.",
                "Este tutorial fica no botão \"Como usar o app\" da página inicial.",
            ),
        ),
    )
}
