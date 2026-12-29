package uk.ccez.launcher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * The few icons the launcher's buttons use (Material's shapes, drawn
 * here so no icon library comes in). Each button says its name to
 * TalkBack; none shows a word.
 */
object LauncherIcons {
    private fun icon(name: String, path: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(pathData = addPathNodes(path), fill = SolidColor(Color.White))
            .build()

    val Back = icon("back", "M20,11H7.83l5.59,-5.59L12,4l-8,8 8,8 1.41,-1.41L7.83,13H20v-2z")
    val Speaker = icon("speaker", "M3 9h4l5-4v14l-5-4H3zM14 8.5a4 4 0 0 1 0 7v-2.4a2 2 0 0 0 0-2.2z" +
        "M16 4a9 9 0 0 1 0 16v-2.3a7 7 0 0 0 0-11.4z")
    val Calendar = icon(
        "calendar",
        "M6 2h2v2h8V2h2v2h1a3 3 0 0 1 3 3v12a3 3 0 0 1-3 3H5a3 3 0 0 1-3-3V7a3 3 0 0 1 3-3h1z" +
            "M5 6a1 1 0 0 0-1 1v2h16V7a1 1 0 0 0-1-1zM4 11v8a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-8zM7 13h4v4H7z",
    )
    val Close = icon(
        "close",
        "M19,6.41L17.59,5 12,10.59 6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 12,13.41 17.59,19 19,17.59 13.41,12z",
    )
    val Add = icon("add", "M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z")
    val Remove = icon("remove", "M19,13H5v-2h14v2z")
    val Sparkle = icon(
        "sparkle",
        "M9.5 3Q10.7 11.8 18 13Q10.7 14.2 9.5 23Q8.3 14.2 1 13Q8.3 11.8 9.5 3Z" +
            "M18.5 0Q19.1 4.4 23 5Q19.1 5.6 18.5 10Q17.9 5.6 14 5Q17.9 4.4 18.5 0Z",
    )
    val Check = icon("check", "M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z")
    val Mic = icon(
        "mic",
        "M9,5a3,3 0,0 1,6 0v6a3,3 0,0 1,-6 0zM5,11h2a5,5 0,0 0,10 0h2a7,7 0,0 1,-6 6.93V22H11v-4.07A7,7 0,0 1,5 11z",
    )
    val Send = icon("send", "M11,21V7.83L5.41,13.41 4,12 12,4 20,12 18.59,13.41 13,7.83V21Z")
    val Options = icon("options", "M12 3a2 2 0 1 0 .01 0ZM12 10a2 2 0 1 0 .01 0ZM12 17a2 2 0 1 0 .01 0Z")
    val Chat = icon(
        "chat",
        "M5 3H19Q22 3 22 6V15Q22 18 19 18H9L3 22V18Q2 17 2 15V6Q2 3 5 3Z" +
            "M5 5Q4 5 4 6V15Q4 16 5 16V18.3L8.4 16H19Q20 16 20 15V6Q20 5 19 5ZM7 8H17V10H7ZM7 12H14V14H7Z",
    )
    val Picture = icon(
        "picture",
        "M5 3H19Q22 3 22 6V18Q22 21 19 21H5Q2 21 2 18V6Q2 3 5 3ZM5 5Q4 5 4 6V18Q4 19 5 19H19Q20 19 20 18V6Q20 5 19 5ZM5 17L9 12L12 15L16 10L20 17ZM8 7a1.75 1.75 0 1 0 .01 0Z",
    )
    val Easy = icon(
        "easy",
        "M1,12.5l1.4,-1.4 3.7,3.7 8,-8 1.4,1.4 -9.4,9.4zM9,15.5l1.4,-1.4 0.7,0.7 10,-10 1.4,1.4 -11.4,11.4z",
    )
    val Sketchpad = icon(
        "sketchpad",
        "M3,17.25V21h3.75L17.81,9.94l-3.75,-3.75L3,17.25zM20.71,7.04c0.39,-0.39 0.39,-1.03 0,-1.42l-2.34,-2.33c-0.39,-0.39 -1.02,-0.39 -1.41,0l-1.83,1.83 3.75,3.75 1.83,-1.83z",
    )
    val Undo = icon(
        "undo",
        "M12.5,8c-2.65,0 -5.05,0.99 -6.9,2.6L2,7v9h9l-3.62,-3.62c1.39,-1.16 3.16,-1.88 5.12,-1.88 3.54,0 6.55,2.31 7.6,5.5l2.37,-0.78C21.08,11.03 17.15,8 12.5,8z",
    )
    val Copy = icon(
        "copy",
        "M16,1H4c-1.1,0 -2,0.9 -2,2v14h2V3h12V1zM19,5H8c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h11c1.1,0 2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2zM19,21H8V7h11v14z",
    )
    val Note = icon(
        "note",
        "M14,10H2v2h12v-2zM14,6H2v2h12V6zM18,14v-4h-2v4h-4v2h4v4h2v-4h4v-2h-4zM2,16h8v-2H2v2z",
    )
    val Delete = icon(
        "delete",
        "M6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6v12zM19,4h-3.5l-1,-1h-5l-1,1H5v2h14V4z",
    )
    val Refresh = icon(
        "refresh",
        "M17.65,6.35C16.2,4.9 14.21,4 12,4c-4.42,0 -7.99,3.58 -7.99,8s3.57,8 7.99,8c3.73,0 6.84,-2.55 7.73,-6h-2.08c-0.82,2.33 -3.04,4 -5.65,4 -3.31,0 -6,-2.69 -6,-6s2.69,-6 6,-6c1.66,0 3.14,0.69 4.22,1.78L13,11h7V4l-2.35,2.35z",
    )
    val Pin = icon(
        "pin",
        "M16,9V4h1c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1H7C6.45,2 6,2.45 6,3s0.45,1 1,1h1v5c0,1.66 -1.34,3 -3,3v2h5.97v7l1,1 1,-1v-7H19v-2c-1.66,0 -3,-1.34 -3,-3z",
    )
}

/** A 48 dp round button holding one icon; [name] is what TalkBack says. */
@Composable fun IconAction(
    icon: ImageVector,
    name: String,
    modifier: Modifier = Modifier,
    tint: Color = Palette.fg,
    onClick: (() -> Unit)?,
) {
    Box(
        modifier.size(48.dp).clip(CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics {
                contentDescription = name
                if (onClick != null) role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    }
}
