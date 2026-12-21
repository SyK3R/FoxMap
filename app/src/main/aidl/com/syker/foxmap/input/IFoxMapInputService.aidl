package com.syker.foxmap.input;

// Interface exposta pelo processo privilegiado criado pelo Shizuku
// (uid shell). Todas as chamadas aqui acabam virando um comando de shell
// "input ..." - o mesmo binário que o `adb shell input` usa - então não
// existe injeção de evento em processo de terceiros nem leitura de
// estado de outros apps: é só geração de toque/tecla, igual a encostar
// na tela.
interface IFoxMapInputService {

    // Toque único e rápido (tap) em (x, y).
    void tap(int x, int y);

    // Início de um toque contínuo (dedo "encostado") em (x, y), com um
    // pointerId lógico para permitir múltiplos toques simultâneos
    // (ex.: WASD virtual + botão de ação ao mesmo tempo).
    void touchDown(int pointerId, int x, int y);

    // Move um toque já em andamento para uma nova posição (ex.: joystick
    // virtual sendo arrastado).
    void touchMove(int pointerId, int x, int y);

    // Solta o toque identificado por pointerId.
    void touchUp(int pointerId);

    // Swipe simples ponta a ponta com duração em ms.
    void swipe(int x1, int y1, int x2, int y2, int durationMs);

    int getVersion();

    void destroy();
}
