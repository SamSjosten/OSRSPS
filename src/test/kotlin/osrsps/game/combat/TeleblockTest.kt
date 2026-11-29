package osrsps.game.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import osrsps.game.Player
import osrsps.game.Wilderness
import osrsps.game.content.BountyHunterLines
import osrsps.game.content.HomeTeleportLines

class TeleblockTest {
    private val caster = Player(1, "alice", 3090, 3800, 0)
    private val target = Player(2, "bob", 3095, 3800, 0)

    @Test
    fun `teleports stop above level 20 and while Tele Blocked`() {
        assertEquals(emptyList(), Teleblock.refusal(target, 20))
        assertEquals(listOf(HomeTeleportLines.WILDERNESS, HomeTeleportLines.WILDERNESS_2), Teleblock.refusal(target, 21))
        Teleblock.block(target, caster, Teleblock.TICKS)
        assertEquals(listOf(PvpLines.TELEPORT_BLOCKED), Teleblock.refusal(target, 0))
        assertEquals(listOf(HomeTeleportLines.WILDERNESS, HomeTeleportLines.WILDERNESS_2), Teleblock.refusal(target, 36), "the level first")
    }

    @Test
    fun `no teleport works anywhere in Daimon's Crater, its fort included`() {
        for ((x, z) in listOf(3423 to 4060, 3372 to 4044, 3328 to 3968, 3519 to 4159)) {
            val player = Player(3, "cal", x, z, 0)
            assertEquals(listOf(BountyHunterLines.NO_TELEPORT), Teleblock.refusal(player, Wilderness.level(x, z)), "at $x, $z")
        }
        assertEquals(emptyList(), Teleblock.refusal(Player(3, "cal", 3140, 3619, 0), Wilderness.level(3140, 3619)), "Ferox, by the portal")
    }

    @Test
    fun `a block counts down to its end, and ends outside the Wilderness`() {
        Teleblock.block(target, caster, 2)
        assertEquals("alice", target.teleblockedBy)
        Teleblock.countDown(target)
        assertEquals(1, target.teleblockTicks)
        Teleblock.countDown(target)
        assertEquals(0, target.teleblockTicks)
        assertEquals(null, target.teleblockedBy)

        Teleblock.block(target, caster, Teleblock.TICKS)
        target.x = 3095
        target.z = 3500
        Teleblock.countDown(target)
        assertEquals(0, target.teleblockTicks, "south of the ditch")
    }
}
