package com.cucno.feature.voice

import org.junit.Test
import java.io.File

class HeardFileTest {
    /** Set CUCNO_HEARD to lines of "id, saved names, heard words" (tab separated) to see what putNamesBack makes of them, in "<file>.named". */
    @Test fun namesAFile() {
        val path = System.getenv("CUCNO_HEARD") ?: return
        File("$path.named").writeText(File(path).readLines().joinToString("\n") { line ->
            val (id, names, heard) = line.split('\t', limit = 3)
            "$id\t${putNamesBack(heard, names.split(','))}"
        })
    }

    /** Set CUCNO_BILLS to lines of dish names (tab separated) to get the forms listened for, in "<file>.forms". */
    @Test fun formsOfAFile() {
        val path = System.getenv("CUCNO_BILLS") ?: return
        File("$path.forms").writeText(File(path).readLines().joinToString("\n") { dishForms(it.split('\t')).joinToString("\t") })
    }

    /** Set CUCNO_DISHES to lines of "id, dishes split by |, first text, other texts..." (tab separated) to see what dishesIn makes of them, in "<file>.dishes". */
    @Test fun dishesOfAFile() {
        val path = System.getenv("CUCNO_DISHES") ?: return
        File("$path.dishes").writeText(File(path).readLines().joinToString("\n") { line ->
            val parts = line.split('\t')
            val heard = dishesIn(Speech(parts[2], parts.drop(3)), parts[1].split('|'))
            "${parts[0]}\t${heard.sure.entries.joinToString(",") { "${it.key}:${it.value}" }}\t${heard.maybe.joinToString(",")}\t${heard.everybody}"
        })
    }
}
