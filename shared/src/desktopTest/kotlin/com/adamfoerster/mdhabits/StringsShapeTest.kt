package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.i18n.Strings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Max primary-constructor params (a data class fails at runtime past ~245). */
private const val MAX_PARAMS = 60

private fun groupClasses(): List<Class<*>> {
    val seen = linkedSetOf<Class<*>>()
    fun walk(c: Class<*>) {
        if (!seen.add(c)) return
        for (f in c.declaredFields) {
            val t = f.type
            if (t.name.startsWith("com.adamfoerster.mdhabits.core.i18n.") && t.simpleName.endsWith("Strings")) walk(t)
        }
    }
    walk(Strings::class.java)
    return seen.toList()
}

class StringsShapeTest {
    @Test fun constructorsAreSmall() {
        val classes = groupClasses()
        assertTrue(classes.isNotEmpty())
        for (c in classes) {
            val max = c.declaredConstructors.maxOf { it.parameterCount }
            // Kotlin adds a synthetic (..., int mask, DefaultConstructorMarker) overload only with defaults; none here.
            assertTrue(max <= MAX_PARAMS, "${c.simpleName} has $max constructor params")
        }
    }

    @Test fun deadStringsRemoved() {
        val removed = REMOVED
        val topLevel = Strings::class.java.declaredFields.map { it.name }.toSet()
        assertEquals(emptySet(), removed.intersect(topLevel), "dead fields still on Strings")
        for (c in groupClasses()) {
            val methods = c.declaredMethods.map { it.name }
            assertTrue(methods.none { it == "revWeekStarted" }, "revWeekStarted still on ${c.simpleName}")
        }
    }
}
