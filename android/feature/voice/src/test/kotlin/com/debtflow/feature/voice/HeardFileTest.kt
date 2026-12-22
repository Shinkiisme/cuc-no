package com.debtflow.feature.voice

import org.junit.Test
import java.io.File

class HeardFileTest {
    /** Set DEBTFLOW_HEARD to lines of "id, saved names, heard words" (tab separated) to see what putNamesBack makes of them, in "<file>.named". */
    @Test fun namesAFile() {
        val path = System.getenv("DEBTFLOW_HEARD") ?: return
        File("$path.named").writeText(File(path).readLines().joinToString("\n") { line ->
            val (id, names, heard) = line.split('\t', limit = 3)
            "$id\t${putNamesBack(heard, names.split(','))}"
        })
    }
}
