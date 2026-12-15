package dev.martinvergara.capturas.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.SentimentVerySatisfied
import androidx.compose.ui.graphics.vector.ImageVector
import dev.martinvergara.capturas.R

/** Base categories. The stored name is the enum name, so never rename an entry (phase 3 adds custom ones). */
enum class Category(val label: Int, val icon: ImageVector) {
    Receipt(R.string.category_receipt, Icons.Outlined.ReceiptLong),
    Code(R.string.category_code, Icons.Outlined.Code),
    Chat(R.string.category_chat, Icons.Outlined.ChatBubbleOutline),
    Place(R.string.category_place, Icons.Outlined.Place),
    Meme(R.string.category_meme, Icons.Outlined.SentimentVerySatisfied),
    Web(R.string.category_web, Icons.Outlined.Language),
    Event(R.string.category_event, Icons.Outlined.Event),
    Document(R.string.category_document, Icons.Outlined.Description),
    Other(R.string.category_other, Icons.Outlined.MoreHoriz),
}
