package com.vgl.draw.animation.feature.projects

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider

/**
 * [ProjectsFilePickers] answered by hand. [createdNames] holds the suggested name of each create picker opened,
 * [openCount] counts the open pickers. [completeCreate] and [completeOpen] answer the last picker as the system would
 * (null: closed without a file). [unavailable] true: opening a picker reports that no picker exists, as the real one
 * does on `ActivityNotFoundException`.
 */
class FakeFilePickers {
    val createdNames = mutableListOf<String>()
    var openCount = 0
        private set
    var unavailable = false

    private var onCreated: (String?) -> Unit = {}
    private var onOpened: (String?) -> Unit = {}
    private var onUnavailable: () -> Unit = {}

    private val pickers = object : ProjectsFilePickers {
        override fun createBackupFile(suggestedName: String) {
            if (unavailable) {
                onUnavailable()
                return
            }
            createdNames += suggestedName
        }

        override fun openBackupFile() {
            if (unavailable) {
                onUnavailable()
                return
            }
            openCount++
        }
    }

    /** What the route takes as its `filePickers` parameter. Keeps the callbacks of the latest composition. */
    val factory: @Composable ((String?) -> Unit, (String?) -> Unit, () -> Unit) -> ProjectsFilePickers =
        { created, opened, unavailable ->
            onCreated = created
            onOpened = opened
            onUnavailable = unavailable
            pickers
        }

    fun completeCreate(uri: String?) = onCreated(uri)

    fun completeOpen(uri: String?) = onOpened(uri)
}

/**
 * An [ActivityResultRegistry] that starts no activity. Each launch adds "launch" to [order], its request code to
 * [requestCodes] and its intent to [intents]. [answer] says what happens: [Answer.Hold] keeps the picker open until
 * the test calls [answerWith] (also after the activity was built again); [Answer.Now] answers at once;
 * [Answer.Fail] throws [ActivityNotFoundException] as when no picker app exists.
 */
class FakeResultRegistry(private val order: MutableList<String> = mutableListOf()) : ActivityResultRegistry() {
    val requestCodes = mutableListOf<Int>()
    val intents = mutableListOf<Intent>()
    var answer: Answer = Answer.Hold

    sealed interface Answer {
        data object Hold : Answer

        data class Now(val uri: Uri?) : Answer

        data object Fail : Answer
    }

    override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
    ) {
        order += "launch"
        requestCodes += requestCode
        intents += contract.createIntent(ApplicationProvider.getApplicationContext(), input)
        when (val current = answer) {
            Answer.Hold -> Unit
            is Answer.Now -> answerWith(requestCode, current.uri)
            Answer.Fail -> throw ActivityNotFoundException("no picker")
        }
    }

    /** Answers the launch of [requestCode] with [uri], or as closed when null. */
    fun answerWith(requestCode: Int, uri: Uri?) {
        if (uri != null) {
            dispatchResult(requestCode, Activity.RESULT_OK, Intent().setData(uri))
        } else {
            dispatchResult(requestCode, Activity.RESULT_CANCELED, null)
        }
    }
}
