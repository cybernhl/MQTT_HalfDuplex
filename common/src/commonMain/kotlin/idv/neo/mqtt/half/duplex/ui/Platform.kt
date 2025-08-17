package idv.neo.mqtt.half.duplex.ui

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform