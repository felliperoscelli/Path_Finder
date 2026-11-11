package com.pathfinder.ui.welcome

/**
 * Termos de uso e política de privacidade mostrados no primeiro uso. Ao mudar o texto de forma
 * importante, subir [VERSION]: o app pede o aceite de novo.
 */
object Terms {
    const val VERSION = 2

    /** Contato do responsável pelos dados (LGPD). shortcut: a definir antes de publicar na Play. */
    const val CONTACT = "o responsável pelo app (contato a definir)"

    /** Resumo na tela de boas-vindas. */
    val summary = listOf(
        "O Path Finder é de uso exclusivo de maiores de 18 anos.",
        "Para acompanhar a pista, o app usa a localização do celular e a envia aos outros celulares do mesmo evento (rede local por Bluetooth e Wi-Fi).",
        "Também são compartilhados o seu nome, o perfil, o nome do grupo e a bateria do celular. Nada disso é vendido ou usado para propaganda.",
        "As trilhas, mensagens e o registro de diagnóstico ficam guardados só no celular, até você apagar.",
    )

    /** Consentimento específico (LGPD) para ligar o envio pela internet. */
    val cloudConsent = listOf(
        "Com a internet ligada (4G, Wi-Fi ou Starlink), a sua posição, a bateria, as mensagens, os alertas e as trilhas enviadas também passam pelo servidor do Firebase (Google), no Brasil (São Paulo), além da rede local.",
        "Assim o coordenador acompanha os grupos de longe, e um celular com sinal leva as informações dos outros ao servidor.",
        "Só celulares com o mesmo código do evento recebem essas informações. Elas vencem em no máximo 24 horas e, depois disso, são apagadas do servidor pelo app na próxima vez que um celular do evento se conectar.",
        "Você pode desligar a qualquer momento em Configurações → Rede.",
    )

    val termsOfUse = listOf(
        "1. Quem pode usar. O app é para maiores de 18 anos, como coordenadores e monitores de clubes. Os participantes menores de idade não devem usar o app nem ter o nome completo escrito nele: use o nome da unidade ou do grupo.",
        "2. Para que serve. Apoio à organização de pistas de orientação. O app não substitui a supervisão de adultos, mapa, bússola, comunicação de emergência nem os cuidados de segurança do evento. O GPS e a rede local podem falhar ou ficar sem sinal.",
        "3. Responsabilidade. Quem organiza o evento é responsável por ele. O app é oferecido como está, sem garantia de funcionamento contínuo.",
        "4. Mapas. As curvas de nível são do OpenTopoMap (dados do OpenStreetMap). A imagem de satélite nítida é fornecida pela Esri (\"Powered by Esri\") e a de reserva, pela EOX. Ao usar o app, você concorda em não copiar, extrair, guardar por mais tempo do que o app permite (24 horas no caso da Esri) nem repassar essas imagens a terceiros, e em manter as atribuições dos fornecedores visíveis.",
        "5. Uso correto. Não use o app para seguir pessoas sem o conhecimento delas nem para qualquer fim ilegal.",
        "6. Mudanças. Estes termos podem mudar. Quando isso acontecer, o app pede o seu aceite de novo.",
    )

    val privacyPolicy = listOf(
        "Dados usados: nome e perfil que você informa, nome do grupo, código do evento, localização do celular (GPS), nível da bateria, trilhas, pontos e fotos que você cria, mensagens enviadas e recebidas, e um registro de diagnóstico do funcionamento (alarmes, sinal de GPS e bateria).",
        "Para quê: mostrar a sua posição no mapa, guiar a navegação, avisar desvios e emergências, e mostrar ao coordenador onde cada grupo está. É a finalidade de segurança do evento.",
        "Com quem é compartilhado: só com os celulares do mesmo evento (mesmo código), pela rede local. Os servidores de mapas (OpenTopoMap, Esri e EOX) recebem os pedidos das imagens do mapa, que indicam a região vista, e o endereço de internet do celular. Nada é vendido ou usado para propaganda.",
        "Por quanto tempo: a posição dos outros celulares fica guardada por até 6 horas; as mensagens da rede, por até 24 horas; as trilhas, o histórico de mensagens e o diagnóstico ficam até você apagar ou desinstalar o app.",
        "Envio pela internet: desligado até você ligar em Configurações → Rede, com um consentimento específico. Ligado, as mesmas informações da rede local (posição, bateria, mensagens, alertas e trilhas enviadas) também passam pelo servidor do Firebase (Google), no Brasil (São Paulo), separadas pelo código do evento, vencem em no máximo 24 horas e, depois disso, são apagadas do servidor pelo app na próxima vez que um celular do evento se conectar. Dá para desligar a qualquer momento.",
        "Seus direitos (LGPD, art. 18): saber quais dados existem, corrigir, apagar e retirar o consentimento. Quase tudo fica só no seu celular: dá para corrigir em Configurações, apagar trilhas e mensagens no app ou desinstalá-lo. Para dúvidas, fale com $CONTACT.",
    )
}
