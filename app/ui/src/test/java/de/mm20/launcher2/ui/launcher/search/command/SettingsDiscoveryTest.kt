package de.mm20.launcher2.ui.launcher.search.command

import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import de.mm20.launcher2.ui.launcher.search.rank.RankCandidate
import de.mm20.launcher2.ui.launcher.search.rank.SearchRanker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsDiscoveryTest {

    @Test
    fun `scale finds all three animation scales and does not match VPN via tailscale`() {
        val candidates = listOf(
            RankCandidate(
                id = "setting:vpn",
                kind = ResultKind.Setting,
                label = "VPN",
                keywords = listOf("vpn", "tailscale", "wireguard", "tunnel"),
            ),
            RankCandidate(
                id = "setting:window_animation_scale",
                kind = ResultKind.Setting,
                label = "Window Animation Scale",
                keywords = listOf("window animation", "animation scale", "scale"),
            ),
            RankCandidate(
                id = "setting:transition_animation_scale",
                kind = ResultKind.Setting,
                label = "Transition Animation Scale",
                keywords = listOf("transition animation", "transition scale", "scale"),
            ),
            RankCandidate(
                id = "setting:animator_duration_scale",
                kind = ResultKind.Setting,
                label = "Animator Duration Scale",
                keywords = listOf("animator duration", "animator scale", "scale"),
            ),
        )

        val scaleHits = SearchRanker.rank("scale", candidates).hits.map { it.candidate.label }
        assertTrue("Window Animation Scale" in scaleHits)
        assertTrue("Transition Animation Scale" in scaleHits)
        assertTrue("Animator Duration Scale" in scaleHits)
        assertFalse("VPN must not match 'scale' via 'tailscale'", "VPN" in scaleHits)

        val tailscaleHits = SearchRanker.rank("tailscale", candidates).hits.map { it.candidate.label }
        assertEquals(listOf("VPN"), tailscaleHits)
    }

    @Test
    fun `isUsableSettingTitle and cleanSummary reject format templates and junk`() {
        assertTrue(SettingsDiscovery.isUsableSettingTitle("Transition animation scale", "Settings", "com.android.settings"))
        assertFalse(SettingsDiscovery.isUsableSettingTitle("Settings", "Settings", "com.android.settings"))
        assertFalse(SettingsDiscovery.isUsableSettingTitle("Use %1\$s now", "Settings", "com.android.settings"))
        assertFalse(SettingsDiscovery.isUsableSettingTitle("placeholder", "Settings", "com.android.settings"))
        assertFalse(SettingsDiscovery.isUsableSettingTitle("1234", "Settings", "com.android.settings"))

        assertEquals("Control animation speed", SettingsDiscovery.cleanSummary("Control\n  animation speed"))
        assertNull(SettingsDiscovery.cleanSummary("Currently %s"))
        assertNull(SettingsDiscovery.cleanSummary("ok"))
    }

    @Test
    fun `extractKeywords splits comma-separated OEM keywords cleanly`() {
        val keywords = SettingsDiscovery.extractKeywords("refresh rate, hz, smooth, %1\$s, 120hz")
        assertEquals(listOf("refresh rate", "hz", "smooth", "120hz"), keywords)
    }

    @Test
    fun `filterCandidates narrows large index quickly while preserving typo probes`() {
        val entries = SystemSettingsIndex.entries
        val blobs = entries.map { it to SystemSettingsIndex.buildSearchBlob(it) }

        val scale = SystemSettingsIndex.filterCandidates(blobs, "scale").map { it.id }
        assertTrue("window_animation_scale" in scale)
        assertTrue("transition_animation_scale" in scale)
        assertTrue("animator_duration_scale" in scale)

        // Typo query ("blutooth") still passes through via 3-char probe so ranker can catch it.
        val typo = SystemSettingsIndex.filterCandidates(blobs, "blutooth").map { it.id }
        assertTrue("bluetooth" in typo)
    }
}
