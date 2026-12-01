package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.i18n.Lang
import com.adamfoerster.mdhabits.core.i18n.Strings
import com.adamfoerster.mdhabits.core.i18n.stringsFor
import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Names of the 19 unread strings the refactor deletes; skipped only at depth 0 of [Strings]. */
internal val REMOVED = setOf(
    "add", "next", "finish", "name", "description", "title", "points", "cost", "giveName", "theme",
    "penalty", "redeem", "balance", "frequency", "comingSoon", "language", "systemDefault",
    "vaultFolder", "revWeekStartedTemplate",
)

/** Every String / List<String> leaf reachable from [root] by reflection, as plain values. */
private fun collectLeaves(root: Any, depth: Int = 0, out: MutableList<String> = mutableListOf()): List<String> {
    for (f in root.javaClass.declaredFields) {
        if (Modifier.isStatic(f.modifiers) || f.isSynthetic) continue
        f.isAccessible = true
        val v = f.get(root)
        when {
            v is String -> if (!(depth == 0 && f.name in REMOVED)) out += v
            v is List<*> && v.all { it is String } ->
                if (!(depth == 0 && f.name in REMOVED)) v.forEach { out += it as String }
            v != null && v.javaClass.name.startsWith("com.adamfoerster.mdhabits.core.i18n.") &&
                v.javaClass.simpleName.endsWith("Strings") -> collectLeaves(v, depth + 1, out)
        }
    }
    return out
}

class StringsCompletenessTest {
    private fun check(lang: Lang) {
        val s = stringsFor(lang)
        val reflected = collectLeaves(s).sorted()
        val flattened = flattenStrings(s).filterKeys { !it.startsWith("fn:") }.values.sorted()
        assertTrue(reflected.isNotEmpty(), "reflection found no leaves")
        assertEquals(flattened, reflected, "reachable leaves differ from the characterized set for $lang")
    }

    @Test fun every_reachable_english_leaf_is_characterized() = check(Lang.EN)
    @Test fun every_reachable_portuguese_leaf_is_characterized() = check(Lang.PT)
    @Test fun every_reachable_spanish_leaf_is_characterized() = check(Lang.ES)
}
