package de.mm20.launcher2.ui.launcher.search.command

import android.content.Context
import android.content.Intent
import android.net.Uri
import de.mm20.launcher2.ktx.tryStartActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** A named set of apps that Panes opens side by side. */
data class PanesRecipe(
    val id: String,
    val title: String,
    val packages: List<String>,
)

/**
 * Everything Search knows about Panes, the companion app that runs several apps in one window.
 *
 * The contract is deliberately small, and every part of it is optional on the Panes side:
 * - recipes are read from `content://dev.abhishek.panes.recipes/recipes`, one row per recipe
 *   with the columns `id`, `title` and `packages` (a JSON array or a comma-separated list);
 * - a recipe is started with [ActionMultiSearch] and the extras `preset`, `packages` and, if
 *   there is one, `query`;
 * - a single app or file is handed over with [ActionOpen] and the extra `packages`, or the file
 *   as the intent's data.
 *
 * A version of Panes that implements none of this still works: the built-in recipe is offered and
 * anything it cannot take opens Panes itself.
 */
object PanesBridge {
    const val PackageName = "dev.abhishek.panes"
    const val ActionMultiSearch = "dev.abhishek.panes.ACTION_MULTI_SEARCH"
    const val ActionOpen = "dev.abhishek.panes.ACTION_OPEN"

    private val RecipesUri: Uri = Uri.parse("content://dev.abhishek.panes.recipes/recipes")

    /** Works with any version of Panes, and is what the `p3` bang runs. */
    val AiCompare = PanesRecipe(
        id = "ai_compare",
        title = "Panes 3× AI",
        packages = listOf("com.google.android.apps.bard", "com.anthropic.claude", "com.openai.chatgpt"),
    )

    @Volatile
    private var cached: List<PanesRecipe>? = null

    fun isInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(PackageName, 0)
        true
    } catch (_: Exception) {
        false
    }

    /** The recipes Panes offers, or just [AiCompare] if it does not say. Empty without Panes. */
    suspend fun recipes(context: Context, refresh: Boolean = false): List<PanesRecipe> {
        if (!refresh) cached?.let { return it }
        return withContext(Dispatchers.IO) {
            val recipes = when {
                !isInstalled(context) -> emptyList()
                else -> (query(context) + AiCompare).distinctBy { it.id }
            }
            cached = recipes
            recipes
        }
    }

    private fun query(context: Context): List<PanesRecipe> {
        return try {
            context.contentResolver.query(RecipesUri, null, null, null, null)?.use { cursor ->
                val id = cursor.getColumnIndex("id")
                val title = cursor.getColumnIndex("title")
                val packages = cursor.getColumnIndex("packages")
                if (id < 0 || title < 0) return emptyList()
                buildList {
                    while (cursor.moveToNext() && size < MaxRecipes) {
                        val recipeId = cursor.getString(id)?.takeIf { it.isNotBlank() } ?: continue
                        val recipeTitle = cursor.getString(title)?.takeIf { it.isNotBlank() } ?: continue
                        add(
                            PanesRecipe(
                                id = recipeId,
                                title = recipeTitle,
                                packages = if (packages < 0) emptyList() else parsePackages(cursor.getString(packages)),
                            )
                        )
                    }
                }
            } ?: emptyList()
        } catch (_: Exception) {
            // No provider yet, or one that does not like the question.
            emptyList()
        }
    }

    internal fun parsePackages(raw: String?): List<String> {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return emptyList()
        if (text.startsWith("[")) {
            return try {
                val array = JSONArray(text)
                (0 until array.length()).mapNotNull { array.optString(it).takeIf { name -> name.isNotBlank() } }
            } catch (_: Exception) {
                emptyList()
            }
        }
        return text.split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** Starts [recipe], with [query] typed into every app if there is one. */
    fun launchRecipe(context: Context, recipe: PanesRecipe, query: String? = null): Boolean {
        val intent = Intent(ActionMultiSearch).apply {
            setPackage(PackageName)
            putExtra("preset", recipe.id)
            putStringArrayListExtra("packages", ArrayList(recipe.packages))
            if (!query.isNullOrBlank()) putExtra("query", query)
        }
        return start(context, intent) || openPanes(context)
    }

    fun openApp(context: Context, packageName: String): Boolean {
        val intent = Intent(ActionOpen).apply {
            setPackage(PackageName)
            putStringArrayListExtra("packages", arrayListOf(packageName))
        }
        return start(context, intent) || openPanes(context, packageName)
    }

    fun openFile(context: Context, uri: Uri, mimeType: String?): Boolean {
        val type = mimeType?.takeIf { it.isNotBlank() } ?: "*/*"
        val open = Intent(ActionOpen).apply {
            setPackage(PackageName)
            setDataAndType(uri, type)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val view = Intent(Intent.ACTION_VIEW).apply {
            setPackage(PackageName)
            setDataAndType(uri, type)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return start(context, open) || start(context, view) || openPanes(context)
    }

    private fun start(context: Context, intent: Intent): Boolean {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(context.packageManager) == null) return false
        return context.tryStartActivity(intent)
    }

    private fun openPanes(context: Context, packageName: String? = null): Boolean {
        val launch = context.packageManager.getLaunchIntentForPackage(PackageName) ?: return false
        if (packageName != null) launch.putStringArrayListExtra("packages", arrayListOf(packageName))
        return context.tryStartActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private const val MaxRecipes = 24
}
