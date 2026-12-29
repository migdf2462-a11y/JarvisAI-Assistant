package com.myjarvis.assistant

import com.myjarvis.assistant.core.CommandEngine
import com.myjarvis.assistant.data.AssistantLanguage
import com.myjarvis.assistant.data.ParsedCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandEngineTest {

    @Test
    fun testOpenAppsEnglishAndHinglish() {
        assertEquals(ParsedCommand.OpenApp("youtube"), CommandEngine.parse("Hey Jarvis open YouTube"))
        assertEquals(ParsedCommand.OpenApp("whatsapp"), CommandEngine.parse("whatsapp kholo"))
        assertEquals(ParsedCommand.OpenApp("camera"), CommandEngine.parse("camera open karo"))
    }

    @Test
    fun testDevanagariHindiVoskCommands() {
        assertEquals(ParsedCommand.OpenApp("youtube"), CommandEngine.parse("यूट्यूब खोलो"))
        assertEquals(ParsedCommand.OpenApp("whatsapp"), CommandEngine.parse("हे जार्विस व्हाट्सएप खोलो"))
        assertEquals(ParsedCommand.Flashlight(true), CommandEngine.parse("टॉर्च चालू करो"))
        assertEquals(ParsedCommand.Flashlight(false), CommandEngine.parse("फ्लैशलाइट बंद करो"))
        assertEquals(ParsedCommand.Volume("up"), CommandEngine.parse("आवाज बढ़ाओ"))
        assertEquals(ParsedCommand.AccessibilityAction("screenshot"), CommandEngine.parse("स्क्रीनशॉट लो"))
        assertEquals(ParsedCommand.BatteryStatus, CommandEngine.parse("बैटरी कितनी है"))
        assertEquals(ParsedCommand.TimeAndDate, CommandEngine.parse("समय क्या हुआ है"))
        assertTrue(CommandEngine.parse("कैसी हो", language = AssistantLanguage.HINDI) is ParsedCommand.LocalReply)
    }

    @Test
    fun testFlashlightControls() {
        assertEquals(ParsedCommand.Flashlight(true), CommandEngine.parse("flashlight on karo"))
        assertEquals(ParsedCommand.Flashlight(false), CommandEngine.parse("torch band karo"))
    }

    @Test
    fun testVolumeControls() {
        assertEquals(ParsedCommand.Volume("set", 70), CommandEngine.parse("set volume 70%"))
        assertEquals(ParsedCommand.Volume("mute"), CommandEngine.parse("volume mute"))
        assertEquals(ParsedCommand.Volume("up"), CommandEngine.parse("awaz badha do"))
        assertEquals(ParsedCommand.Volume("down"), CommandEngine.parse("volume kam karo"))
    }

    @Test
    fun testAccessibilityActions() {
        assertEquals(ParsedCommand.AccessibilityAction("screenshot"), CommandEngine.parse("take screenshot"))
        assertEquals(ParsedCommand.AccessibilityAction("lock_screen"), CommandEngine.parse("phone lock karo"))
        assertEquals(ParsedCommand.AccessibilityAction("scroll_down"), CommandEngine.parse("scroll down"))
        assertEquals(ParsedCommand.AccessibilityAction("home"), CommandEngine.parse("go home"))
        assertEquals(ParsedCommand.AccessibilityAction("tap_text", "send"), CommandEngine.parse("tap send"))
    }

    @Test
    fun testTimerAndAlarm() {
        assertEquals(ParsedCommand.SetTimer(300, "Jarvis Timer"), CommandEngine.parse("set timer 5 minutes"))
        assertEquals(ParsedCommand.SetAlarm(6, 30, "Jarvis Alarm"), CommandEngine.parse("set alarm 6:30 am"))
        assertEquals(ParsedCommand.SetAlarm(19, 0, "Jarvis Alarm"), CommandEngine.parse("alarm 7 pm"))
    }

    @Test
    fun testReminderAndNote() {
        assertEquals(
            ParsedCommand.CreateReminder("drink water", 15),
            CommandEngine.parse("remind me in 15 minutes to drink water")
        )
        assertEquals(
            ParsedCommand.CreateNote("buy milk tomorrow"),
            CommandEngine.parse("note buy milk tomorrow")
        )
    }

    @Test
    fun testWhatsAppAndCall() {
        assertEquals(
            ParsedCommand.SendWhatsApp("Rahul", "hello bhai"),
            CommandEngine.parse("whatsapp Rahul saying hello bhai")
        )
        assertEquals(ParsedCommand.Call("mom"), CommandEngine.parse("mom ko call karo"))
    }

    @Test
    fun testSearchAndStatus() {
        assertEquals(ParsedCommand.SearchYouTube("lo-fi beats"), CommandEngine.parse("play lo-fi beats on youtube"))
        assertEquals(ParsedCommand.SearchWeb("weather delhi"), CommandEngine.parse("search google for weather delhi"))
        assertEquals(ParsedCommand.BatteryStatus, CommandEngine.parse("battery kitni hai"))
        assertEquals(ParsedCommand.TimeAndDate, CommandEngine.parse("time kya hua hai"))
        assertTrue(CommandEngine.parse("kaise ho", language = AssistantLanguage.HINGLISH) is ParsedCommand.LocalReply)
        assertTrue(CommandEngine.parse("explain quantum physics") is ParsedCommand.Unknown)
    }
}
