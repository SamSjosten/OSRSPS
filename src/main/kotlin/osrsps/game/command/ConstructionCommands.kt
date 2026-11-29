package osrsps.game.command

import osrsps.game.World

/**
 * `::hangman <word>` sets the word the player's next Hangman game takes, in place of the Wiki's answers from the
 * dialogue file, for test scripts that run without that file (`::hangman` alone goes back to the answers). Admins only.
 */
fun CommandRegistry.registerConstructionCommands(world: World) {
    register("hangman", "::hangman [word]", admin = true) {
        val word = args.joinToString("").uppercase()
        if (word.isNotEmpty() && !word.all { it in 'A'..'Z' }) fail("Usage: ::hangman [word], letters A to Z only")
        world.hangman.setTestWord(player, word.ifEmpty { null })
        reply(if (word.isEmpty()) "Hangman takes the Wiki's answers again" else "Your next Hangman game's word is $word")
    }
}
