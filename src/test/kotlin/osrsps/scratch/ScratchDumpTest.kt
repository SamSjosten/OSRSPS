package osrsps.scratch

import com.displee.cache.CacheLibrary
import org.junit.jupiter.api.Test
import osrsps.cache.FurnitureLoader
import osrsps.cache.MapCollisionLoader
import osrsps.game.skill.construction.RoomType
import java.io.File

class ScratchDumpTest {
    @Test
    fun dump() {
        val lib = CacheLibrary.create("/tmp/claude-0/data/cache")
        val furniture = FurnitureLoader.load(lib)
        val world = MapCollisionLoader.loadWorld(lib)
        val out = StringBuilder()
        val types = listOf(RoomType.FORMAL_GARDEN, RoomType.SUPERIOR_GARDEN, RoomType.MENAGERIE_OUTDOORS, RoomType.MENAGERIE_INDOORS, RoomType.THRONE_ROOM, RoomType.OUBLIETTE, RoomType.DUNGEON_CORRIDOR, RoomType.DUNGEON_JUNCTION, RoomType.DUNGEON_STAIRS, RoomType.TREASURE_ROOM, RoomType.ACHIEVEMENT_GALLERY, RoomType.PORTAL_NEXUS, RoomType.LEAGUE_HALL, RoomType.QUEST_HALL)
        for (type in types) {
            out.appendLine("=== ${type.key} id ${type.id} template ${type.templateX},${type.templateZ}")
            furniture.rooms[type.id].orEmpty().forEachIndexed { i, opts ->
                out.appendLine("  idx $i: " + opts.joinToString("; ") { "${it.row} ${it.name} L${it.level} ${it.materials} icon${it.icon}${if (it.hidden) " hidden" else ""}${it.upgradeFrom?.let { u -> " up$u" } ?: ""}" })
            }
            for (level in 0..3) for (dx in 0..7) for (dz in 0..7) {
                for (loc in world.locs.at(type.templateX + dx, type.templateZ + dz, level)) {
                    val t = world.locTypes[loc.id] ?: continue
                    out.appendLine("  L$level $dx,$dz ${loc.id} ${t.name} shape${loc.shape} ang${loc.angle} ops=${t.ops}")
                }
            }
        }
        File("/tmp/claude-0/-home-user/4a2df41f-ae7a-5c44-bd44-cf0f3132a503/scratchpad/rooms-dump.txt").writeText(out.toString())
    }
}
