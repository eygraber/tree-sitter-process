package com.eygraber.treesitter.process.natives

import java.io.File

/**
 * Raises the dynamic precedence of some rules in the generated parser of the Kotlin grammar from 0 to 1.
 *
 * Words such as `public`, `companion`, and `by` can also be names, so some declarations have a second reading as an
 * expression. The parser takes the reading with the higher sum of dynamic precedences. The grammar gives none to these
 * rules, and the sums are then equal for some common declarations. The parse tables do not depend on the dynamic
 * precedence, so the result is the same as `prec.dynamic(1, …)` in the grammar.
 */
internal object KotlinGrammarPatch {
  private val rules = listOf("companion_object", "property_declaration", "property_delegate")

  private val reduction = Regex("""REDUCE\(sym_(${rules.joinToString("|")}), (\d+), (-?\d+), """)

  fun patch(parser: File, target: File) {
    val patched = mutableSetOf<String>()
    target.bufferedWriter().use { writer ->
      parser.forEachLine { line ->
        val patchedLine = reduction.replace(line) { match ->
          val (rule, childCount, precedence) = match.destructured
          check(precedence == "0") {
            "The Kotlin grammar gives $rule the dynamic precedence $precedence. Remove it from this patch."
          }
          patched += rule
          "REDUCE(sym_$rule, $childCount, 1, "
        }
        writer.append(patchedLine).append('\n')
      }
    }
    val missing = rules - patched
    check(missing.isEmpty()) { "The Kotlin grammar has no reduction for $missing" }
  }
}
