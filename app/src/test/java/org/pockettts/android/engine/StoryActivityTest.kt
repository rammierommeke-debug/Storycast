package org.pockettts.android.engine

import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class StoryActivityTest {
    private fun buttons(activity: StoryActivity): List<Button> {
        val root = activity.findViewById<android.widget.FrameLayout>(android.R.id.content)
        val content = (root.getChildAt(0) as ScrollView).getChildAt(0) as LinearLayout
        return (0 until content.childCount).mapNotNull { content.getChildAt(it) as? Button }
    }
    @Test fun launchesAndOpensBookPicker() {
        val controller = Robolectric.buildActivity(StoryActivity::class.java).setup()
        val activity = controller.get()
        buttons(activity).first { it.text == "Import EPUB or TXT" }.performClick()
        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(android.content.Intent.ACTION_OPEN_DOCUMENT, intent.action)
        assertArrayEquals(arrayOf("application/epub+zip", "text/plain"), intent.getStringArrayExtra(android.content.Intent.EXTRA_MIME_TYPES))
        controller.pause().stop().destroy()
    }
    @Test fun opensBundledVoiceStudio() {
        val controller = Robolectric.buildActivity(StoryActivity::class.java).setup()
        val activity = controller.get()
        buttons(activity).first { it.text.startsWith("Voice studio") }.performClick()
        assertEquals(MainActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        controller.pause().stop().destroy()
    }
}
