package com.unshoo.pixelmusic.data.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadIdentityTest {
    private val root = "/storage/emulated/10"
    private val provider = "content://com.android.externalstorage.documents"

    @Test fun treeAndFileUriResolveToSamePhysicalPath() {
        val path = "$root/Music/Björk + A.mp3"
        val tree = "$provider/tree/primary%3AMusic/document/primary%3AMusic%2FBj%C3%B6rk%20+%20A.mp3"
        assertEquals(path, downloadIdentity(tree, root))
        assertEquals(path, downloadIdentity("file://$root/Music/Bj%C3%B6rk%20+%20A.mp3", root))
        assertEquals(path, downloadIdentity(path, root))
    }

    @Test fun removableVolumeStaysSeparate() {
        assertEquals("/storage/CAFE-1234/Music/A", downloadIdentity("$provider/document/CAFE-1234%3AMusic%2FA", root))
    }

    @Test fun unknownProviderAndUnsafePathsAreNeverGuessed() {
        for (uri in listOf("content://media/external/audio/media/7", "$provider/document/primary%3A..%2FA")) {
            assertEquals(uri, downloadIdentity(uri, root))
        }
        assertNull(downloadIdentity("https://example.org/song", root))
        assertNull(downloadIdentity("", root))
    }
}
