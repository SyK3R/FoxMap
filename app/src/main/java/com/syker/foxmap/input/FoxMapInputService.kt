package com.syker.foxmap.input

import android.util.Log

/**
 * Implementação do serviço privilegiado. Essa classe NÃO roda no processo
 * normal do app: o Shizuku a instancia num processo separado, com o uid
 * "shell" (o mesmo uid que o `adb shell` usa), via
 * `Shizuku.bindUserService(...)`.
 *
 * Como o uid shell já tem permissão para rodar `/system/bin/input`
 * (o mesmo binário usado por `adb shell input tap x y`), toda a "mágica"
 * aqui é só montar a linha de comando certa e executar.
 *
 * Limitação atual (fatia vertical / primeiro marco): o binário `input`
 * padrão do Android só injeta UM ponteiro de toque por vez via
 * `motionevent DOWN/MOVE/UP`. Ou seja, dá pra segurar um toque (ex.: botão
 * de tiro) OU mover um analógico virtual, mas não dois toques
 * simultâneos de verdade ainda. Pra multi-touch real (ex.: WASD + botão de
 * ação ao mesmo tempo) o próximo passo é trocar essa implementação por um
 * dispositivo virtual via `/system/bin/uinput`, que é descrito no README.
 */
class FoxMapInputService : IFoxMapInputService.Stub() {

    companion object {
        private const val TAG = "FoxMapInputService"
        private const val VERSION = 1
    }

    // Construtor exigido pelo Shizuku para instanciar o UserService.
    constructor()

    override fun getVersion(): Int = VERSION

    override fun tap(x: Int, y: Int) {
        runShell("input touchscreen tap $x $y")
    }

    override fun touchDown(pointerId: Int, x: Int, y: Int) {
        // pointerId é ignorado por enquanto (ver limitação acima); mantido
        // na interface para não quebrar quem já consome a API quando o
        // backend de multi-touch via uinput for implementado.
        runShell("input touchscreen motionevent DOWN $x $y")
    }

    override fun touchMove(pointerId: Int, x: Int, y: Int) {
        runShell("input touchscreen motionevent MOVE $x $y")
    }

    override fun touchUp(pointerId: Int) {
        // O comando `motionevent UP` exige coordenadas, mas o sistema usa
        // a última posição conhecida do ponteiro; reenviamos (0,0) como
        // no-op seguro quando o chamador não guardou a última posição.
        runShell("input touchscreen motionevent UP 0 0")
    }

    override fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Int) {
        runShell("input touchscreen swipe $x1 $y1 $x2 $y2 $durationMs")
    }

    override fun destroy() {
        Log.i(TAG, "FoxMapInputService destruído")
    }

    private fun runShell(command: String) {
        try {
            val process = ProcessBuilder("sh", "-c", command)
                .redirectErrorStream(true)
                .start()
            process.waitFor()
        } catch (t: Throwable) {
            Log.e(TAG, "Falha ao executar: $command", t)
        }
    }
}
