package com.vgl.draw.animation.feature.export

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.TransactionTooLargeException
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class GalleryIntentsTest {
    /** Records what is started; [error] is thrown by the first start. */
    private class Starts(var error: RuntimeException? = null) :
        ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {
        val intents = mutableListOf<Intent>()

        override fun startActivity(intent: Intent) {
            error?.let {
                error = null
                throw it
            }
            intents += intent
        }
    }

    private val starts = Starts()

    /** What the share sheet was given. */
    private fun shared(): Intent {
        val chooser = starts.intents.single()
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        return IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)!!
    }

    private fun Intent.clips(): List<Uri> = clipData!!.let { clip -> List(clip.itemCount) { clip.getItemAt(it).uri } }

    private fun Intent.givesRead() = flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0

    @Test
    fun share_one() {
        val export = savedExport()
        assertEquals(OpenResult.OPENED, starts.shareExport(export))
        val intent = shared()
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("video/mp4", intent.type)
        assertEquals(
            export.uris.single(),
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java),
        )
        assertEquals(export.uris, intent.clips())
        assertTrue(intent.givesRead())
    }

    @Test
    fun share_many() {
        for (count in listOf(3, 500)) {
            starts.intents.clear()
            val export = savedExport(count = count, mimeType = "image/png")
            assertEquals(OpenResult.OPENED, starts.shareExport(export))
            val intent = shared()
            assertEquals(Intent.ACTION_SEND_MULTIPLE, intent.action)
            assertEquals("image/png", intent.type)
            assertEquals(
                export.uris,
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)!!.toList(),
            )
            assertEquals(export.uris, intent.clips())
            assertTrue(intent.givesRead())
        }
    }

    @Test
    fun share_tooMany_opensFirst() {
        val many = savedExport(count = 501, mimeType = "image/png")
        assertEquals(OpenResult.OPENED, starts.shareExport(many))
        assertEquals(Intent.ACTION_VIEW, starts.intents.single().action)
        assertEquals(many.uris.first(), starts.intents.single().data)

        // Fewer, but the system is busy.
        starts.intents.clear()
        starts.error = RuntimeException("Failure from system", TransactionTooLargeException())
        assertEquals(OpenResult.OPENED, starts.shareExport(savedExport(count = 3, mimeType = "image/png")))
        assertEquals(Intent.ACTION_VIEW, starts.intents.single().action)

        // Another error is a bug, not hidden.
        starts.error = IllegalStateException("bug")
        assertThrows(IllegalStateException::class.java) { starts.shareExport(savedExport()) }
    }

    @Test
    fun open_first() {
        val export = savedExport(count = 3, mimeType = "image/png")
        assertEquals(OpenResult.OPENED, starts.openInGallery(export))
        val intent = starts.intents.single()
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(export.uris.first(), intent.data)
        assertEquals("image/png", intent.type)
        assertTrue(intent.givesRead())
    }

    /** Installs an app that says it is a gallery. */
    private fun installGallery(name: String) {
        val filter = IntentFilter(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_GALLERY)
            addCategory(Intent.CATEGORY_DEFAULT)
        }
        val component = ComponentName(name, "$name.Home")
        shadowOf(ApplicationProvider.getApplicationContext<Application>().packageManager).run {
            addActivityIfNotPresent(component)
            addIntentFilterForActivity(component, filter)
        }
    }

    /** Some phones open a video in their music player when no app is named (Xiaomi). */
    @Test
    fun open_galleryAppFirst() {
        installGallery("com.gallery.one")
        assertEquals(OpenResult.OPENED, starts.openInGallery(savedExport()))
        val intent = starts.intents.single()
        assertEquals("com.gallery.one", intent.`package`)
        assertEquals("video/mp4", intent.type)
        assertTrue(intent.givesRead())
    }

    /** A gallery that does not open this kind of file: the next one, then any app. */
    @Test
    fun open_galleryRefuses_nextThenAnyApp() {
        installGallery("com.gallery.one")
        installGallery("com.gallery.two")
        starts.error = ActivityNotFoundException()
        assertEquals(OpenResult.OPENED, starts.openInGallery(savedExport()))
        assertEquals("com.gallery.two", starts.intents.single().`package`)

        starts.intents.clear()
        val tried = mutableListOf<String?>()
        val refusing = object : ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {
            override fun startActivity(intent: Intent) {
                tried += intent.`package`
                if (intent.`package` != null) throw ActivityNotFoundException()
            }
        }
        assertEquals(OpenResult.OPENED, refusing.openInGallery(savedExport()))
        assertEquals(listOf("com.gallery.one", "com.gallery.two", null), tried)

        // Refused for a reason of its own: not told as a file that is gone.
        starts.intents.clear()
        starts.error = SecurityException("not exported")
        assertEquals(OpenResult.OPENED, starts.openInGallery(savedExport()))
        assertEquals("com.gallery.two", starts.intents.single().`package`)
    }

    /** The gallery the user has chosen on the phone comes before the others. */
    @Test
    fun open_defaultGalleryFirst() {
        installGallery("com.gallery.one")
        installGallery("com.gallery.two")
        val filter = IntentFilter(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_GALLERY)
            addCategory(Intent.CATEGORY_DEFAULT)
        }
        val two = ComponentName("com.gallery.two", "com.gallery.two.Home")
        @Suppress("DEPRECATION") // The only way to have a default app in a test.
        starts.packageManager.addPreferredActivity(filter, IntentFilter.MATCH_CATEGORY_EMPTY, arrayOf(two), two)
        assertEquals(OpenResult.OPENED, starts.openInGallery(savedExport()))
        assertEquals("com.gallery.two", starts.intents.single().`package`)
    }

    @Test
    fun open_noApp() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(application).checkActivities(true)
        val context = object : ContextWrapper(application) {
            override fun startActivity(intent: Intent) =
                super.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        assertEquals(OpenResult.NO_APP, context.openInGallery(savedExport()))
    }

    /** The system gives no permission for a file that is not in the gallery any more. */
    @Test
    fun deletedFile_gone() {
        val export = savedExport(count = 3, mimeType = "image/png")
        starts.error = SecurityException("UID 1 does not have permission to content://media/1")
        assertEquals(OpenResult.FILE_GONE, starts.shareExport(export))
        starts.error = SecurityException("UID 1 does not have permission to content://media/1")
        assertEquals(OpenResult.FILE_GONE, starts.openInGallery(export))
        assertTrue(starts.intents.isEmpty())
    }
}
