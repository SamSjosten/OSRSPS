package osrsps.game.command

import osrsps.game.World

/**
 * `::hangman <word>` sets the word the player's next Hangman game takes, in place of the Wiki's answers from the
 * dialogue file, for test scripts that run without that file (`::hangman` alone goes back to the answers).
 * `::jester <emote>` makes the jesters the player activates do only that emote (an emote tab index, 0 Yes to 21 Salute),
 * so a test script knows what to copy (`::jester` alone goes back to random ones). Admins only.
 */
fun CommandRegistry.registerConstructionCommands(world: World) {
    register("hangman", "::hangman [word]", admin = true) {
        val word = args.joinToString("").uppercase()
        if (word.isNotEmpty() && !word.all { it in 'A'..'Z' }) fail("Usage: ::hangman [word], letters A to Z only")
        world.hangman.setTestWord(player, word.ifEmpty { null })
        reply(if (word.isEmpty()) "Hangman takes the Wiki's answers again" else "Your next Hangman game's word is $word")
    }
    register("jester", "::jester [emote]", admin = true) {
        val emote = args.firstOrNull()?.let { it.toIntOrNull()?.takeIf { e -> e in osrsps.game.skill.construction.Jester.EMOTES } ?: fail("Usage: ::jester [emote], 0 (Yes) to 21 (Salute)") }
        world.jester.setTestEmote(player, emote)
        reply(if (emote == null) "The jester does random emotes again" else "Your next jester does only emote $emote")
    }
}
