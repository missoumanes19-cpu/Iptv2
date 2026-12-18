package com.anes.tv

import com.anes.tv.data.CategoryLanguage
import com.anes.tv.data.CategoryOrganizer
import com.anes.tv.data.CategoryPrefs
import com.anes.tv.data.Channel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryOrganizerTest {
    private fun ch(id: String, group: String) = Channel(id, "Ch $id", group, "", "http://h/$id")

    @Test fun detectsLanguageFromPackageName() {
        assertEquals("ar", CategoryLanguage.detect("باقة الجزائر الأولى"))
        assertEquals("ar", CategoryLanguage.detect("DZ | Algerie"))
        assertEquals("ar", CategoryLanguage.detect("ARABIC | beIN Sports"))
        assertEquals("fr", CategoryLanguage.detect("FR | Canal+ Cinéma"))
        assertEquals("fr", CategoryLanguage.detect("قنوات فرنسية"))
        assertEquals("fr", CategoryLanguage.detect("France Sport"))
        assertEquals("en", CategoryLanguage.detect("UK Entertainment"))
        assertEquals("en", CategoryLanguage.detect("English Movies"))
        assertNull(CategoryLanguage.detect("Sports"))
    }

    @Test fun appLanguagePackagesComeFirstAndServerOrderIsKeptInsideEachPart() {
        val names = listOf("Sports", "FR | Cinema", "AR | News", "UK Kids", "FR | News", "AR | Kids")
        val ar = CategoryOrganizer.orderedNames(names, CategoryPrefs(), "ar")
        assertEquals(listOf("AR | News", "AR | Kids", "Sports", "FR | Cinema", "UK Kids", "FR | News"), ar)
        val fr = CategoryOrganizer.orderedNames(names, CategoryPrefs(), "fr")
        assertEquals(listOf("FR | Cinema", "FR | News", "Sports", "AR | News", "UK Kids", "AR | Kids"), fr)
    }

    @Test fun languageFirstCanBeTurnedOff() {
        val names = listOf("Sports", "AR | News")
        assertEquals(names, CategoryOrganizer.orderedNames(names, CategoryPrefs(languageFirst = false), "ar"))
    }

    @Test fun pinnedPackageBeatsLanguageAndNewestPinIsFirst() {
        val names = listOf("AR | News", "Algérie 1", "FR | Cinema", "Sports")
        var p = CategoryOrganizer.pinTop(CategoryPrefs(), "Sports")
        p = CategoryOrganizer.pinTop(p, "Algérie 1")
        assertEquals(listOf("Algérie 1", "Sports", "AR | News", "FR | Cinema"), CategoryOrganizer.orderedNames(names, p, "ar"))
    }

    @Test fun hiddenPackagesDisappearAndPinnedNamesNoLongerPresentAreIgnored() {
        val p = CategoryPrefs(order = listOf("Gone", "B"), hidden = setOf("A"))
        assertEquals(listOf("B", "C"), CategoryOrganizer.orderedNames(listOf("A", "B", "C"), p, "en"))
    }

    @Test fun moveFreezesTheVisibleOrder() {
        val visible = listOf("A", "B", "C")
        val p = CategoryOrganizer.move(CategoryPrefs(), visible, "C", -1)
        assertEquals(listOf("A", "C", "B"), p.order)
        assertEquals(p, CategoryOrganizer.move(p, p.order, "A", -1)) // already first: nothing changes
    }

    @Test fun itemEditsHideMoveAndHidePackages() {
        val items = listOf(ch("1", "News"), ch("2", "News"), ch("3", "Sports"), ch("4", "Kids"))
        var p = CategoryOrganizer.hideItem(CategoryPrefs(), items[0].favKey, true)
        p = CategoryOrganizer.moveItem(p, items[2].favKey, "Sports", "الجزائر")
        p = CategoryOrganizer.setHidden(p, "Kids", true)
        val out = CategoryOrganizer.applyItemEdits(items, p)
        assertEquals(listOf("2", "3"), out.map { it.id })
        assertEquals(listOf("News", "الجزائر"), out.map { it.group })
        // moving back to the original package clears the move
        val back = CategoryOrganizer.moveItem(p, items[2].favKey, "Sports", "Sports")
        assertTrue(back.movedItems.isEmpty())
    }

    @Test fun renameKeepsTheOriginalIdAndShowsTheNewLabel() {
        val p = CategoryOrganizer.rename(CategoryPrefs(), "DZ", "الجزائر")
        assertEquals("الجزائر", CategoryOrganizer.label("DZ", p))
        assertEquals("Sports", CategoryOrganizer.label("Sports", p))
        assertTrue(CategoryOrganizer.rename(p, "DZ", "DZ").renamed.isEmpty())
    }

    @Test fun prefsSurviveJsonRoundTripAndBadJsonGivesDefaults() {
        val p = CategoryPrefs(
            order = listOf("A", "B"), hidden = setOf("H"), renamed = mapOf("A" to "أ"),
            hiddenItems = setOf("http://h/1"), movedItems = mapOf("http://h/2" to "New"), languageFirst = false,
        )
        assertEquals(p, CategoryPrefs.fromJson(p.toJson()))
        assertTrue(CategoryPrefs.fromJson("not json").isDefault)
        assertTrue(CategoryPrefs.fromJson(null).isDefault)
        assertFalse(CategoryPrefs.fromJson("{}").let { !it.languageFirst })
    }
}
