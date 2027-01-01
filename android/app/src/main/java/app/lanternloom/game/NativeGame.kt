package app.lanternloom.game

import java.nio.ByteBuffer

object NativeGame {
    init {
        System.loadLibrary("blip_buf")
        System.loadLibrary("lantern")
    }

    external fun boot(rom: String, save: String): Boolean
    external fun close()
    external fun step(buttons: Int)
    external fun frame(): Int
    external fun width(): Int
    external fun height(): Int
    external fun copyVideo(buffer: ByteBuffer): Boolean
    external fun drainAudio(pcm: ShortArray, frames: Int): Int
    external fun markers(): FloatArray
    external fun setHideRomText(hide: Boolean)
    external fun dialogue(): Array<String>?
}
