package space.stecher.scanwatch.gen

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import org.junit.Test
import java.io.File

class IconDump {
    private fun f(v: Float) = if (v == v.toInt().toFloat()) v.toInt().toString() else "%.3f".format(java.util.Locale.ROOT, v).trimEnd('0')
    private fun svg(nodes: List<PathNode>) = nodes.joinToString("") { n -> when (n) {
        is PathNode.MoveTo -> "M${f(n.x)},${f(n.y)}"; is PathNode.RelativeMoveTo -> "m${f(n.dx)},${f(n.dy)}"
        is PathNode.LineTo -> "L${f(n.x)},${f(n.y)}"; is PathNode.RelativeLineTo -> "l${f(n.dx)},${f(n.dy)}"
        is PathNode.HorizontalTo -> "H${f(n.x)}"; is PathNode.RelativeHorizontalTo -> "h${f(n.dx)}"
        is PathNode.VerticalTo -> "V${f(n.y)}"; is PathNode.RelativeVerticalTo -> "v${f(n.dy)}"
        is PathNode.CurveTo -> "C${f(n.x1)},${f(n.y1)} ${f(n.x2)},${f(n.y2)} ${f(n.x3)},${f(n.y3)}"
        is PathNode.RelativeCurveTo -> "c${f(n.dx1)},${f(n.dy1)} ${f(n.dx2)},${f(n.dy2)} ${f(n.dx3)},${f(n.dy3)}"
        is PathNode.ReflectiveCurveTo -> "S${f(n.x1)},${f(n.y1)} ${f(n.x2)},${f(n.y2)}"
        is PathNode.RelativeReflectiveCurveTo -> "s${f(n.dx1)},${f(n.dy1)} ${f(n.dx2)},${f(n.dy2)}"
        is PathNode.QuadTo -> "Q${f(n.x1)},${f(n.y1)} ${f(n.x2)},${f(n.y2)}"
        is PathNode.RelativeQuadTo -> "q${f(n.dx1)},${f(n.dy1)} ${f(n.dx2)},${f(n.dy2)}"
        is PathNode.ReflectiveQuadTo -> "T${f(n.x)},${f(n.y)}"; is PathNode.RelativeReflectiveQuadTo -> "t${f(n.dx)},${f(n.dy)}"
        is PathNode.ArcTo -> "A${f(n.horizontalEllipseRadius)},${f(n.verticalEllipseRadius)} ${f(n.theta)} ${if (n.isMoreThanHalf) 1 else 0},${if (n.isPositiveArc) 1 else 0} ${f(n.arcStartX)},${f(n.arcStartY)}"
        is PathNode.RelativeArcTo -> "a${f(n.horizontalEllipseRadius)},${f(n.verticalEllipseRadius)} ${f(n.theta)} ${if (n.isMoreThanHalf) 1 else 0},${if (n.isPositiveArc) 1 else 0} ${f(n.arcStartDx)},${f(n.arcStartDy)}"
        PathNode.Close -> "Z"
    } }
    private fun paths(g: VectorGroup): List<String> = g.flatMap { when (it) { is VectorPath -> listOf(svg(it.pathData)); is VectorGroup -> paths(it); else -> emptyList() } }

    @Test fun dump() {
        val out = System.getenv("ICON_DUMP") ?: return
        val icons: Map<String, ImageVector> = linkedMapOf(
            "WALK" to Icons.AutoMirrored.Filled.DirectionsWalk, "RUN" to Icons.AutoMirrored.Filled.DirectionsRun,
            "BIKE" to Icons.AutoMirrored.Filled.DirectionsBike, "PEDAL_BIKE" to Icons.Filled.PedalBike, "HIKING" to Icons.Filled.Hiking,
            "POOL" to Icons.Filled.Pool, "ROWING" to Icons.Filled.Rowing, "FITNESS" to Icons.Filled.FitnessCenter,
            "GYMNASTICS" to Icons.Filled.SportsGymnastics, "YOGA" to Icons.Filled.SelfImprovement, "DANCE" to Icons.Filled.Nightlife,
            "MMA" to Icons.Filled.SportsMma, "MARTIAL_ARTS" to Icons.Filled.SportsMartialArts, "KABADDI" to Icons.Filled.SportsKabaddi,
            "TENNIS" to Icons.Filled.SportsTennis, "SOCCER" to Icons.Filled.SportsSoccer, "BASKETBALL" to Icons.Filled.SportsBasketball,
            "VOLLEYBALL" to Icons.Filled.SportsVolleyball, "HANDBALL" to Icons.Filled.SportsHandball, "FOOTBALL" to Icons.Filled.SportsFootball,
            "RUGBY" to Icons.Filled.SportsRugby, "BASEBALL" to Icons.Filled.SportsBaseball, "HOCKEY" to Icons.Filled.SportsHockey,
            "GOLF" to Icons.Filled.GolfCourse, "SKI" to Icons.Filled.DownhillSkiing, "SNOWBOARD" to Icons.Filled.Snowboarding,
            "ICE_SKATING" to Icons.Filled.IceSkating, "ROLLER_SKATING" to Icons.Filled.RollerSkating, "SURFING" to Icons.Filled.Surfing,
            "KITESURFING" to Icons.Filled.Kitesurfing, "TERRAIN" to Icons.Filled.Terrain,
        )
        File(out).writeText(icons.entries.joinToString("\n") { (k, v) -> k + "\t" + paths(v.root).joinToString("|") })
    }
}
