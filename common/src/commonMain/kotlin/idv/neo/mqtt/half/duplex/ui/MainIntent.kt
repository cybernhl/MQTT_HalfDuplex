package idv.neo.mqtt.half.duplex.ui

import idv.neo.protocol.communication.Role


sealed class MainIntent {
    data object ConnectOrDisconnect : MainIntent()
    data object ResetTrafficStats : MainIntent()

    data class UpdateBaseTopic(val message: String) : MainIntent()
    data object ConfirmBaseTopic : MainIntent() // New
    data object SubscribeToTopic : MainIntent() // New

    data class SelectRole(val role: Role) : MainIntent()
    data class UpdateMessageToSend(val message: String) : MainIntent()
    data object SendMessage : MainIntent()
    data object ToggleRoleDropdown : MainIntent()
    data object DismissRoleDropdown : MainIntent()
    data object ClearOperationError : MainIntent()
}