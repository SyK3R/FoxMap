# FoxMap

Mapeador de teclado físico -> toque na tela para Android 10+ (minSdk 29),
no estilo Panda Mouse Pro / Octopus, feito sem root usando **Shizuku**.

> Escopo deste primeiro marco: engine de mapeamento + um tipo de input
> (teclado físico -> toque), como fatia vertical ponta a ponta. Multi-touch
> simultâneo real (ex.: segurar W+D ao mesmo tempo) ainda não está
> implementado — ver "Limitações conhecidas" abaixo.

## Arquitetura

```
KeyCaptureAccessibilityService  (intercepta tecla física, consome o evento)
            |
            v
     KeyToTouchEngine           (decide: tap rápido ou hold contínuo)
            |
            v
      InputInjector             (cliente, processo normal do app)
            |  bind via Shizuku.bindUserService
            v
   FoxMapInputService           (processo privilegiado, uid shell)
            |  roda `input touchscreen ...`
            v
      Sistema Android           (o mesmo caminho de um toque de dedo real)
```

- **Shizuku**: dá ao app acesso a um processo com uid `shell` sem precisar
  de root (via ADB wireless debugging) ou com root (se o dispositivo já
  tiver). É esse processo que tem permissão de injetar toque.
- **AccessibilityService** com `canRequestFilterKeyEvents`: único jeito,
  sem root, de interceptar uma tecla física do teclado/gamepad antes do
  jogo em primeiro plano recebê-la.

## Build no Termux

```bash
cd FoxMap
# se ainda não gerou o wrapper (gradle/wrapper/gradle-wrapper.jar):
gradle wrapper --gradle-version 8.7
./gradlew assembleDebug
```

O APK fica em `app/build/outputs/apk/debug/app-debug.apk`.
Instale com `adb install -r app/build/outputs/apk/debug/app-debug.apk` ou
copiando o APK pro dispositivo.

## Primeiro uso no aparelho

1. Instale e abra o app **Shizuku** (Play Store ou F-Droid) e inicie o
   serviço (ADB wireless debugging em Configurações > Opções do
   desenvolvedor > Depuração sem fio, depois `Ativar Shizuku` no app dele
   — ou root, se disponível).
2. Abra o FoxMap, toque em **"Conceder permissão do Shizuku"**.
3. Toque em **"Abrir Acessibilidade"** e ative o serviço **FoxMap -
   Captura de teclado**.
4. Toque em **"Adicionar mapeamento"** e cadastre, por tecla:
   - Nome da tecla (ex.: `KEYCODE_W`, `KEYCODE_SPACE`)
   - Coordenadas X/Y da tela onde o toque deve acontecer
   - Se é "hold" (segura enquanto a tecla está pressionada) ou "tap"
     (toque único a cada keydown)
5. Toque em **"Iniciar mapeamento"**. Uma notificação fixa confirma que
   está ativo.

## Limitações conhecidas / próximos passos

- `FoxMapInputService` usa o binário `input` (o mesmo do
  `adb shell input tap/swipe`), que só controla **um ponteiro por vez**.
  Para multi-touch real, o próximo passo é substituir o backend por um
  dispositivo virtual criado via `/system/bin/uinput`, mantendo a mesma
  interface `IFoxMapInputService` (o resto do app não muda).
- Não há overlay de configuração visual ainda (captura de toque na tela
  para posicionar o mapeamento); por ora as coordenadas X/Y são digitadas
  manualmente.
- Sem persistência de múltiplos perfis (só um perfil ativo por vez).

## Publicando no GitHub

Depois do build local funcionar:

```bash
git init
git add .
git commit -m "Scaffold inicial do FoxMap: Shizuku + captura de teclado + engine de mapeamento"
git branch -M main
git remote add origin https://github.com/SyK3R/FoxMap.git
git push -u origin main
```

Se o repositório remoto já tiver conteúdo (README criado pelo GitHub,
por exemplo), rode `git pull --rebase origin main` antes do push.
