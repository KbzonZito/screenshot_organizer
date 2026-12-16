package dev.martinvergara.capturas.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.SentimentVerySatisfied
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Work
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.index.CustomCategory

/** Base categories. The stored key is the enum name, so never rename an entry. */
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
    ;

    val key: String get() = name
}

/** Icons offered for categories the user creates. Stored by name. */
enum class CategoryIcon(val icon: ImageVector) {
    Label(Icons.Outlined.Label),
    Shopping(Icons.Outlined.ShoppingBag),
    Food(Icons.Outlined.Restaurant),
    Travel(Icons.Outlined.Flight),
    Shipping(Icons.Outlined.LocalShipping),
    Bank(Icons.Outlined.AccountBalance),
    Work(Icons.Outlined.Work),
    Study(Icons.Outlined.School),
    Reading(Icons.Outlined.MenuBook),
    Music(Icons.Outlined.MusicNote),
    Games(Icons.Outlined.SportsEsports),
    Fitness(Icons.Outlined.FitnessCenter),
    Clothes(Icons.Outlined.Checkroom),
    Home(Icons.Outlined.Home),
    Pets(Icons.Outlined.Pets),
    Design(Icons.Outlined.Palette),
    Love(Icons.Outlined.Favorite),
}

/** Keys of categories as stored in the index: base ones by enum name, custom ones as `c:<id>`. */
object CategoryKey {
    fun custom(id: Long) = "c:$id"
    fun customId(key: String): Long? = key.removePrefix("c:").takeIf { key.startsWith("c:") }?.toLongOrNull()
    fun base(key: String?): Category? = key?.let { k -> Category.entries.firstOrNull { it.name == k } }
}

/** A category ready to show: base or custom. */
data class CategoryInfo(val key: String, val name: String, val icon: ImageVector, val base: Category?)

/** Every category, base first, then the user's. */
@Composable
fun allCategories(custom: List<CustomCategory>): List<CategoryInfo> =
    Category.entries.map { CategoryInfo(it.key, stringResource(it.label), it.icon, it) } +
        custom.map { c -> CategoryInfo(CategoryKey.custom(c.id), c.name, c.iconVector(), null) }

fun CustomCategory.iconVector(): ImageVector =
    CategoryIcon.entries.firstOrNull { it.name == icon }?.icon ?: Icons.Outlined.Label

@Composable
fun categoryInfo(key: String?, custom: List<CustomCategory>): CategoryInfo? {
    if (key == null) return null
    CategoryKey.base(key)?.let { return CategoryInfo(it.key, stringResource(it.label), it.icon, it) }
    val id = CategoryKey.customId(key) ?: return null
    return custom.firstOrNull { it.id == id }?.let { CategoryInfo(key, it.name, it.iconVector(), null) }
}
