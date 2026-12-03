package io.karelisio.orbit.ui

import io.karelisio.orbit.data.api.CoupleInfo
import io.karelisio.orbit.data.api.SpaceInfo
import io.karelisio.orbit.data.prefs.SpaceStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AssigneeOptionsTest {
    private fun space(memberId: String, role: String, partnerId: String? = "her-partner") = SpaceInfo(
        memberId = memberId,
        role = role,
        couple = CoupleInfo(id = "c", name = "Nous", ownerId = "owner", partnerId = partnerId)
    )

    @Test
    fun `l'autre membre est le partenaire pour la titulaire et la titulaire pour le partenaire`() {
        assertEquals("her-partner", SpaceStore.partnerOf(space("owner", "owner"), "owner"))
        assertEquals("owner", SpaceStore.partnerOf(space("her-partner", "partner"), "her-partner"))
        assertNull(SpaceStore.partnerOf(null, "owner"))
        assertNull(SpaceStore.partnerOf(space("owner", "owner"), null))
    }

    @Test
    fun `options Ensemble, Moi et Partenaire des que l'espace connait l'autre membre`() {
        assertEquals(
            listOf("Ensemble" to null, "Moi" to "owner", "Partenaire" to "her-partner"),
            assigneeOptions("owner", SpaceStore.partnerOf(space("owner", "owner"), "owner"))
        )
        assertEquals(
            listOf("Ensemble" to null, "Moi" to "her-partner", "Partenaire" to "owner"),
            assigneeOptions("her-partner", SpaceStore.partnerOf(space("her-partner", "partner"), "her-partner"))
        )
    }

    @Test
    fun `sans partenaire dans l'espace, pas d'option mais une explication`() {
        val alone = space("owner", "owner", partnerId = null)
        val partnerId = SpaceStore.partnerOf(alone, "owner")
        assertEquals(listOf("Ensemble" to null, "Moi" to "owner"), assigneeOptions("owner", partnerId))
        assertNotNull(missingPartnerHint(alone))
        assertNull(missingPartnerHint(space("owner", "owner")))
        // Espace pas encore lu : rien à expliquer, il arrive avec la sync ou GET /me.
        assertNull(missingPartnerHint(null))
        assertEquals(listOf<Pair<String, String?>>("Ensemble" to null), assigneeOptions(null, null))
    }
}
