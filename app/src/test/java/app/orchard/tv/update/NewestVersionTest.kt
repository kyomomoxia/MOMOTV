package app.orchard.tv.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NewestVersionTest {
    @Test fun aStaleMirrorDoesNotHideARelease() = assertEquals("0.10.0", Updates.newestOf(listOf(true to "0.9.1", true to "0.10.0", true to "0.9.0")))
    @Test fun aStrangerCannotInventOne() = assertEquals("0.3.0", Updates.newestOf(listOf(false to "99.0", true to "0.3.0")))
    @Test fun aStrangerIsBetterThanNobody() = assertEquals("0.3.1", Updates.newestOf(listOf(false to "0.3.0", false to "0.3.1")))
    @Test fun nobody() = assertNull(Updates.newestOf(emptyList()))
}
