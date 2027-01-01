package app.lanternloom.game

object NativeCrash {
    init {
        System.loadLibrary("blip_buf")
        System.loadLibrary("lantern")
    }

    external fun install(path: String)
}
