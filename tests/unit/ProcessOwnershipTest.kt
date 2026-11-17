package com.android.gamebar
fun testProcessOwnership() {
    check(ProcessOwnership.belongsTo("com.game", "com.game:service", emptyList()))
    check(ProcessOwnership.belongsTo("com.game", "renderer", listOf("com.game")))
    check(ProcessOwnership.belongsTo("com.game", "shared", listOf("com.game", "com.other")))
    check(!ProcessOwnership.belongsTo("com.game", "com.game.fake", emptyList()))
    check(!ProcessOwnership.belongsTo("com.game", "com.game:service", listOf("com.other")))
}
