# Nexora Touch Engine

Projeto Android independente (Kotlin) com painel experimental de sensibilidade X/Y e verificação de permissão Shizuku.

## Abrir
1. Extraia o ZIP.
2. Abra a pasta `NexoraTouchEngine` no Android Studio.
3. Aguarde a sincronização do Gradle.
4. Compile e instale em um dispositivo Android compatível.
5. Inicie o Shizuku separadamente e conceda a permissão pelo botão do app.

## Limitação importante
Este projeto **não multiplica os eventos de toque de jogos**. Os controles X/Y são apenas uma interface/configuração local. Android não disponibiliza a aplicativos comuns uma API pública para transformar globalmente os eventos de entrada de outros apps. Shizuku permite executar operações com a identidade ADB em certos contextos, mas não concede automaticamente acesso ao InputDispatcher nem ignora o isolamento do Android.

O projeto é um ponto de partida para desenvolver funções compatíveis e legítimas; não promete compatibilidade universal com jogos.

## Versão
- versionName: 1.0.0
- versionCode: 1
