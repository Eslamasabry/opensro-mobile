package com.opensro.core.protocol

object ProtocolConstants {
    const val DEFAULT_API_BASE = "https://opensro.online/api"
    const val PROTOCOL_VERSION = 28
    const val PROTOCOL_HEADER = "X-OpenSRO-Protocol"
    const val REFERENCES_CONTRACT = 4
    const val ENVELOPE_VERSION: Byte = 2
    const val MAX_CLIENT_FRAME_BYTES = 64 shl 10
    const val MAX_SERVER_FRAME_BYTES = 16 shl 20
    const val PING_INTERVAL_MS = 5_000L
    const val STREAM_ACK_INTERVAL_MS = 1_000L
    const val STREAM_ACK_LARGE_FRAME_BYTES = 1 shl 20
}

object Opcodes {
    // Transport control (0x0001..0x00FF)
    const val OP_HELLO = 0x0001
    const val OP_WELCOME = 0x0002
    const val OP_PING = 0x0003
    const val OP_PONG = 0x0004
    const val OP_BYE = 0x0005
    const val OP_ENTER_WORLD = 0x0006
    const val OP_ENTER_WORLD_RESULT = 0x0007
    const val OP_STRUCTURED_SIDECAR = 0x0008
    const val OP_PREDICTED_MOVE = 0x0009
    const val OP_PREDICTED_MOVE_RESULT = 0x000A
    const val OP_STREAM_ACK = 0x000B
    const val OP_TRANSPORT_REPORT = 0x000C
    const val MAX_RESERVED_OPCODE = 0x0005
    const val MAX_CONTROL_OPCODE = 0x00FF

    // Native S->C / bidirectional world frames
    const val GAME_READY = 0x3012
    const val OBJECT_LIST_START = 0x30CB
    const val SINGLE_OBJECT_SPAWN = 0x30D7
    const val OBJECT_SOURCE_MOVE = 0x30E3
    const val POINTS_UPDATE = 0x30B3
    const val OBJECT_STATE_REFRESH = 0x3122
    const val COS_RECORD_CREATE = 0x3158
    const val SERVER_CLOCK_GID_LATCH = 0x32A6
    const val LOCAL_REBIRTH_REQUEST = 0x32DC
    const val OBJECT_LIST_FINALIZE = 0x330A
    const val RESET_CLIENT = 0x3369
    const val VITALS_UPDATE = 0x33A6
    const val OBJECT_LIST_CHUNK = 0x3417
    const val COS_INFO_UPDATE = 0x3508
    const val CHAT_BROADCAST = 0x3667
    const val RESET_REGION = 0x366A
    const val COS_STATE_REFRESH = 0x3691
    const val OBJECT_DESPAWN = 0x36AB
    const val LEVEL_UP_EFFECT = 0x36B0
    const val RESET_CLIENT_ACK = 0x36DD
    const val MOVEMENT_SPEED = 0x376F
    const val BASE_STATS = 0x343C

    // Native C->S / S->C requests & answers
    const val ITEM_MOVE_REQUEST = 0x706D
    const val TARGET_INTERACT = 0x72CD
    const val NPC_ACTION_REQUEST = 0x7338
    const val BERSERK_REQUEST = 0x7341
    const val CHAT_REQUEST = 0x7367
    const val PORTAL_REQUEST = 0x7495
    const val ITEM_USE_REQUEST = 0x75BD
    const val COS_COMMAND_REQUEST = 0x769E

    const val ITEM_MOVE_RESPONSE = 0xB06D
    const val SKILL_CAST_RESULT = 0xB245
    const val ACTION_STATE = 0xB2CD
    const val OBJECT_SOURCE_CORRECTION = 0xB2F5
    const val NPC_INTERACTION_ACK = 0xB338
    const val BERSERK_RESPONSE = 0xB341
    const val OBJECT_SELECT_RESULT = 0xB45A
    const val PORTAL_RESULT = 0xB495
    const val ITEM_USE_RESPONSE = 0xB5BD
    const val COS_COMMAND_RESULT = 0xB69E
    const val MOVEMENT_ACK = 0xB738
}
