package com.giuliohome.voltapagina.speech

/** L'inizio di un libro famoso in quella lingua, per sentire come legge la voce. */
fun openingLineIn(language: String): String = OpeningLines[language] ?: OpeningLines.getValue("en")

private val OpeningLines = mapOf(
    // Le avventure di Pinocchio, di Carlo Collodi.
    "it" to "C’era una volta un pezzo di legno.",
    // Moby-Dick, di Herman Melville.
    "en" to "Call me Ishmael.",
    // Du côté de chez Swann, di Marcel Proust.
    "fr" to "Longtemps, je me suis couché de bonne heure.",
    // Die Verwandlung, di Franz Kafka.
    "de" to "Als Gregor Samsa eines Morgens aus unruhigen Träumen erwachte.",
    // Don Quijote de la Mancha, di Miguel de Cervantes.
    "es" to "En un lugar de la Mancha, de cuyo nombre no quiero acordarme.",
    // Dom Casmurro, di Machado de Assis.
    "pt" to "Uma noite destas, vindo da cidade para o Engenho Novo.",
)
