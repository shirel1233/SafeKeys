package app.safekeys.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fake screen: 1000 x 2000. Toolbar band = top 14% (280px). Input field at y=1850.
 * RTL (Hebrew): incoming bubbles hug the RIGHT edge, outgoing the LEFT.
 */
class ChatScreenParserTest {

    private val w = 1000
    private val h = 2000

    private val title = ScreenNode("דני", left = 600, top = 100, right = 900, bottom = 180)
    private val input = ScreenNode("", left = 20, top = 1850, right = 980, bottom = 1950, editable = true)

    private fun incomingRtl(text: String, top: Int) = ScreenNode(text, 300, top, 980, top + 80)
    private fun outgoingRtl(text: String, top: Int) = ScreenNode(text, 20, top, 600, top + 80)

    private fun snap(vararg nodes: ScreenNode, rtl: Boolean = true) =
        ScreenSnapshot("com.whatsapp", w, h, rtl, listOf(title, input) + nodes)

    private fun texts(s: ScreenSnapshot) = ChatScreenParser.parse(s)!!.messages.map { it.text }

    @Test fun notAChatScreen_withoutInputField() {
        val s = ScreenSnapshot("com.whatsapp", w, h, true, listOf(title, incomingRtl("היי", 500)))
        assertNull(ChatScreenParser.parse(s))
    }

    @Test fun notAChatScreen_withoutTitle() {
        val s = ScreenSnapshot("com.whatsapp", w, h, true, listOf(input, incomingRtl("היי", 500)))
        assertNull(ChatScreenParser.parse(s))
    }

    @Test fun findsTitle() =
        assertEquals("דני", ChatScreenParser.parse(snap())!!.title)

    @Test fun rtl_incomingKept_outgoingSkipped() =
        assertEquals(listOf("אתה אידיוט"), texts(snap(incomingRtl("אתה אידיוט", 500), outgoingRtl("סתם", 700))))

    @Test fun ltr_sidesAreMirrored() {
        val incoming = ScreenNode("you idiot", 20, 500, 700, 580)
        val outgoing = ScreenNode("whatever", 400, 700, 980, 780)
        assertEquals(listOf("you idiot"), texts(snap(incoming, outgoing, rtl = false)))
    }

    @Test fun centeredSystemTextSkipped() =
        assertEquals(emptyList<String>(), texts(snap(ScreenNode("ההודעות מוצפנות", 200, 400, 800, 460))))

    @Test fun timesAndDateLabelsSkipped() {
        val s = snap(
            incomingRtl("12:30", 500),
            incomingRtl("היום", 600),
            incomingRtl("3 הודעות שלא נקראו", 700),
            incomingRtl("9:05 PM", 800),
            incomingRtl("הודעה אמיתית", 900),
        )
        assertEquals(listOf("הודעה אמיתית"), texts(s))
    }

    @Test fun passwordNeverRead() {
        val pw = ScreenNode("", 300, 500, 980, 580, password = true)
        assertEquals(emptyList<String>(), texts(snap(pw)))
    }

    @Test fun inputAreaAndBelowSkipped() =
        assertEquals(emptyList<String>(), texts(snap(incomingRtl("טקסט בשורת ההקלדה", 1860))))

    @Test fun toolbarTextIsNotAMessage() =
        assertEquals(emptyList<String>(), texts(snap(ScreenNode("מחובר/ת", 600, 190, 900, 250))))

    @Test fun messagesOrderedTopToBottom() =
        assertEquals(
            listOf("ראשון", "שני"),
            texts(snap(incomingRtl("שני", 900), incomingRtl("ראשון", 500))),
        )

    @Test fun whatsapp_onlyMessageViews_andTickMeansOutgoing() {
        val waTitle = ScreenNode("קבוצת כיתה", 500, 100, 900, 180, viewId = "com.whatsapp:id/conversation_contact_name")
        val incoming = ScreenNode("אתה לוזר", 300, 500, 980, 580, viewId = "com.whatsapp:id/message_text")
        // An outgoing bubble that happens to sit on the incoming side: the tick decides.
        val outgoing = ScreenNode("אתה לוזר בעצמך", 300, 700, 980, 780,
            viewId = "com.whatsapp:id/message_text", outgoingMarker = true)
        val senderName = ScreenNode("רוני", 600, 450, 980, 490, viewId = "com.whatsapp:id/name_in_group_tv")
        val s = ScreenSnapshot("com.whatsapp", w, h, true, listOf(waTitle, input, incoming, outgoing, senderName))

        val chat = ChatScreenParser.parse(s)
        assertNotNull(chat)
        assertEquals("קבוצת כיתה", chat!!.title)
        assertEquals(listOf("אתה לוזר"), chat.messages.map { it.text })
    }

    @Test fun identicalMessagesGetDifferentFingerprints() {
        val m = ChatScreenParser.parse(snap(incomingRtl("טיפש", 500), incomingRtl("טיפש", 700)))!!.messages
        assertEquals(2, m.size)
        assertNotEquals(m[0].fingerprint, m[1].fingerprint)
    }

    @Test fun fingerprintStableWhenScrolled() {
        val a = ChatScreenParser.parse(snap(incomingRtl("שלום", 500)))!!.messages.single()
        val b = ChatScreenParser.parse(snap(incomingRtl("שלום", 300)))!!.messages.single()
        assertEquals(a.fingerprint, b.fingerprint)
    }

    @Test fun shortTextSkipped() =
        assertTrue(texts(snap(incomingRtl("א", 500))).isEmpty())
}
