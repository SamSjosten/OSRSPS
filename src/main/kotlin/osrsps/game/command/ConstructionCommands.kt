package osrsps.game.command

import osrsps.game.World

/**
 * `::hangman <word>` sets the word the player's next Hangman game takes, in place of the Wiki's answers from the
 * dialogue file, for test scripts that run without that file (`::hangman` alone goes back to the answers).
 * `::jester <emote>` makes the jesters the player activates do only that emote (an emote tab index, 0 Yes to 21 Salute),
 * so a test script knows what to copy (`::jester` alone goes back to random ones). `::treasurehunt here` makes the
 * player's next treasure hunt hide the fairy on the tile they activate it from, so a test script can find her
 * (`::treasurehunt` alone goes back to hiding her anywhere). `::balance <air> <water>` sets the colour of the elemental
 * balance spheres in the player's house (air over earth, water over fire, -6 to 6 each), so a test script knows what
 * to cast. Admins only.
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
    register("treasurehunt", "::treasurehunt [here]", admin = true) {
        val here = when (args.firstOrNull()) { null -> false; "here" -> true; else -> fail("Usage: ::treasurehunt [here]") }
        world.treasureHunt.setTestHere(player, here)
        reply(if (here) "Your next treasure fairy hides where you stand" else "The treasure fairy hides anywhere again")
    }
    register("balance", "::balance <air> <water>", admin = true) {
        val shades = args.map { it.toIntOrNull()?.takeIf { n -> n in -6..6 } ?: fail("Usage: ::balance <air> <water>, -6 to 6 each") }
        if (shades.size != 2) fail("Usage: ::balance <air> <water>, -6 to 6 each")
        val set = world.elementalBalance.setStates(player, shades[0], shades[1])
        if (set == 0) fail("No elemental balance sphere in your house")
        reply("Set $set elemental balance sphere(s) to air ${shades[0]}, water ${shades[1]}")
    }
}
