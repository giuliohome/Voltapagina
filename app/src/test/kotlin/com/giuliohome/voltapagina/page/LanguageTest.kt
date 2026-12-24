package com.giuliohome.voltapagina.page

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LanguageTest {

    @Test
    fun `la lingua si riconosce da poche righe`() {
        val books = mapOf(
            "it" to "Non era un legno di lusso, ma un semplice pezzo da catasta, di quelli che d'inverno si mettono nelle stufe e nei " +
                "caminetti per accendere il fuoco e per riscaldare le stanze.",
            "en" to "Alice was beginning to get very tired of sitting by her sister on the bank, and of having nothing to do.",
            "fr" to "Nous étions à l'étude, quand le Proviseur entra, suivi d'un nouveau habillé en bourgeois et d'un garçon de " +
                "classe qui portait un grand pupitre. Ceux qui dormaient se réveillèrent.",
            "de" to "Als Gregor Samsa eines Morgens aus unruhigen Träumen erwachte, fand er sich in seinem Bett zu einem ungeheueren " +
                "Ungeziefer verwandelt.",
            "es" to "En un lugar de la Mancha, de cuyo nombre no quiero acordarme, no ha mucho tiempo que vivía un hidalgo de los de " +
                "lanza en astillero, adarga antigua, rocín flaco y galgo corredor.",
            "pt" to "Uma noite destas, vindo da cidade para o Engenho Novo, encontrei no trem da Central um rapaz aqui do bairro, que eu " +
                "conheço de vista e de chapéu.",
        )

        for ((language, text) in books) assertEquals(language, languageOf(text))
    }

    /** «A» c'è anche in inglese e in portoghese. */
    @Test
    fun `una pagina piena di «a» si riconosce lo stesso`() {
        val italian = "Quel ramo del lago di Como, che volge a mezzogiorno, tra due catene non interrotte di monti, tutto a seni e a " +
            "golfi, a seconda dello sporgere e del rientrare di quelli, vien, quasi a un tratto, a ristringersi."
        val spanish = "dijo a su escudero: —La ventura va guiando nuestras cosas mejor de lo que acertáramos a desear; porque ves allí, " +
            "amigo Sancho Panza, donde se descubren treinta, o pocos más, desaforados gigantes, con quien pienso hacer batalla y " +
            "quitarles a todos las vidas."

        assertEquals("it", languageOf(italian))
        assertEquals("es", languageOf(spanish))
    }

    @Test
    fun `poche battute in italiano non passano per portoghese`() =
        assertNotEquals("pt", languageOf("– Vieni? – No. – Perché no? – Perché piove. – E allora? – Allora resto a casa."))

    @Test
    fun `un titolo non basta`() = assertNull(languageOf("Il lago e i suoi monti"))

    @Test
    fun `una lingua che l'app non conosce non si scambia per un'altra`() = assertNull(
        languageOf(
            "Ik ben makelaar in koffie, en woon op de Lauriergracht. Het is mijn gewoonte niet, romans te schrijven, of zulke dingen, " +
                "en het heeft dan ook lang geduurd, voor ik er toe overging een paar riem papier extra te bestellen.",
        ),
    )
}
