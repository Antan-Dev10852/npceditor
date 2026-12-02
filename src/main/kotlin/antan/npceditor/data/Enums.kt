package antan.npceditor.data

enum class WandMode(val translationKey: String) {
    CREATION("npceditor.mode.creation"),
    EDITING("npceditor.mode.editing"),
    DUPLICATION("npceditor.mode.duplication"),
    SELECTION("npceditor.mode.selection");

    companion object {
        fun parse(value: String?, fallback: WandMode = CREATION): WandMode =
            entries.firstOrNull { it.name.equals(value, true) } ?: fallback
    }
}

enum class MovementType(val label: String, val description: String) {
    STATIONARY("Stationary", "The NPC stays in place and does not react to players."),
    LOOK_AT_PLAYERS("Look at players", "The NPC stays in place but keeps its normal head tracking."),
    WANDER("Wander", "The NPC walks around freely at the configured speed."),
    LEASHED_WANDER("Wander near post", "The NPC wanders but walks back when it strays beyond the radius."),
    PATH("Follow path", "The NPC walks between the saved waypoints."),
    FOLLOW_PLAYER("Follow nearest player", "The NPC follows the closest player within range.");

    companion object {
        fun parse(value: String?, fallback: MovementType = LOOK_AT_PLAYERS): MovementType =
            entries.firstOrNull { it.name.equals(value, true) } ?: fallback
    }
}
