package dev.martinvergara.capturas.actions

/** The user's own format for Obsidian notes, with {{variables}}. Spanish names work too. */
object NoteTemplate {
    val VARIABLES = listOf("title", "created", "date", "app", "category", "note", "summary", "image", "links", "text")

    private val spanish = mapOf(
        "titulo" to "title", "título" to "title", "creada" to "created", "fecha" to "date", "categoria" to "category", "categoría" to "category",
        "nota" to "note", "resumen" to "summary", "imagen" to "image", "enlaces" to "links", "texto" to "text",
    )
    private val variable = Regex("""\{\{\s*([\p{L}]+)\s*\}\}""")

    val EXAMPLE = """
        ---
        created: {{created}}
        source: "{{app}}"
        category: "{{category}}"
        tags: [screenshot]
        ---
        # {{title}}

        {{image}}

        {{note}}

        {{links}}

        {{text}}
    """.trimIndent()

    fun render(template: String, values: Map<String, String>): String {
        val lines = template.lines().mapNotNull { line ->
            var filled = 0
            val names = variable.findAll(line).count()
            // Inside a frontmatter value, quotes would break the YAML
            val quoted = line.contains(Regex("""^\w+:\s*""""))
            val text = variable.replace(line) { m ->
                val name = m.groupValues[1].lowercase()
                val value = values[spanish[name] ?: name] ?: return@replace m.value.also { filled++ }
                if (value.isNotBlank()) filled++
                if (quoted) value.replace("\"", "'").replace("\n", " ") else value
            }
            // A line that was only for something this screenshot doesn't have
            if (names > 0 && filled == 0) null else text
        }
        return lines.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trimEnd() + "\n"
    }
}
