package idv.neo.mqtt.half.duplex.ui

class AndroidPlatform : Platform {
    override val name: String = System.getProperty("os.name")
}

actual fun getPlatform(): Platform = AndroidPlatform()